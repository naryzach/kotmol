import SceneKit
import SwiftUI
import UIKit
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

/// From where the structure is seen right now. Only the marks over the structure follow this, not the whole screen.
@MainActor
final class ViewPort: ObservableObject {
    @Published fileprivate(set) var view: Projection?
    fileprivate(set) var drawing: Drawing?
    fileprivate(set) var free: Box?
}

/// The structure. One finger turns it, two move and zoom it, a tap looks at an atom.
struct MolecularView: UIViewRepresentable {
    @ObservedObject var appState: AppState
    let port: ViewPort
    /// What the bars and panels leave of the screen, as soon as that is known.
    let free: Box?

    func makeCoordinator() -> Coordinator { Coordinator(appState, port) }

    func makeUIView(context: Context) -> SCNView { context.coordinator.pane }

    func updateUIView(_ view: SCNView, context: Context) { context.coordinator.update(free: free) }

    static func dismantleUIView(_ view: SCNView, coordinator: Coordinator) { coordinator.stop() }

    final class Pane: SCNView {
        var onNewSize: () -> Void = {}
        private var size = CGSize.zero

        override func layoutSubviews() {
            super.layoutSubviews()
            guard bounds.size != size else { return }
            size = bounds.size
            onNewSize()
        }
    }

    /// Everything that takes time to make.
    private struct Picture: @unchecked Sendable {
        let drawing: Drawing
        let geometry: SCNGeometry?

        init(_ molecule: Molecule, _ settings: RenderSettings) {
            drawing = Drawing(molecule, settings)
            geometry = StructureScene.geometry(of: drawing.mesh)
        }
    }

    /// The display link keeps its target alive, so that must not be the coordinator itself.
    @MainActor
    private final class Ticker: NSObject {
        weak var owner: Coordinator?

        @objc func tick(_ link: CADisplayLink) { owner?.tick(link) }
    }

    @MainActor
    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        let pane = Pane()
        private let appState: AppState
        private let port: ViewPort
        private let structure = StructureScene()
        private var motion = CameraMotion()

        private var drawing: Drawing?
        private var drawnSettings: RenderSettings?
        private var isBuilding = false

        private var sizeOfFree = CGSize.zero
        private var focus: Int?
        private var resets = 0
        private var hadTwoFingers = false

        private let ticker = Ticker()
        private var link: CADisplayLink?
        private var lastTick: CFTimeInterval = 0

        init(_ appState: AppState, _ port: ViewPort) {
            self.appState = appState
            self.port = port
            super.init()

            pane.scene = structure.scene
            pane.pointOfView = structure.eye
            pane.antialiasingMode = .multisampling4X
            pane.backgroundColor = .black
            pane.isAccessibilityElement = true
            pane.onNewSize = { [weak self] in
                guard let self else { return }
                if let free = self.motion.free, self.sizeOfFree != .zero { self.motion.setFree(free, smoothly: false) }
                self.wake()
            }

            let pan = UIPanGestureRecognizer(target: self, action: #selector(pan(_:)))
            pan.maximumNumberOfTouches = 2
            let pinch = UIPinchGestureRecognizer(target: self, action: #selector(pinch(_:)))
            for gesture in [pan, pinch] { gesture.delegate = self }
            let doubleTap = UITapGestureRecognizer(target: self, action: #selector(doubleTap(_:)))
            doubleTap.numberOfTapsRequired = 2
            let tap = UITapGestureRecognizer(target: self, action: #selector(tap(_:)))
            tap.require(toFail: doubleTap)
            for gesture in [pan, pinch, doubleTap, tap] { pane.addGestureRecognizer(gesture) }

            ticker.owner = self
            let link = CADisplayLink(target: ticker, selector: #selector(Ticker.tick(_:)))
            link.isPaused = true
            link.add(to: .main, forMode: .common)
            self.link = link
        }

        func stop() { link?.invalidate() }

        /// Something was set. What follows from it is done with the next frame, because the screen is just being laid out.
        func update(free: Box?) {
            if let free {
                motion.setFree(free, smoothly: pane.bounds.size == sizeOfFree)
                sizeOfFree = pane.bounds.size
            }
            if let drawing, drawing.molecule === appState.molecule {
                if appState.settings.focusedIndex != focus {
                    focus = appState.settings.focusedIndex
                    if let atom = appState.focusedAtom { motion.focus(on: atom, extent: drawing.molecule.maxExtent) } else { motion.leaveFocus() }
                }
                if appState.resets != resets {
                    resets = appState.resets
                    motion.reset()
                }
            }
            pane.accessibilityLabel = "3D view of \(appState.molecule.title)"
            build()
            wake()
        }

        /// Makes the triangles for what is set: one after the other, and not on the main thread.
        private func build() {
            let molecule = appState.molecule, settings = appState.settings
            guard !isBuilding, drawing?.molecule !== molecule || drawnSettings != settings else { return }
            isBuilding = true
            Task { [weak self] in
                let picture = await Task.detached(priority: .userInitiated) { Picture(molecule, settings) }.value
                guard let self else { return }
                self.isBuilding = false
                if molecule === self.appState.molecule { self.show(picture, settings) }
                self.build() // Something else may have been set in the meantime.
            }
        }

        private func show(_ picture: Picture, _ settings: RenderSettings) {
            if drawing?.molecule !== picture.drawing.molecule {
                motion.start()
                focus = nil
                resets = appState.resets
            }
            drawing = picture.drawing
            drawnSettings = settings
            structure.show(picture.geometry, on: settings.backgroundTheme)
            update(free: nil)
        }

        // MARK: - Frames

        private func wake() { link?.isPaused = false }

        func tick(_ link: CADisplayLink) {
            let time = lastTick == 0 ? 1 / 60 : min(link.timestamp - lastTick, 0.05)
            lastTick = link.timestamp
            motion.step(Float(time), isSpinning: appState.autoSpin)
            if let projection {
                structure.look(projection, hasFog: appState.depthCueing)
                port.drawing = drawing
                port.free = motion.free
                port.view = projection
            }
            if !motion.isMoving && !appState.autoSpin {
                link.isPaused = true
                lastTick = 0
            }
        }

        private var projection: Projection? {
            guard let drawing, pane.bounds.width > 0, pane.bounds.height > 0, motion.free != nil else { return nil }
            return Projection(
                camera: motion.camera, extent: drawing.molecule.maxExtent, width: Float(pane.bounds.width), height: Float(pane.bounds.height), free: motion.free
            )
        }

        // MARK: - Fingers

        func gestureRecognizer(_ gesture: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool {
            !(gesture is UITapGestureRecognizer) && !(other is UITapGestureRecognizer)
        }

        @objc private func pan(_ gesture: UIPanGestureRecognizer) {
            if gesture.state == .began { hadTwoFingers = false }
            let way = gesture.translation(in: pane)
            gesture.setTranslation(.zero, in: pane)
            guard gesture.state == .began || gesture.state == .changed else { return }
            if gesture.numberOfTouches > 1 {
                hadTwoFingers = true
                if let projection { motion.move(projection, Float(way.x), Float(way.y)) }
            } else if !hadTwoFingers { // The finger that is left over after a pinch does nothing.
                motion.turn(Float(way.x) * 0.46, Float(way.y) * 0.46)
            }
            wake()
        }

        @objc private func pinch(_ gesture: UIPinchGestureRecognizer) {
            guard gesture.state == .changed, gesture.numberOfTouches > 1, let projection else { return }
            let center = gesture.location(in: pane)
            motion.move(projection, 0, 0, spread: Float(gesture.scale), x: Float(center.x), y: Float(center.y))
            gesture.scale = 1
            wake()
        }

        @objc private func tap(_ gesture: UITapGestureRecognizer) {
            guard let drawing, drawing.molecule === appState.molecule, let projection else { return }
            let point = gesture.location(in: pane)
            withAnimation(.easeInOut(duration: 0.2)) {
                if let atom = drawing.pick(projection, x: Float(point.x), y: Float(point.y), reach: 24) {
                    appState.focus(on: atom)
                } else if appState.isMenuOpen {
                    appState.isMenuOpen = false
                } else if appState.focusedAtom != nil {
                    appState.focus(on: nil)
                } else {
                    appState.isPanelOpen.toggle()
                }
            }
        }

        @objc private func doubleTap(_ gesture: UITapGestureRecognizer) { withAnimation(.easeInOut(duration: 0.2)) { appState.resetView() } }
    }
}
