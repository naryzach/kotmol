import Foundation
#if canImport(SceneKit)
import SceneKit
#endif
#if canImport(UIKit)
import UIKit
#endif

#if canImport(SceneKit) && canImport(UIKit)

public struct RenderSettings: Equatable, Sendable {
    public var representation: Representation
    public var colorScheme: ColorScheme
    public var backgroundTheme: BackgroundTheme
    public var filterWaters: Bool
    public var filterHydrogens: Bool
    public var filterLigands: Bool
    public var filterSideChains: Bool
    public var depthCueing: Bool
    public var highlightDisulfides: Bool
    public var showPolarContacts: Bool
    public var labelMode: LabelMode
    public var focusedAtomSerial: Int?

    public init(
        representation: Representation = .ballAndStick,
        colorScheme: ColorScheme = .cpk,
        backgroundTheme: BackgroundTheme = .darkSlate,
        filterWaters: Bool = false,
        filterHydrogens: Bool = false,
        filterLigands: Bool = false,
        filterSideChains: Bool = false,
        depthCueing: Bool = true,
        highlightDisulfides: Bool = true,
        showPolarContacts: Bool = false,
        labelMode: LabelMode = .none,
        focusedAtomSerial: Int? = nil
    ) {
        self.representation = representation
        self.colorScheme = colorScheme
        self.backgroundTheme = backgroundTheme
        self.filterWaters = filterWaters
        self.filterHydrogens = filterHydrogens
        self.filterLigands = filterLigands
        self.filterSideChains = filterSideChains
        self.depthCueing = depthCueing
        self.highlightDisulfides = highlightDisulfides
        self.showPolarContacts = showPolarContacts
        self.labelMode = labelMode
        self.focusedAtomSerial = focusedAtomSerial
    }
}

public final class MolecularSceneBuilder {

    public static func buildScene(
        molecule: Molecule,
        settings: RenderSettings
    ) -> SCNScene {
        let scene = SCNScene()

        // Background color
        let (br, bg, bb) = settings.backgroundTheme.rgb
        scene.background.contents = UIColor(red: CGFloat(br), green: CGFloat(bg), blue: CGFloat(bb), alpha: 1.0)

        // Depth Cueing (Scene Fog)
        if settings.depthCueing {
            scene.fogColor = UIColor(red: CGFloat(br), green: CGFloat(bg), blue: CGFloat(bb), alpha: 1.0)
            let radius = max(15.0, Double(molecule.maxExtent))
            scene.fogStartDistance = CGFloat(radius * 0.8)
            scene.fogEndDistance = CGFloat(radius * 3.2)
            scene.fogDensityExponent = 1.0
        }

        // Lighting
        let ambientLight = SCNLight()
        ambientLight.type = .ambient
        ambientLight.color = UIColor(white: 0.45, alpha: 1.0)
        let ambientNode = SCNNode()
        ambientNode.light = ambientLight
        scene.rootNode.addChildNode(ambientNode)

        let keyLight = SCNLight()
        keyLight.type = .directional
        keyLight.color = UIColor(white: 0.85, alpha: 1.0)
        let keyLightNode = SCNNode()
        keyLightNode.light = keyLight
        keyLightNode.position = SCNVector3(x: 30, y: 40, z: 50)
        keyLightNode.eulerAngles = SCNVector3(-0.6, 0.5, 0)
        scene.rootNode.addChildNode(keyLightNode)

        let fillLight = SCNLight()
        fillLight.type = .directional
        fillLight.color = UIColor(white: 0.4, alpha: 1.0)
        let fillLightNode = SCNNode()
        fillLightNode.light = fillLight
        fillLightNode.position = SCNVector3(x: -30, y: -20, z: -30)
        fillLightNode.eulerAngles = SCNVector3(0.5, -2.5, 0)
        scene.rootNode.addChildNode(fillLightNode)

        if molecule.atoms.isEmpty {
            return scene
        }

        // Determine visible atoms
        var isVisible = [Bool](repeating: true, count: molecule.atoms.count)
        for i in 0..<molecule.atoms.count {
            let a = molecule.atoms[i]
            if settings.filterWaters && a.isWater {
                isVisible[i] = false
            } else if settings.filterHydrogens && a.element.symbol == "H" {
                isVisible[i] = false
            } else if settings.filterLigands && a.isHetero && !a.isWater {
                isVisible[i] = false
            } else if settings.filterSideChains && a.isSideChain {
                isVisible[i] = false
            }
        }

        let moleculeNode = SCNNode()
        moleculeNode.name = "moleculeRoot"

        // Build representation
        switch settings.representation {
        case .ballAndStick:
            buildBallAndStick(molecule: molecule, isVisible: isVisible, settings: settings, rootNode: moleculeNode)
        case .spacefill:
            buildSpacefill(molecule: molecule, isVisible: isVisible, settings: settings, rootNode: moleculeNode)
        case .sticks:
            buildSticks(molecule: molecule, isVisible: isVisible, settings: settings, rootNode: moleculeNode)
        case .ribbon, .backbone:
            buildRibbonAndBackbone(molecule: molecule, isVisible: isVisible, settings: settings, isRibbon: settings.representation == .ribbon, rootNode: moleculeNode)
        case .wireframe:
            buildWireframe(molecule: molecule, isVisible: isVisible, settings: settings, rootNode: moleculeNode)
        }

        // Disulfide bond highlights
        if settings.highlightDisulfides {
            buildDisulfideBonds(molecule: molecule, isVisible: isVisible, rootNode: moleculeNode)
        }

        // Polar contacts
        if settings.showPolarContacts {
            buildPolarContacts(molecule: molecule, isVisible: isVisible, rootNode: moleculeNode)
        }

        // Focused Atom highlight & H-bonds
        if let focusedSerial = settings.focusedAtomSerial,
           let focusedAtom = molecule.atoms.first(where: { $0.serial == focusedSerial }) {
            buildFocusHighlight(focusedAtom: focusedAtom, molecule: molecule, isVisible: isVisible, rootNode: moleculeNode)
        }

        scene.rootNode.addChildNode(moleculeNode)
        return scene
    }

    // MARK: - Color Determination

    public static func colorForAtom(
        _ atom: Atom,
        in molecule: Molecule,
        scheme: ColorScheme
    ) -> UIColor {
        switch scheme {
        case .cpk:
            return atom.element.uiColor

        case .rainbow:
            let minSeq = molecule.minResSeq
            let maxSeq = molecule.maxResSeq
            let range = max(1, maxSeq - minSeq)
            let fraction = max(0.0, min(1.0, CGFloat(atom.resSeq - minSeq) / CGFloat(range)))
            // Rainbow: Blue (0.66) to Red (0.0)
            let hue = (1.0 - fraction) * 0.66
            return UIColor(hue: hue, saturation: 0.85, brightness: 0.95, alpha: 1.0)

        case .secondaryStructure:
            if atom.isHelix {
                return UIColor(red: 0.75, green: 0.15, blue: 0.83, alpha: 1.0) // Magenta
            } else if atom.isSheet {
                return UIColor(red: 0.92, green: 0.70, blue: 0.03, alpha: 1.0) // Gold
            } else {
                return UIColor(red: 0.39, green: 0.45, blue: 0.55, alpha: 1.0) // Slate loop
            }

        case .hydrophobicity:
            let rName = atom.resName.uppercased()
            let hydrophobicResidues = Set(["ALA", "VAL", "LEU", "ILE", "MET", "PHE", "TRP", "PRO"])
            if hydrophobicResidues.contains(rName) {
                return UIColor(red: 0.98, green: 0.45, blue: 0.09, alpha: 1.0) // Warm orange
            } else {
                return UIColor(red: 0.02, green: 0.71, blue: 0.83, alpha: 1.0) // Cool cyan
            }

        case .chain:
            let chainPalette: [Int64] = [
                0x3B82F6, 0x10B981, 0xF59E0B, 0xEC4899,
                0x8B5CF6, 0x06B6D4, 0xEF4444, 0x84CC16
            ]
            let code = atom.chainId.unicodeScalars.first?.value ?? 0
            let idx = Int(code) % chainPalette.count
            let hex = chainPalette[idx]
            let r = CGFloat((hex >> 16) & 0xFF) / 255.0
            let g = CGFloat((hex >> 8) & 0xFF) / 255.0
            let b = CGFloat(hex & 0xFF) / 255.0
            return UIColor(red: r, green: g, blue: b, alpha: 1.0)

        case .bFactor:
            let minB = molecule.minB
            let maxB = molecule.maxB
            let range = max(1.0, maxB - minB)
            let fraction = max(0.0, min(1.0, (atom.tempFactor - minB) / range))
            let hue = CGFloat(1.0 - fraction) * 0.66
            return UIColor(hue: hue, saturation: 0.9, brightness: 0.95, alpha: 1.0)

        case .residue:
            let rName = atom.resName.uppercased()
            switch rName {
            case "ASP", "GLU":
                return UIColor(red: 0.94, green: 0.27, blue: 0.27, alpha: 1.0) // Acidic: Red
            case "LYS", "ARG", "HIS":
                return UIColor(red: 0.23, green: 0.51, blue: 0.96, alpha: 1.0) // Basic: Blue
            case "SER", "THR", "ASN", "GLN":
                return UIColor(red: 0.13, green: 0.77, blue: 0.37, alpha: 1.0) // Polar: Green
            case "ALA", "VAL", "LEU", "ILE", "MET":
                return UIColor(red: 0.58, green: 0.64, blue: 0.72, alpha: 1.0) // Aliphatic: Gray
            case "PHE", "TYR", "TRP":
                return UIColor(red: 0.66, green: 0.32, blue: 0.87, alpha: 1.0) // Aromatic: Purple
            case "CYS":
                return UIColor(red: 0.92, green: 0.70, blue: 0.03, alpha: 1.0) // Cysteine: Yellow
            case "GLY", "PRO":
                return UIColor(red: 0.98, green: 0.45, blue: 0.09, alpha: 1.0) // Special: Orange
            default:
                return atom.element.uiColor
            }
        }
    }

    // MARK: - Geometry Builders

    private static func buildBallAndStick(
        molecule: Molecule,
        isVisible: [Bool],
        settings: RenderSettings,
        rootNode: SCNNode
    ) {
        // Spheres for atoms
        for i in 0..<molecule.atoms.count {
            guard isVisible[i] else { continue }
            let atom = molecule.atoms[i]
            let radius = CGFloat(max(0.24, atom.element.covRadius * 0.45))
            let sphere = SCNSphere(radius: radius)
            sphere.segmentCount = 18
            let color = colorForAtom(atom, in: molecule, scheme: settings.colorScheme)
            sphere.firstMaterial = materialWithColor(color, specular: 0.7)

            let node = SCNNode(geometry: sphere)
            node.position = SCNVector3(atom.x, atom.y, atom.z)
            node.name = "atom_\(atom.serial)"
            rootNode.addChildNode(node)
        }

        // Bonds
        for bond in molecule.bonds {
            guard isVisible[bond.atom1Index] && isVisible[bond.atom2Index] else { continue }
            let a1 = molecule.atoms[bond.atom1Index]
            let a2 = molecule.atoms[bond.atom2Index]
            let c1 = colorForAtom(a1, in: molecule, scheme: settings.colorScheme)
            let p1 = SCNVector3(a1.x, a1.y, a1.z)
            let p2 = SCNVector3(a2.x, a2.y, a2.z)

            let bondNode = cylinderBetween(p1: p1, p2: p2, radius: 0.12, color: c1)
            bondNode.name = "bond_\(a1.serial)_\(a2.serial)"
            rootNode.addChildNode(bondNode)
        }
    }

    private static func buildSpacefill(
        molecule: Molecule,
        isVisible: [Bool],
        settings: RenderSettings,
        rootNode: SCNNode
    ) {
        for i in 0..<molecule.atoms.count {
            guard isVisible[i] else { continue }
            let atom = molecule.atoms[i]
            let radius = CGFloat(max(0.6, atom.element.vdwRadius * 0.72))
            let sphere = SCNSphere(radius: radius)
            sphere.segmentCount = 20
            let color = colorForAtom(atom, in: molecule, scheme: settings.colorScheme)
            sphere.firstMaterial = materialWithColor(color, specular: 0.6)

            let node = SCNNode(geometry: sphere)
            node.position = SCNVector3(atom.x, atom.y, atom.z)
            node.name = "atom_\(atom.serial)"
            rootNode.addChildNode(node)
        }
    }

    private static func buildSticks(
        molecule: Molecule,
        isVisible: [Bool],
        settings: RenderSettings,
        rootNode: SCNNode
    ) {
        // Atoms as small nodes
        for i in 0..<molecule.atoms.count {
            guard isVisible[i] else { continue }
            let atom = molecule.atoms[i]
            let sphere = SCNSphere(radius: 0.22)
            sphere.segmentCount = 12
            let color = colorForAtom(atom, in: molecule, scheme: settings.colorScheme)
            sphere.firstMaterial = materialWithColor(color, specular: 0.5)

            let node = SCNNode(geometry: sphere)
            node.position = SCNVector3(atom.x, atom.y, atom.z)
            node.name = "atom_\(atom.serial)"
            rootNode.addChildNode(node)
        }

        // Bonds as sticks
        for bond in molecule.bonds {
            guard isVisible[bond.atom1Index] && isVisible[bond.atom2Index] else { continue }
            let a1 = molecule.atoms[bond.atom1Index]
            let a2 = molecule.atoms[bond.atom2Index]
            let c1 = colorForAtom(a1, in: molecule, scheme: settings.colorScheme)
            let p1 = SCNVector3(a1.x, a1.y, a1.z)
            let p2 = SCNVector3(a2.x, a2.y, a2.z)

            let bondNode = cylinderBetween(p1: p1, p2: p2, radius: 0.20, color: c1)
            bondNode.name = "bond_\(a1.serial)_\(a2.serial)"
            rootNode.addChildNode(bondNode)
        }
    }

    private static func buildRibbonAndBackbone(
        molecule: Molecule,
        isVisible: [Bool],
        settings: RenderSettings,
        isRibbon: Bool,
        rootNode: SCNNode
    ) {
        // Group CA atoms by chain
        var chainCas: [String: [Atom]] = [:]
        for a in molecule.atoms where a.isAlphaCarbon {
            chainCas[a.chainId, default: []].append(a)
        }

        for (_, cas) in chainCas {
            guard cas.count > 1 else { continue }
            for k in 0..<(cas.count - 1) {
                let ca1 = cas[k]
                let ca2 = cas[k + 1]

                // Distance check: sequential peptide bonds are ~3.8 Å
                let dx = ca1.x - ca2.x
                let dy = ca1.y - ca2.y
                let dz = ca1.z - ca2.z
                let dist = sqrt(dx * dx + dy * dy + dz * dz)
                guard dist < 5.0 else { continue }

                let color = colorForAtom(ca1, in: molecule, scheme: settings.colorScheme)
                let p1 = SCNVector3(ca1.x, ca1.y, ca1.z)
                let p2 = SCNVector3(ca2.x, ca2.y, ca2.z)

                let radius: CGFloat
                if isRibbon {
                    if ca1.isHelix {
                        radius = 0.42 // Broad helical cylinder
                    } else if ca1.isSheet {
                        radius = 0.36 // Sheet cylinder
                    } else {
                        radius = 0.20 // Flexible coil
                    }
                } else {
                    radius = 0.25 // Standard backbone tube
                }

                let segment = cylinderBetween(p1: p1, p2: p2, radius: radius, color: color)
                rootNode.addChildNode(segment)

                // Joint sphere
                let joint = SCNSphere(radius: radius * 1.05)
                joint.segmentCount = 12
                joint.firstMaterial = materialWithColor(color, specular: 0.6)
                let jointNode = SCNNode(geometry: joint)
                jointNode.position = p1
                jointNode.name = "atom_\(ca1.serial)"
                rootNode.addChildNode(jointNode)
            }
            if let lastCa = cas.last {
                let color = colorForAtom(lastCa, in: molecule, scheme: settings.colorScheme)
                let joint = SCNSphere(radius: 0.25)
                joint.firstMaterial = materialWithColor(color, specular: 0.6)
                let jointNode = SCNNode(geometry: joint)
                jointNode.position = SCNVector3(lastCa.x, lastCa.y, lastCa.z)
                jointNode.name = "atom_\(lastCa.serial)"
                rootNode.addChildNode(jointNode)
            }
        }

        // Hetero atoms (ligands/substrates) are rendered in ball-and-stick so they stand out
        for i in 0..<molecule.atoms.count {
            guard isVisible[i] else { continue }
            let a = molecule.atoms[i]
            if a.isHetero && !a.isWater {
                let sphere = SCNSphere(radius: CGFloat(max(0.3, a.element.covRadius * 0.5)))
                sphere.segmentCount = 16
                sphere.firstMaterial = materialWithColor(a.element.uiColor, specular: 0.7)
                let node = SCNNode(geometry: sphere)
                node.position = SCNVector3(a.x, a.y, a.z)
                node.name = "atom_\(a.serial)"
                rootNode.addChildNode(node)
            }
        }
    }

    private static func buildWireframe(
        molecule: Molecule,
        isVisible: [Bool],
        settings: RenderSettings,
        rootNode: SCNNode
    ) {
        for bond in molecule.bonds {
            guard isVisible[bond.atom1Index] && isVisible[bond.atom2Index] else { continue }
            let a1 = molecule.atoms[bond.atom1Index]
            let a2 = molecule.atoms[bond.atom2Index]
            let c1 = colorForAtom(a1, in: molecule, scheme: settings.colorScheme)
            let p1 = SCNVector3(a1.x, a1.y, a1.z)
            let p2 = SCNVector3(a2.x, a2.y, a2.z)

            let bondNode = cylinderBetween(p1: p1, p2: p2, radius: 0.05, color: c1)
            rootNode.addChildNode(bondNode)
        }
    }

    // MARK: - Highlights & Contacts

    private static func buildDisulfideBonds(
        molecule: Molecule,
        isVisible: [Bool],
        rootNode: SCNNode
    ) {
        let goldColor = UIColor(red: 0.98, green: 0.80, blue: 0.08, alpha: 1.0)
        for bond in molecule.disulfideBonds {
            let sgAtoms = molecule.atoms.filter {
                $0.resName.caseInsensitiveCompare("CYS") == .orderedSame &&
                $0.name == "SG" &&
                ($0.resSeq == bond.cys1Seq || $0.resSeq == bond.cys2Seq)
            }
            if sgAtoms.count >= 2 {
                let a1 = sgAtoms[0]
                let a2 = sgAtoms[1]
                let p1 = SCNVector3(a1.x, a1.y, a1.z)
                let p2 = SCNVector3(a2.x, a2.y, a2.z)
                let bridgeNode = cylinderBetween(p1: p1, p2: p2, radius: 0.18, color: goldColor)
                bridgeNode.name = "disulfide_\(bond.id)"
                rootNode.addChildNode(bridgeNode)
            }
        }
    }

    private static func buildPolarContacts(
        molecule: Molecule,
        isVisible: [Bool],
        rootNode: SCNNode
    ) {
        let cyanColor = UIColor(red: 0.22, green: 0.74, blue: 0.97, alpha: 0.85)
        for contact in molecule.polarContacts {
            let p1 = SCNVector3(contact.x1, contact.y1, contact.z1)
            let p2 = SCNVector3(contact.x2, contact.y2, contact.z2)
            let line = cylinderBetween(p1: p1, p2: p2, radius: 0.06, color: cyanColor)
            line.name = "polar_\(contact.id)"
            rootNode.addChildNode(line)
        }
    }

    private static func buildFocusHighlight(
        focusedAtom: Atom,
        molecule: Molecule,
        isVisible: [Bool],
        rootNode: SCNNode
    ) {
        // Focus ring (Torus)
        let ring = SCNTorus(ringRadius: CGFloat(max(0.5, focusedAtom.element.covRadius + 0.3)), pipeRadius: 0.06)
        let ringMaterial = materialWithColor(UIColor.cyan, specular: 1.0)
        ringMaterial.emission.contents = UIColor.cyan
        ring.firstMaterial = ringMaterial

        let ringNode = SCNNode(geometry: ring)
        ringNode.position = SCNVector3(focusedAtom.x, focusedAtom.y, focusedAtom.z)
        ringNode.name = "focusRing"
        rootNode.addChildNode(ringNode)

        // H-Bonds / Polar Contacts from focused atom to nearby atoms
        let cyanColor = UIColor(red: 0.22, green: 0.74, blue: 0.97, alpha: 1.0)
        let polarSyms = Set(["N", "O", "S"])
        if polarSyms.contains(focusedAtom.element.symbol) {
            for other in molecule.atoms {
                if other.serial == focusedAtom.serial { continue }
                if other.isWater { continue }
                if !polarSyms.contains(other.element.symbol) { continue }
                if other.chainId == focusedAtom.chainId && abs(other.resSeq - focusedAtom.resSeq) < 2 { continue }

                let dx = focusedAtom.x - other.x
                let dy = focusedAtom.y - other.y
                let dz = focusedAtom.z - other.z
                let distSq = dx * dx + dy * dy + dz * dz
                if distSq >= (2.4 * 2.4) && distSq <= (3.5 * 3.5) {
                    let p1 = SCNVector3(focusedAtom.x, focusedAtom.y, focusedAtom.z)
                    let p2 = SCNVector3(other.x, other.y, other.z)
                    let bondNode = cylinderBetween(p1: p1, p2: p2, radius: 0.08, color: cyanColor)
                    bondNode.name = "focusedHBond_\(other.serial)"
                    rootNode.addChildNode(bondNode)
                }
            }
        }
    }

    // MARK: - Cylinder Utility

    public static func cylinderBetween(
        p1: SCNVector3,
        p2: SCNVector3,
        radius: CGFloat,
        color: UIColor
    ) -> SCNNode {
        let dx = p2.x - p1.x
        let dy = p2.y - p1.y
        let dz = p2.z - p1.z
        let distance = sqrt(dx * dx + dy * dy + dz * dz)
        guard distance > 0.0001 else { return SCNNode() }

        let cylinder = SCNCylinder(radius: radius, height: CGFloat(distance))
        cylinder.radialSegmentCount = 12
        cylinder.firstMaterial = materialWithColor(color, specular: 0.6)

        let node = SCNNode(geometry: cylinder)
        node.position = SCNVector3((p1.x + p2.x) / 2.0, (p1.y + p2.y) / 2.0, (p1.z + p2.z) / 2.0)

        // Rotate from (0, 1, 0) to direction
        let dir = SCNVector3(dx / distance, dy / distance, dz / distance)
        let yAxis = SCNVector3(0, 1, 0)
        let cross = SCNVector3(
            yAxis.y * dir.z - yAxis.z * dir.y,
            yAxis.z * dir.x - yAxis.x * dir.z,
            yAxis.x * dir.y - yAxis.y * dir.x
        )
        let crossLen = sqrt(cross.x * cross.x + cross.y * cross.y + cross.z * cross.z)

        if crossLen > 0.0001 {
            let axis = SCNVector3(cross.x / crossLen, cross.y / crossLen, cross.z / crossLen)
            let dot = max(-1.0, min(1.0, dir.y))
            let angle = acos(dot)
            node.rotation = SCNVector4(axis.x, axis.y, axis.z, angle)
        } else if dir.y < 0 {
            node.rotation = SCNVector4(1, 0, 0, Float.pi)
        }

        return node
    }

    private static func materialWithColor(_ color: UIColor, specular: CGFloat = 0.5) -> SCNMaterial {
        let mat = SCNMaterial()
        mat.diffuse.contents = color
        mat.specular.contents = UIColor(white: specular, alpha: 1.0)
        mat.shininess = 20.0
        mat.lightingModel = .phong
        return mat
    }
}

#endif
