import SwiftUI
import SceneKit
import UIKit
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct ScreenLabelItem: Identifiable, Equatable, Sendable {
    public var id: String { "\(serial)_\(text)" }
    public let serial: Int
    public let text: String
    public let subText: String?
    public let screenX: CGFloat
    public let screenY: CGFloat
    public let depth: Float
    public let color: Color
    public let isKeySite: Bool
    public let isCustom: Bool
}

public struct FocusedHBondItem: Identifiable, Equatable, Sendable {
    public var id: String { "\(atomA.serial)-\(atomB.serial)" }
    public let atomA: Atom
    public let atomB: Atom
    public let distance: Float
    public let screenX1: CGFloat
    public let screenY1: CGFloat
    public let screenX2: CGFloat
    public let screenY2: CGFloat
    public var midScreenX: CGFloat { (screenX1 + screenX2) / 2.0 }
    public var midScreenY: CGFloat { (screenY1 + screenY2) / 2.0 }
}

public struct MolecularView: UIViewRepresentable {
    @ObservedObject var appState: AppState

    public func makeUIView(context: Context) -> SCNView {
        let scnView = SCNView()
        scnView.backgroundColor = UIColor.clear
        scnView.antialiasingMode = .multisampling4X
        scnView.preferredFramesPerSecond = 60

        // Setup Camera
        let cameraNode = SCNNode()
        cameraNode.name = "camera"
        let camera = SCNCamera()
        camera.zNear = 1.0
        camera.zFar = 1000.0
        camera.fieldOfView = 45.0
        cameraNode.camera = camera
        context.coordinator.cameraNode = cameraNode

        context.coordinator.setupGestures(on: scnView)
        context.coordinator.scnView = scnView

        context.coordinator.updateScene(with: appState, forceRebuild: true)

        return scnView
    }

    public func updateUIView(_ uiView: SCNView, context: Context) {
        context.coordinator.updateScene(with: appState, forceRebuild: false)
    }

    public func makeCoordinator() -> Coordinator {
        Coordinator(appState: appState)
    }

    @MainActor
    public final class Coordinator: NSObject {
        var appState: AppState
        weak var scnView: SCNView?
        var cameraNode: SCNNode?
        var moleculeNode: SCNNode?

        private var lastMoleculeId: String = ""
        private var lastRepresentation: Representation?
        private var lastColorScheme: ColorScheme?
        private var lastBackgroundTheme: BackgroundTheme?
        private var lastFilterWaters: Bool?
        private var lastFilterHydrogens: Bool?
        private var lastFilterLigands: Bool?
        private var lastFilterSideChains: Bool?
        private var lastHighlightDisulfides: Bool?
        private var lastShowPolarContacts: Bool?
        private var lastFocusedAtomSerial: Int?
        private var lastDepthCueing: Bool?
        private var lastAutoSpin: Bool?

        private var rotX: Float = 0.35
        private var rotY: Float = 0.55
        private var panX: Float = 0.0
        private var panY: Float = 0.0
        private var zoomDist: Float = 50.0

        init(appState: AppState) {
            self.appState = appState
            super.init()
        }

        func setupGestures(on view: SCNView) {
            // 1-finger Pan for Orbit rotation
            let panGesture = UIPanGestureRecognizer(target: self, action: #selector(handlePan(_:)))
            panGesture.maximumNumberOfTouches = 1
            view.addGestureRecognizer(panGesture)

            // 2-finger Pan for Camera Translation
            let twoFingerPan = UIPanGestureRecognizer(target: self, action: #selector(handleTwoFingerPan(_:)))
            twoFingerPan.minimumNumberOfTouches = 2
            twoFingerPan.maximumNumberOfTouches = 2
            view.addGestureRecognizer(twoFingerPan)

            // Pinch Gesture for Zoom
            let pinchGesture = UIPinchGestureRecognizer(target: self, action: #selector(handlePinch(_:)))
            view.addGestureRecognizer(pinchGesture)

            // Tap Gesture for Atom Picking & Menu Toggle
            let tapGesture = UITapGestureRecognizer(target: self, action: #selector(handleTap(_:)))
            view.addGestureRecognizer(tapGesture)

            // Double Tap to Recenter Camera
            let doubleTapGesture = UITapGestureRecognizer(target: self, action: #selector(handleDoubleTap(_:)))
            doubleTapGesture.numberOfTapsRequired = 2
            tapGesture.require(toFail: doubleTapGesture)
            view.addGestureRecognizer(doubleTapGesture)
        }

        @objc func handlePan(_ gesture: UIPanGestureRecognizer) {
            guard let view = scnView else { return }
            let translation = gesture.translation(in: view)
            let sensitivity: Float = 0.008

            rotY += Float(translation.x) * sensitivity
            rotX += Float(translation.y) * sensitivity

            // Clamp vertical rotation
            rotX = max(-Float.pi / 2.2, min(Float.pi / 2.2, rotX))

            updateTransform()
            updateOverlays()
            gesture.setTranslation(.zero, in: view)
        }

        @objc func handleTwoFingerPan(_ gesture: UIPanGestureRecognizer) {
            guard let view = scnView else { return }
            let translation = gesture.translation(in: view)
            let factor: Float = 0.04

            panX += Float(translation.x) * factor
            panY -= Float(translation.y) * factor

            updateTransform()
            updateOverlays()
            gesture.setTranslation(.zero, in: view)
        }

        @objc func handlePinch(_ gesture: UIPinchGestureRecognizer) {
            let scale = Float(gesture.scale)
            if gesture.state == .changed {
                zoomDist /= max(0.2, min(3.0, scale))
                zoomDist = max(5.0, min(350.0, zoomDist))
                gesture.scale = 1.0
                updateTransform()
                updateOverlays()
            }
        }

        @objc func handleTap(_ gesture: UITapGestureRecognizer) {
            guard let view = scnView else { return }
            let point = gesture.location(in: view)
            let hitResults = view.hitTest(point, options: [
                .searchMode: SCNHitTestSearchMode.all.rawValue,
                .boundingBoxOnly: false
            ])

            for hit in hitResults {
                var current: SCNNode? = hit.node
                while let node = current {
                    if let name = node.name, name.hasPrefix("atom_"),
                       let serialStr = name.split(separator: "_").last,
                       let serial = Int(serialStr) {
                        self.appState.selectAtomBySerial(serial)
                        self.updateOverlays()
                        return
                    }
                    current = node.parent
                }
            }

            // Tapped empty space -> toggle bottom controls or clear focus
            if self.appState.focusedAtom != nil {
                self.appState.clearAtomFocus()
            } else {
                self.appState.isBottomMenuExpanded.toggle()
            }
            self.updateOverlays()
        }

        @objc func handleDoubleTap(_ gesture: UITapGestureRecognizer) {
            let extent = appState.molecule.maxExtent
            rotX = 0.35
            rotY = 0.55
            panX = 0.0
            panY = 0.0
            zoomDist = max(20.0, extent * 2.8)
            updateTransform()
            updateOverlays()
        }

        func updateScene(with state: AppState, forceRebuild: Bool) {
            guard let view = scnView else { return }

            let settings = state.renderSettings

            let moleculeChanged = lastMoleculeId != state.molecule.id
            let needsRebuild = forceRebuild || moleculeChanged ||
                lastRepresentation != settings.representation ||
                lastColorScheme != settings.colorScheme ||
                lastBackgroundTheme != settings.backgroundTheme ||
                lastFilterWaters != settings.filterWaters ||
                lastFilterHydrogens != settings.filterHydrogens ||
                lastFilterLigands != settings.filterLigands ||
                lastFilterSideChains != settings.filterSideChains ||
                lastHighlightDisulfides != settings.highlightDisulfides ||
                lastShowPolarContacts != settings.showPolarContacts ||
                lastFocusedAtomSerial != settings.focusedAtomSerial ||
                lastDepthCueing != settings.depthCueing

            if needsRebuild {
                lastMoleculeId = state.molecule.id
                lastRepresentation = settings.representation
                lastColorScheme = settings.colorScheme
                lastBackgroundTheme = settings.backgroundTheme
                lastFilterWaters = settings.filterWaters
                lastFilterHydrogens = settings.filterHydrogens
                lastFilterLigands = settings.filterLigands
                lastFilterSideChains = settings.filterSideChains
                lastHighlightDisulfides = settings.highlightDisulfides
                lastShowPolarContacts = settings.showPolarContacts
                lastFocusedAtomSerial = settings.focusedAtomSerial
                lastDepthCueing = settings.depthCueing

                let scene = MolecularSceneBuilder.buildScene(molecule: state.molecule, settings: settings)
                if let camera = cameraNode {
                    scene.rootNode.addChildNode(camera)
                }
                view.scene = scene
                self.moleculeNode = scene.rootNode.childNode(withName: "moleculeRoot", recursively: true)

                if moleculeChanged {
                    let extent = state.molecule.maxExtent
                    zoomDist = max(22.0, extent * 2.8)
                    panX = 0.0
                    panY = 0.0
                }
                updateTransform()
            }

            // Auto-spin management via native SceneKit actions
            if lastAutoSpin != state.autoSpin {
                lastAutoSpin = state.autoSpin
                if let mol = moleculeNode {
                    mol.removeAction(forKey: "autoSpinAction")
                    if state.autoSpin {
                        let spin = SCNAction.repeatForever(SCNAction.rotateBy(x: 0, y: CGFloat(Float.pi * 2), z: 0, duration: 16.0))
                        mol.runAction(spin, forKey: "autoSpinAction")
                    }
                }
            }

            if needsRebuild {
                DispatchQueue.main.async { [weak self] in
                    self?.updateOverlays()
                }
            }
        }

        private func updateTransform() {
            guard let camera = cameraNode else { return }
            camera.position = SCNVector3(panX, panY, zoomDist)

            if let mol = moleculeNode {
                mol.eulerAngles = SCNVector3(rotX, rotY, 0.0)
            }
        }

        func updateOverlays() {
            guard let view = scnView, let mol = moleculeNode else { return }
            let molecule = appState.molecule
            let labelMode = appState.labelMode
            let annotations = appState.customAnnotations
            let focusedAtom = appState.focusedAtom

            var newLabels: [ScreenLabelItem] = []
            var newHBonds: [FocusedHBondItem] = []

            // Focused H-Bonds
            if let f = focusedAtom {
                let polarSyms = Set(["N", "O", "S"])
                if polarSyms.contains(f.element.symbol) {
                    let p1Local = SCNVector3(f.x, f.y, f.z)
                    let p1World = mol.convertPosition(p1Local, to: nil)
                    let p1Screen = view.projectPoint(p1World)

                    for other in molecule.atoms {
                        if other.serial == f.serial || other.isWater || !polarSyms.contains(other.element.symbol) { continue }
                        if other.chainId == f.chainId && abs(other.resSeq - f.resSeq) < 2 { continue }

                        let dx = f.x - other.x
                        let dy = f.y - other.y
                        let dz = f.z - other.z
                        let distSq = dx * dx + dy * dy + dz * dz
                        if distSq >= (2.4 * 2.4) && distSq <= (3.5 * 3.5) {
                            let p2Local = SCNVector3(other.x, other.y, other.z)
                            let p2World = mol.convertPosition(p2Local, to: nil)
                            let p2Screen = view.projectPoint(p2World)

                            if p1Screen.z > 0 && p1Screen.z < 1.0 && p2Screen.z > 0 && p2Screen.z < 1.0 {
                                newHBonds.append(
                                    FocusedHBondItem(
                                        atomA: f,
                                        atomB: other,
                                        distance: sqrt(distSq),
                                        screenX1: CGFloat(p1Screen.x),
                                        screenY1: CGFloat(p1Screen.y),
                                        screenX2: CGFloat(p2Screen.x),
                                        screenY2: CGFloat(p2Screen.y)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Custom Annotations
            for anno in annotations {
                if let ca = molecule.atoms.first(where: { $0.resSeq == anno.resSeq && $0.isAlphaCarbon }) {
                    let local = SCNVector3(ca.x, ca.y, ca.z)
                    let world = mol.convertPosition(local, to: nil)
                    let screen = view.projectPoint(world)
                    if screen.z > 0 && screen.z < 1.0 {
                        newLabels.append(
                            ScreenLabelItem(
                                serial: ca.serial,
                                text: "\(ca.resName)\(ca.resSeq)",
                                subText: anno.text,
                                screenX: CGFloat(screen.x),
                                screenY: CGFloat(screen.y),
                                depth: screen.z,
                                color: Color(red: Double((anno.colorHex >> 16) & 0xFF) / 255.0,
                                             green: Double((anno.colorHex >> 8) & 0xFF) / 255.0,
                                             blue: Double(anno.colorHex & 0xFF) / 255.0),
                                isKeySite: false,
                                isCustom: true
                            )
                        )
                    }
                }
            }

            // General Label Mode
            if labelMode != .none {
                let caAtoms = molecule.atoms.filter { $0.isAlphaCarbon }
                for (idx, ca) in caAtoms.enumerated() {
                    var shouldLabel = false
                    var isKey = false

                    switch labelMode {
                    case .allResidues:
                        shouldLabel = true
                    case .every5:
                        shouldLabel = (idx % 5 == 0)
                    case .keySites:
                        if molecule.disulfideBonds.contains(where: { $0.cys1Seq == ca.resSeq || $0.cys2Seq == ca.resSeq }) {
                            shouldLabel = true
                            isKey = true
                        }
                    case .ligands:
                        break
                    case .none:
                        break
                    }

                    if shouldLabel {
                        let local = SCNVector3(ca.x, ca.y, ca.z)
                        let world = mol.convertPosition(local, to: nil)
                        let screen = view.projectPoint(world)
                        if screen.z > 0 && screen.z < 1.0 {
                            newLabels.append(
                                ScreenLabelItem(
                                    serial: ca.serial,
                                    text: "\(ca.resName)\(ca.resSeq)",
                                    subText: isKey ? "S-S" : nil,
                                    screenX: CGFloat(screen.x),
                                    screenY: CGFloat(screen.y),
                                    depth: screen.z,
                                    color: isKey ? Color.yellow : Color.white,
                                    isKeySite: isKey,
                                    isCustom: false
                                )
                            )
                        }
                    }
                }
            }

            if self.appState.screenLabels != newLabels {
                self.appState.screenLabels = newLabels
            }
            if self.appState.focusedHBonds != newHBonds {
                self.appState.focusedHBonds = newHBonds
            }
        }
    }
}
