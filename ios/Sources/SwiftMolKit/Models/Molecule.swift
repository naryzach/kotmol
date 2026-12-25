import Foundation
#if canImport(SwiftUI)
import SwiftUI
#endif

public struct Atom: Codable, Identifiable, Equatable, Hashable, Sendable {
    public let serial: Int
    public let name: String
    public let element: Element
    public let resName: String
    public let chainId: String
    public let resSeq: Int
    public let x: Float
    public let y: Float
    public let z: Float
    public let occupancy: Float
    public let tempFactor: Float
    public let isHetero: Bool
    public let isHelix: Bool
    public let isSheet: Bool

    public var id: Int { serial }

    public init(
        serial: Int,
        name: String,
        element: Element,
        resName: String,
        chainId: String,
        resSeq: Int,
        x: Float,
        y: Float,
        z: Float,
        occupancy: Float = 1.0,
        tempFactor: Float = 0.0,
        isHetero: Bool = false,
        isHelix: Bool = false,
        isSheet: Bool = false
    ) {
        self.serial = serial
        self.name = name
        self.element = element
        self.resName = resName
        self.chainId = chainId
        self.resSeq = resSeq
        self.x = x
        self.y = y
        self.z = z
        self.occupancy = occupancy
        self.tempFactor = tempFactor
        self.isHetero = isHetero
        self.isHelix = isHelix
        self.isSheet = isSheet
    }

    public var isWater: Bool {
        resName.caseInsensitiveCompare("HOH") == .orderedSame ||
        resName.caseInsensitiveCompare("WAT") == .orderedSame
    }

    public var isBackbone: Bool {
        name == "CA" || name == "N" || name == "C" || name == "O" || name == "OXT"
    }

    public var isAlphaCarbon: Bool {
        name == "CA"
    }

    public var isSideChain: Bool {
        !isBackbone && !isWater && !isHetero
    }
}

public struct DisulfideBond: Codable, Identifiable, Equatable, Hashable, Sendable {
    public var id: String { "\(cys1Seq)-\(cys2Seq)" }
    public let cys1Seq: Int
    public let cys2Seq: Int
    public let distance: Float

    public init(cys1Seq: Int, cys2Seq: Int, distance: Float) {
        self.cys1Seq = cys1Seq
        self.cys2Seq = cys2Seq
        self.distance = distance
    }
}

public struct PolarContact: Codable, Identifiable, Equatable, Hashable, Sendable {
    public var id: String { "\(res1Seq).\(atom1Name)-\(res2Seq).\(atom2Name)" }
    public let atom1Name: String
    public let res1Name: String
    public let res1Seq: Int
    public let atom2Name: String
    public let res2Name: String
    public let res2Seq: Int
    public let distance: Float
    public let x1: Float
    public let y1: Float
    public let z1: Float
    public let x2: Float
    public let y2: Float
    public let z2: Float

    public init(
        atom1Name: String,
        res1Name: String,
        res1Seq: Int,
        atom2Name: String,
        res2Name: String,
        res2Seq: Int,
        distance: Float,
        x1: Float,
        y1: Float,
        z1: Float,
        x2: Float,
        y2: Float,
        z2: Float
    ) {
        self.atom1Name = atom1Name
        self.res1Name = res1Name
        self.res1Seq = res1Seq
        self.atom2Name = atom2Name
        self.res2Name = res2Name
        self.res2Seq = res2Seq
        self.distance = distance
        self.x1 = x1
        self.y1 = y1
        self.z1 = z1
        self.x2 = x2
        self.y2 = y2
        self.z2 = z2
    }
}

public struct CustomAnnotation: Codable, Identifiable, Equatable, Hashable, Sendable {
    public let id: String
    public let resSeq: Int
    public let resName: String
    public let text: String
    public let colorHex: Int64

    public init(
        id: String = UUID().uuidString,
        resSeq: Int,
        resName: String = "",
        text: String,
        colorHex: Int64 = 0x38BDF8
    ) {
        self.id = id
        self.resSeq = resSeq
        self.resName = resName
        self.text = text
        self.colorHex = colorHex
    }
}

public struct Bond: Codable, Equatable, Hashable, Sendable {
    public let atom1Index: Int
    public let atom2Index: Int
    public let order: Int

    public init(atom1Index: Int, atom2Index: Int, order: Int = 1) {
        self.atom1Index = atom1Index
        self.atom2Index = atom2Index
        self.order = order
    }
}

public struct Chain: Codable, Identifiable, Equatable, Hashable, Sendable {
    public let id: String
    public let atomCount: Int
    public let residueCount: Int

    public init(id: String, atomCount: Int, residueCount: Int) {
        self.id = id
        self.atomCount = atomCount
        self.residueCount = residueCount
    }
}

public struct Molecule: Codable, Identifiable, Equatable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let atoms: [Atom]
    public let bonds: [Bond]
    public let chains: [Chain]
    public let center: [Float] // [cx, cy, cz]
    public let maxExtent: Float // Bounding sphere radius
    public let formula: String
    public let molecularWeight: Float

    public var totalAtoms: Int { atoms.count }
    public var totalBonds: Int { bonds.count }
    public var totalChains: Int { chains.count }

    public let minB: Float
    public let maxB: Float
    public let minResSeq: Int
    public let maxResSeq: Int

    public let disulfideBonds: [DisulfideBond]
    public let polarContacts: [PolarContact]

    public var helixResidueCount: Int {
        atoms.filter { $0.isAlphaCarbon && $0.isHelix }.count
    }

    public var sheetResidueCount: Int {
        atoms.filter { $0.isAlphaCarbon && $0.isSheet }.count
    }

    public var totalResidues: Int {
        atoms.filter { $0.isAlphaCarbon }.count
    }

    public init(
        id: String,
        title: String,
        atoms: [Atom],
        bonds: [Bond],
        chains: [Chain],
        center: [Float],
        maxExtent: Float,
        formula: String,
        molecularWeight: Float
    ) {
        self.id = id
        self.title = title
        self.atoms = atoms
        self.bonds = bonds
        self.chains = chains
        self.center = center
        self.maxExtent = maxExtent
        self.formula = formula
        self.molecularWeight = molecularWeight

        self.minB = atoms.map(\.tempFactor).min() ?? 0.0
        self.maxB = atoms.map(\.tempFactor).max() ?? 100.0

        let nonHeteroRes = atoms.filter { !$0.isHetero }.map(\.resSeq)
        self.minResSeq = nonHeteroRes.min() ?? 1
        self.maxResSeq = nonHeteroRes.max() ?? 100

        // Disulfide bonds
        var disulfides: [DisulfideBond] = []
        let cysSg = atoms.filter { $0.resName.caseInsensitiveCompare("CYS") == .orderedSame && $0.name == "SG" }
        if cysSg.count > 1 {
            for i in 0..<cysSg.count {
                for j in (i + 1)..<cysSg.count {
                    let a1 = cysSg[i]
                    let a2 = cysSg[j]
                    let dx = a1.x - a2.x
                    let dy = a1.y - a2.y
                    let dz = a1.z - a2.z
                    let dist = sqrt(dx * dx + dy * dy + dz * dz)
                    if dist >= 1.8 && dist <= 2.5 {
                        disulfides.append(DisulfideBond(cys1Seq: a1.resSeq, cys2Seq: a2.resSeq, distance: dist))
                    }
                }
            }
        }
        self.disulfideBonds = disulfides

        // Polar contacts
        var contacts: [PolarContact] = []
        let polarAtoms = atoms.filter {
            !$0.isWater && ($0.element.symbol == "N" || $0.element.symbol == "O" || $0.element.symbol == "S")
        }
        let maxContacts = 200
        outer: for i in 0..<polarAtoms.count {
            let a1 = polarAtoms[i]
            for j in (i + 1)..<polarAtoms.count {
                let a2 = polarAtoms[j]
                if a1.chainId == a2.chainId && abs(a1.resSeq - a2.resSeq) < 2 {
                    continue
                }
                let dx = a1.x - a2.x
                let dy = a1.y - a2.y
                let dz = a1.z - a2.z
                let distSq = dx * dx + dy * dy + dz * dz
                if distSq >= (2.4 * 2.4) && distSq <= (3.3 * 3.3) {
                    contacts.append(
                        PolarContact(
                            atom1Name: a1.name,
                            res1Name: a1.resName,
                            res1Seq: a1.resSeq,
                            atom2Name: a2.name,
                            res2Name: a2.resName,
                            res2Seq: a2.resSeq,
                            distance: sqrt(distSq),
                            x1: a1.x, y1: a1.y, z1: a1.z,
                            x2: a2.x, y2: a2.y, z2: a2.z
                        )
                    )
                    if contacts.count >= maxContacts {
                        break outer
                    }
                }
            }
        }
        self.polarContacts = contacts
    }

    public static let empty = Molecule(
        id: "EMPTY",
        title: "No Molecule Loaded",
        atoms: [],
        bonds: [],
        chains: [],
        center: [0.0, 0.0, 0.0],
        maxExtent: 10.0,
        formula: "",
        molecularWeight: 0.0
    )
}

public enum Representation: String, CaseIterable, Codable, Sendable {
    case ribbon = "Ribbon (Cartoon)"
    case ballAndStick = "Ball & Stick"
    case spacefill = "Spacefill (vdW)"
    case sticks = "Sticks"
    case backbone = "Backbone Trace"
    case wireframe = "Wireframe"

    public var displayName: String { rawValue }
}

public enum ColorScheme: String, CaseIterable, Codable, Sendable {
    case cpk = "Element (CPK)"
    case rainbow = "Rainbow (N→C)"
    case secondaryStructure = "Secondary Struct"
    case hydrophobicity = "Hydrophobicity"
    case chain = "By Chain"
    case bFactor = "B-Factor Heat"
    case residue = "Residue Type"

    public var displayName: String { rawValue }
}

public enum LabelMode: String, CaseIterable, Codable, Sendable {
    case none = "No Labels"
    case keySites = "Key Sites (S-S)"
    case every5 = "Every 5th Residue"
    case allResidues = "All Residues"
    case ligands = "Ligands & Hetero"

    public var displayName: String { rawValue }
}

public enum BackgroundTheme: String, CaseIterable, Codable, Sendable {
    case darkSlate = "Dark Slate"
    case deepBlack = "Deep Black"
    case navy = "Navy Blueprint"
    case publicationLight = "Publication Light"

    public var displayName: String { rawValue }

    public var rgb: (Float, Float, Float) {
        switch self {
        case .darkSlate: return (0.043, 0.059, 0.098)
        case .deepBlack: return (0.0, 0.0, 0.0)
        case .navy: return (0.039, 0.098, 0.184)
        case .publicationLight: return (0.965, 0.973, 0.980)
        }
    }

    public var isDark: Bool {
        self != .publicationLight
    }

    #if canImport(SwiftUI)
    public var swiftUIColor: Color {
        let (r, g, b) = rgb
        return Color(red: Double(r), green: Double(g), blue: Double(b))
    }
    #endif
}
