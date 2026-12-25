import SwiftUI
import SceneKit
import UIKit
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct ScreenLabelItem: Identifiable, Equatable, Sendable {
    public var id: String { "\(serial)_\(text)_\(isCustom ? "c" : "a")" }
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
    public var id: String {
        let lo = min(atomA.serial, atomB.serial)
        let hi = max(atomA.serial, atomB.serial)
        return "\(lo)-\(hi)"
    }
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
        scnView.delegate = context.coordinator
        scnView.rendersContinuously = false
        scnView.isPlaying = false

        // Setup Camera
        let cameraNode = SCNNode()
        cameraNode.name = "camera"
        let camera = SCNCamera()
        camera.zNear = 1.0
        camera.zFar = 1200.0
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

    public final class Coordinator: NSObject, SCNSceneRendererDelegate {
        var appState: AppState
        weak var scnView: SCNView?
        var cameraNode: SCNNode?
        var moleculeNode: SCNNode?

        private var lastMoleculeId: String = ""
        private var lastMoleculeAtomCount: Int = -1
        private var lastRepresentation: Representation?
        private var lastColorScheme: ColorScheme?
        private var lastBackgroundTheme: BackgroundTheme?
        private var lastFilterWaters: Bool?
        private var lastFilterHydrogens: Bool?
        private var lastFilterLigands: Bool?
        private var lastFilterSideChains: Bool?
        private var lastHighlightDisulfides: Bool?
        private var lastShowPolarContacts: Bool?
        private var lastShowFocusedHBonds: Bool?
        private var lastFocusedAtomSerial: Int?
        private var lastDepthCueing: Bool?
        private var lastLabelMode: LabelMode?
        private var lastAnnotationsCount: Int = -1
        private var lastCameraResetToken: Int = 0

        // Orbit & camera state (accessed from main thread and SceneKit render callback)
        private let stateLock = NSLock()
        private var rotX: Float = 0.26
        private var rotY: Float = 0.44
        private var panX: Float = 0.0
        private var panY: Float = 0.0
        private var zoomDist: Float = 50.0
        private var autoSpinEnabled: Bool = false

        // Smooth camera animation state
        private var savedOverviewPanX: Float?
        private var savedOverviewPanY: Float?
        private var savedOverviewZoom: Float?
        private var animTargetRotX: Float?
        private var animTargetRotY: Float?
        private var animTargetPanX: Float?
        private var animTargetPanY: Float?
        private var animTargetZoom: Float?
        private var lastFrameTime: TimeInterval = 0
        private var overlayUpdatePending: Bool = false

        init(appState: AppState) {
            self.appState = appState
            super.init()
        }

        @MainActor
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

        private func cancelCameraAnimationLocked() {
            animTargetRotX = nil
            animTargetRotY = nil
            animTargetPanX = nil
            animTargetPanY = nil
            animTargetZoom = nil
        }

        private func hasActiveAnimationLocked() -> Bool {
            animTargetPanX != nil || animTargetPanY != nil || animTargetZoom != nil ||
            animTargetRotX != nil || animTargetRotY != nil
        }

        @MainActor
        private func syncPlaybackState() {
            guard let view = scnView else { return }
            stateLock.lock()
            let shouldPlay = autoSpinEnabled || hasActiveAnimationLocked()
            if !shouldPlay {
                lastFrameTime = 0
            }
            stateLock.unlock()
            if view.isPlaying != shouldPlay {
                view.isPlaying = shouldPlay
            }
        }

        @MainActor
        @objc func handlePan(_ gesture: UIPanGestureRecognizer) {
            guard let view = scnView else { return }
            let translation = gesture.translation(in: view)
            let sensitivity: Float = 0.008

            stateLock.lock()
            cancelCameraAnimationLocked()
            rotY += Float(translation.x) * sensitivity
            rotX += Float(translation.y) * sensitivity
            rotX = max(-Float.pi / 2.2, min(Float.pi / 2.2, rotX))
            stateLock.unlock()

            applyCurrentTransform()
            syncPlaybackState()
            updateOverlays()
            gesture.setTranslation(.zero, in: view)
        }

        @MainActor
        @objc func handleTwoFingerPan(_ gesture: UIPanGestureRecognizer) {
            guard let view = scnView else { return }
            let translation = gesture.translation(in: view)
            let factor: Float = 0.04

            stateLock.lock()
            cancelCameraAnimationLocked()
            panX -= Float(translation.x) * factor
            panY += Float(translation.y) * factor
            stateLock.unlock()

            applyCurrentTransform()
            syncPlaybackState()
            updateOverlays()
            gesture.setTranslation(.zero, in: view)
        }

        @MainActor
        @objc func handlePinch(_ gesture: UIPinchGestureRecognizer) {
            let scale = Float(gesture.scale)
            if gesture.state == .changed {
                stateLock.lock()
                cancelCameraAnimationLocked()
                zoomDist /= max(0.2, min(3.0, scale))
                zoomDist = max(5.0, min(350.0, zoomDist))
                stateLock.unlock()

                gesture.scale = 1.0
                applyCurrentTransform()
                syncPlaybackState()
                updateOverlays()
            }
        }

        @MainActor
        @objc func handleTap(_ gesture: UITapGestureRecognizer) {
            guard let view = scnView else { return }
            let point = gesture.location(in: view)

            // 1. SceneKit raycast hit test against rendered atom spheres / joints
            let hitResults = view.hitTest(point, options: [
                .searchMode: SCNHitTestSearchMode.all.rawValue,
                .boundingBoxOnly: false
            ])

            for hit in hitResults {
                var current: SCNNode? = hit.node
                while let node = current {
                    if let name = node.name, name.hasPrefix("atom_"),
                       let serialStr = name.split(separator: "_").last,
                       let serial = Int(serialStr),
                       let tappedAtom = appState.molecule.atoms.first(where: { $0.serial == serial }) {
                        focusCamera(on: tappedAtom)
                        appState.selectAtom(tappedAtom)
                        updateOverlays()
                        return
                    }
                    current = node.parent
                }
            }

            // 2. Screen-space fallback picker (so Ribbon / Wireframe atoms remain tappable)
            if let fallbackAtom = pickClosestVisibleAtom(at: point, in: view) {
                focusCamera(on: fallbackAtom)
                appState.selectAtom(fallbackAtom)
                updateOverlays()
                return
            }

            // 3. Tapped empty space: clear focus (restoring overview) or toggle bottom HUD
            if appState.focusedAtom != nil {
                restoreOverviewCamera()
                appState.clearAtomFocus()
            } else {
                withAnimation(.spring(response: 0.32, dampingFraction: 0.85)) {
                    appState.isBottomMenuExpanded.toggle()
                }
            }
            updateOverlays()
        }

        @MainActor
        private func pickClosestVisibleAtom(at point: CGPoint, in view: SCNView) -> Atom? {
            guard let mol = moleculeNode else { return nil }
            let filterWaters = appState.filterWaters
            let filterHydrogens = appState.filterHydrogens
            let filterLigands = appState.filterLigands

            var bestAtom: Atom?
            var bestDistSq: CGFloat = 34.0 * 34.0
            var bestDepth: Float = Float.greatestFiniteMagnitude

            for atom in appState.molecule.atoms {
                if filterWaters && atom.isWater { continue }
                if filterHydrogens && atom.element.symbol == "H" { continue }
                if filterLigands && atom.isHetero && !atom.isWater { continue }

                let local = SCNVector3(atom.x, atom.y, atom.z)
                let world = mol.convertPosition(local, to: nil)
                let projected = view.projectPoint(world)
                guard projected.z > 0 && projected.z < 1.0 else { continue }

                let dx = CGFloat(projected.x) - point.x
                let dy = CGFloat(projected.y) - point.y
                let distSq = dx * dx + dy * dy
                if distSq < bestDistSq || (distSq < bestDistSq * 1.4 && projected.z < bestDepth - 0.03) {
                    bestDistSq = distSq
                    bestDepth = projected.z
                    bestAtom = atom
                }
            }
            return bestAtom
        }

        @MainActor
        @objc func handleDoubleTap(_ gesture: UITapGestureRecognizer) {
            appState.requestCameraReset()
        }

        @MainActor
        private func focusCamera(on atom: Atom) {
            guard let mol = moleculeNode else { return }

            // Compute atom's rotated position in world space (moleculeNode is centered at origin)
            let localPos = SCNVector3(atom.x, atom.y, atom.z)
            let worldPos = mol.convertPosition(localPos, to: nil)

            stateLock.lock()
            if savedOverviewZoom == nil {
                savedOverviewPanX = panX
                savedOverviewPanY = panY
                savedOverviewZoom = zoomDist
            }

            let extent = max(8.0, appState.molecule.maxExtent)
            let targetZoom = max(12.0, min(zoomDist * 0.55, max(16.0, extent * 1.15)))
            // Slight downward offset on camera Y shifts focused residue slightly below the top Focus Card
            animTargetPanX = worldPos.x
            animTargetPanY = worldPos.y + targetZoom * 0.06
            animTargetZoom = targetZoom
            animTargetRotX = nil
            animTargetRotY = nil
            stateLock.unlock()

            syncPlaybackState()
        }

        @MainActor
        private func restoreOverviewCamera() {
            stateLock.lock()
            if let savedZoom = savedOverviewZoom {
                animTargetPanX = savedOverviewPanX ?? 0.0
                animTargetPanY = savedOverviewPanY ?? 0.0
                animTargetZoom = savedZoom
                savedOverviewPanX = nil
                savedOverviewPanY = nil
                savedOverviewZoom = nil
            }
            stateLock.unlock()

            syncPlaybackState()
        }

        @MainActor
        private func animateResetCamera() {
            let extent = appState.molecule.maxExtent
            stateLock.lock()
            savedOverviewPanX = nil
            savedOverviewPanY = nil
            savedOverviewZoom = nil
            animTargetRotX = 0.26
            animTargetRotY = 0.44
            animTargetPanX = 0.0
            animTargetPanY = 0.0
            animTargetZoom = max(22.0, extent * 2.8)
            stateLock.unlock()

            syncPlaybackState()
        }

        @MainActor
        func updateScene(with state: AppState, forceRebuild: Bool) {
            guard let view = scnView else { return }

            let settings = state.renderSettings

            let moleculeChanged = lastMoleculeId != state.molecule.id || lastMoleculeAtomCount != state.molecule.totalAtoms
            let filterWatersChanged = lastFilterWaters != settings.filterWaters
            let focusChanged = lastFocusedAtomSerial != settings.focusedAtomSerial
            let overlaysInputChanged = lastLabelMode != settings.labelMode || lastAnnotationsCount != state.customAnnotations.count

            let needsRebuild = forceRebuild || moleculeChanged ||
                lastRepresentation != settings.representation ||
                lastColorScheme != settings.colorScheme ||
                lastBackgroundTheme != settings.backgroundTheme ||
                filterWatersChanged ||
                lastFilterHydrogens != settings.filterHydrogens ||
                lastFilterLigands != settings.filterLigands ||
                lastFilterSideChains != settings.filterSideChains ||
                lastHighlightDisulfides != settings.highlightDisulfides ||
                lastShowPolarContacts != settings.showPolarContacts ||
                lastShowFocusedHBonds != settings.showFocusedHBonds ||
                focusChanged ||
                lastDepthCueing != settings.depthCueing

            // Handle external focus clear (e.g., tapping ✕ on the Focus Card)
            if focusChanged && settings.focusedAtomSerial == nil && lastFocusedAtomSerial != nil && !moleculeChanged {
                restoreOverviewCamera()
            }

            if filterWatersChanged && state.focusedAtom != nil {
                DispatchQueue.main.async { [weak state] in
                    state?.recomputeFocusedHBonds()
                }
            }

            if needsRebuild {
                lastMoleculeId = state.molecule.id
                lastMoleculeAtomCount = state.molecule.totalAtoms
                lastRepresentation = settings.representation
                lastColorScheme = settings.colorScheme
                lastBackgroundTheme = settings.backgroundTheme
                lastFilterWaters = settings.filterWaters
                lastFilterHydrogens = settings.filterHydrogens
                lastFilterLigands = settings.filterLigands
                lastFilterSideChains = settings.filterSideChains
                lastHighlightDisulfides = settings.highlightDisulfides
                lastShowPolarContacts = settings.showPolarContacts
                lastShowFocusedHBonds = settings.showFocusedHBonds
                lastFocusedAtomSerial = settings.focusedAtomSerial
                lastDepthCueing = settings.depthCueing

                let scene = MolecularSceneBuilder.buildScene(molecule: state.molecule, settings: settings)
                if let camera = cameraNode {
                    camera.removeFromParentNode()
                    scene.rootNode.addChildNode(camera)
                }
                view.scene = scene
                self.moleculeNode = scene.rootNode.childNode(withName: "moleculeRoot", recursively: true)

                if moleculeChanged {
                    let extent = state.molecule.maxExtent
                    stateLock.lock()
                    cancelCameraAnimationLocked()
                    savedOverviewPanX = nil
                    savedOverviewPanY = nil
                    savedOverviewZoom = nil
                    rotX = 0.26
                    rotY = 0.44
                    panX = 0.0
                    panY = 0.0
                    zoomDist = max(22.0, extent * 2.8)
                    stateLock.unlock()
                }
                applyCurrentTransform()
            }

            // Camera Reset trigger from Top Bar menu
            if lastCameraResetToken != state.cameraResetToken {
                lastCameraResetToken = state.cameraResetToken
                animateResetCamera()
            }

            // Sync Auto-Spin flag (driven in renderer(_:updateAtTime:) so 2D overlays stay in lockstep)
            stateLock.lock()
            autoSpinEnabled = state.autoSpin
            stateLock.unlock()
            syncPlaybackState()

            if needsRebuild || overlaysInputChanged {
                lastLabelMode = settings.labelMode
                lastAnnotationsCount = state.customAnnotations.count
                DispatchQueue.main.async { [weak self] in
                    self?.updateOverlays()
                }
            }
        }

        private func applyCurrentTransform() {
            stateLock.lock()
            let px = panX
            let py = panY
            let zd = zoomDist
            let rx = rotX
            let ry = rotY
            stateLock.unlock()

            cameraNode?.position = SCNVector3(px, py, zd)
            moleculeNode?.eulerAngles = SCNVector3(rx, ry, 0.0)
        }

        // MARK: - SCNSceneRendererDelegate (Frame-synced Auto-Spin, Camera Animation & Overlays)

        public func renderer(_ renderer: SCNSceneRenderer, updateAtTime time: TimeInterval) {
            stateLock.lock()
            let dt: Float
            if lastFrameTime == 0 {
                dt = 1.0 / 60.0
            } else {
                dt = Float(max(0.001, min(0.05, time - lastFrameTime)))
            }
            lastFrameTime = time

            var changed = false

            if autoSpinEnabled {
                rotY += dt * 0.42
                if rotY > Float.pi * 2 {
                    rotY -= Float.pi * 2
                }
                changed = true
            }

            // Smooth exponential interpolation matching OxideMol / KotMol feel
            let alpha = min(1.0, 1.0 - exp(-9.5 * dt))

            if let targetX = animTargetPanX {
                panX += (targetX - panX) * alpha
                if abs(targetX - panX) < 0.015 {
                    panX = targetX
                    animTargetPanX = nil
                }
                changed = true
            }
            if let targetY = animTargetPanY {
                panY += (targetY - panY) * alpha
                if abs(targetY - panY) < 0.015 {
                    panY = targetY
                    animTargetPanY = nil
                }
                changed = true
            }
            if let targetZ = animTargetZoom {
                zoomDist += (targetZ - zoomDist) * alpha
                if abs(targetZ - zoomDist) < 0.03 {
                    zoomDist = targetZ
                    animTargetZoom = nil
                }
                changed = true
            }
            if let targetRX = animTargetRotX {
                rotX += (targetRX - rotX) * alpha
                if abs(targetRX - rotX) < 0.005 {
                    rotX = targetRX
                    animTargetRotX = nil
                }
                changed = true
            }
            if let targetRY = animTargetRotY {
                rotY += (targetRY - rotY) * alpha
                if abs(targetRY - rotY) < 0.005 {
                    rotY = targetRY
                    animTargetRotY = nil
                }
                changed = true
            }

            let px = panX
            let py = panY
            let zd = zoomDist
            let rx = rotX
            let ry = rotY
            let stillActive = autoSpinEnabled || hasActiveAnimationLocked()
            let shouldScheduleOverlay = changed && !overlayUpdatePending
            if shouldScheduleOverlay {
                overlayUpdatePending = true
            }
            stateLock.unlock()

            if changed {
                SCNTransaction.begin()
                SCNTransaction.disableActions = true
                cameraNode?.position = SCNVector3(px, py, zd)
                moleculeNode?.eulerAngles = SCNVector3(rx, ry, 0.0)
                SCNTransaction.commit()
            }

            if shouldScheduleOverlay {
                DispatchQueue.main.async { [weak self] in
                    guard let self = self else { return }
                    self.stateLock.lock()
                    self.overlayUpdatePending = false
                    self.stateLock.unlock()
                    self.updateOverlays()
                    if !stillActive {
                        self.syncPlaybackState()
                    }
                }
            } else if !stillActive {
                DispatchQueue.main.async { [weak self] in
                    self?.syncPlaybackState()
                }
            }
        }

        @MainActor
        func updateOverlays() {
            guard let view = scnView, let mol = moleculeNode else { return }
            let molecule = appState.molecule
            let labelMode = appState.labelMode
            let annotations = appState.customAnnotations
            let focusedAtom = appState.focusedAtom

            var newLabels: [ScreenLabelItem] = []
            var newHBonds: [FocusedHBondItem] = []

            // 1. Residue-level Focused H-Bonds (OxideMol / KotMol parity)
            if let focused = focusedAtom {
                let pairs = molecule.focusedHBondPairs(
                    for: focused,
                    filterWaters: appState.filterWaters
                )
                if appState.focusedHBondPairs != pairs {
                    appState.focusedHBondPairs = pairs
                }

                for pair in pairs {
                    let p1Local = SCNVector3(pair.atomA.x, pair.atomA.y, pair.atomA.z)
                    let p2Local = SCNVector3(pair.atomB.x, pair.atomB.y, pair.atomB.z)
                    let p1World = mol.convertPosition(p1Local, to: nil)
                    let p2World = mol.convertPosition(p2Local, to: nil)
                    let p1Screen = view.projectPoint(p1World)
                    let p2Screen = view.projectPoint(p2World)

                    if p1Screen.z > 0 && p1Screen.z < 1.0 && p2Screen.z > 0 && p2Screen.z < 1.0 {
                        newHBonds.append(
                            FocusedHBondItem(
                                atomA: pair.atomA,
                                atomB: pair.atomB,
                                distance: pair.distance,
                                screenX1: CGFloat(p1Screen.x),
                                screenY1: CGFloat(p1Screen.y),
                                screenX2: CGFloat(p2Screen.x),
                                screenY2: CGFloat(p2Screen.y)
                            )
                        )
                    }
                }
            }

            // 2. Automatic 3D Residue / Ligand Labels
            if labelMode != .none {
                switch labelMode {
                case .ligands:
                    let ligandAtoms = molecule.atoms.filter { $0.isHetero && !$0.isWater }
                    for atom in ligandAtoms {
                        let local = SCNVector3(atom.x, atom.y, atom.z)
                        let world = mol.convertPosition(local, to: nil)
                        let screen = view.projectPoint(world)
                        if screen.z > 0 && screen.z < 1.0 {
                            newLabels.append(
                                ScreenLabelItem(
                                    serial: atom.serial,
                                    text: "\(atom.resName) \(atom.name)",
                                    subText: nil,
                                    screenX: CGFloat(screen.x),
                                    screenY: CGFloat(screen.y),
                                    depth: screen.z,
                                    color: SwiftMolTheme.cyan400,
                                    isKeySite: false,
                                    isCustom: false
                                )
                            )
                        }
                    }

                case .allResidues, .every5, .keySites:
                    let disulfideSeqs = Set(molecule.disulfideBonds.flatMap { [$0.cys1Seq, $0.cys2Seq] })
                    let caAtoms = molecule.atoms.filter { $0.isAlphaCarbon }
                    for ca in caAtoms {
                        let shouldLabel: Bool
                        let isKey: Bool
                        switch labelMode {
                        case .allResidues:
                            shouldLabel = true
                            isKey = ca.resName.caseInsensitiveCompare("CYS") == .orderedSame
                        case .every5:
                            shouldLabel = (ca.resSeq % 5 == 0 || ca.resSeq == 1)
                            isKey = ca.resName.caseInsensitiveCompare("CYS") == .orderedSame
                        case .keySites:
                            shouldLabel = disulfideSeqs.contains(ca.resSeq)
                            isKey = true
                        case .ligands, .none:
                            shouldLabel = false
                            isKey = false
                        }

                        if shouldLabel {
                            let local = SCNVector3(ca.x, ca.y, ca.z)
                            let world = mol.convertPosition(local, to: nil)
                            let screen = view.projectPoint(world)
                            if screen.z > 0 && screen.z < 1.0 {
                                newLabels.append(
                                    ScreenLabelItem(
                                        serial: ca.serial,
                                        text: "\(ca.resName) \(ca.resSeq)",
                                        subText: nil,
                                        screenX: CGFloat(screen.x),
                                        screenY: CGFloat(screen.y),
                                        depth: screen.z,
                                        color: isKey ? SwiftMolTheme.disulfideGold : SwiftMolTheme.cyan400,
                                        isKeySite: isKey,
                                        isCustom: false
                                    )
                                )
                            }
                        }
                    }

                case .none:
                    break
                }
            }

            // 3. Custom Pinned 3D Annotations
            for anno in annotations {
                if let target = molecule.atoms.first(where: { $0.resSeq == anno.resSeq && $0.isAlphaCarbon })
                    ?? molecule.atoms.first(where: { $0.resSeq == anno.resSeq }) {
                    let local = SCNVector3(target.x, target.y, target.z)
                    let world = mol.convertPosition(local, to: nil)
                    let screen = view.projectPoint(world)
                    if screen.z > 0 && screen.z < 1.0 {
                        newLabels.append(
                            ScreenLabelItem(
                                serial: target.serial,
                                text: anno.text,
                                subText: "\(target.resName) \(target.resSeq)",
                                screenX: CGFloat(screen.x),
                                screenY: CGFloat(screen.y),
                                depth: screen.z,
                                color: Color(hex: anno.colorHex),
                                isKeySite: false,
                                isCustom: true
                            )
                        )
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
