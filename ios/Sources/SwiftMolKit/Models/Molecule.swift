import Foundation

public struct Atom: Equatable, Hashable, Sendable {
    /// The number in the file. It may occur more than once, so it does not tell atoms apart.
    public let serial: Int
    public let name: String
    public let element: Element
    public let resName: String
    public let chainId: String
    public let resSeq: Int
    /// Tells apart residues of the same number, as in 52 and 52A. Mostly empty.
    public let insCode: String
    public internal(set) var x: Float
    public internal(set) var y: Float
    public internal(set) var z: Float
    public let occupancy: Float
    public let tempFactor: Float
    public internal(set) var isHetero: Bool
    public internal(set) var isHelix: Bool
    public internal(set) var isSheet: Bool

    public init(
        serial: Int,
        name: String,
        element: Element,
        resName: String,
        chainId: String,
        resSeq: Int,
        insCode: String = "",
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
        self.insCode = insCode
        self.x = x
        self.y = y
        self.z = z
        self.occupancy = occupancy
        self.tempFactor = tempFactor
        self.isHetero = isHetero
        self.isHelix = isHelix
        self.isSheet = isSheet
    }

    var place: SIMD3<Float> { SIMD3(x, y, z) }

    public var isWater: Bool { Self.waters.contains(resName) }

    public var isNucleotide: Bool { Self.nucleotides.contains(resName) }

    public var isBackbone: Bool {
        guard !isHetero else { return false }
        if isNucleotide { return Self.phosphate.contains(name) || name.hasSuffix("'") || name.hasSuffix("*") }
        return Self.peptide.contains(name)
    }

    public var isSideChain: Bool { !isHetero && !isWater && !isBackbone }

    /// The calcium ion has the same name, "CA".
    public var isAlphaCarbon: Bool { name == "CA" && element.atomicNumber == 6 }

    /// For example "LYS 52A".
    public var residueLabel: String { "\(resName) \(resSeq)\(insCode)" }

    func isSameResidue(as other: Atom) -> Bool { resSeq == other.resSeq && chainId == other.chainId && insCode == other.insCode }

    func distance(to other: Atom) -> Float {
        let dx = x - other.x, dy = y - other.y, dz = z - other.z
        return (dx * dx + dy * dy + dz * dz).squareRoot()
    }

    private static let waters: Set<String> = ["HOH", "WAT", "DOD", "H2O", "SOL", "TIP", "TIP3"]
    private static let nucleotides: Set<String> = ["A", "C", "G", "U", "I", "N", "DA", "DC", "DG", "DT", "DU", "DI", "DN"]
    private static let phosphate: Set<String> = ["P", "OP1", "OP2", "OP3", "O1P", "O2P", "O3P"]
    private static let peptide: Set<String> = ["CA", "N", "C", "O", "OXT", "H", "HN", "HA", "HA2", "HA3", "H1", "H2", "H3"]
}

public struct Bond: Equatable, Hashable, Sendable {
    public let atom1Index: Int
    public let atom2Index: Int

    public init(atom1Index: Int, atom2Index: Int) {
        self.atom1Index = atom1Index
        self.atom2Index = atom2Index
    }
}

/// Two atoms at a distance worth showing: a disulfide bridge or a polar contact.
public struct Contact: Identifiable, Equatable, Hashable, Sendable {
    public let atom1Index: Int
    public let atom2Index: Int
    public let distance: Float

    public var id: String { "\(atom1Index)-\(atom2Index)" }
}

/// Neighboring atoms of the list that belong together.
public struct Residue: Equatable, Sendable {
    public let first: Int
    public let last: Int
    /// The atom that the ribbon goes through, or nil for what is not part of a chain.
    public internal(set) var trace: Int?

    public var atoms: ClosedRange<Int> { first...last }
}

public struct Chain: Identifiable, Equatable, Hashable, Sendable {
    public let id: String
    public let atomCount: Int
    public let residueCount: Int

    public init(id: String, atomCount: Int, residueCount: Int) {
        self.id = id
        self.atomCount = atomCount
        self.residueCount = residueCount
    }
}

/// A structure as it was read. Every reading makes another one: a changed file may have the same name and size.
public final class Molecule: Identifiable, Sendable {
    public let id: String
    public let title: String
    public let atoms: [Atom]
    public let bonds: [Bond]
    public let chains: [Chain]
    /// Where the middle of the structure was in the file: `[x, y, z]`. The atoms are placed around 0.
    public let center: [Float]
    /// Radius of a sphere around everything, in Å.
    public let maxExtent: Float
    public let formula: String
    public let molecularWeight: Float
    /// Files from NMR hold many models. Only the first one is shown.
    public let modelCount: Int

    public let residues: [Residue]
    /// Unbroken pieces of the chains, as indices of `residues`.
    public let segments: [[Int]]
    public let disulfideBonds: [Contact]
    public let polarContacts: [Contact]
    public let minB: Float
    public let maxB: Float
    /// First and last residue number of every chain.
    public let chainRanges: [String: ClosedRange<Int>]
    public let helixResidueCount: Int
    public let sheetResidueCount: Int
    public let totalResidues: Int

    public var totalAtoms: Int { atoms.count }
    public var totalBonds: Int { bonds.count }
    public var totalChains: Int { chains.count }

    public init(
        id: String,
        title: String,
        atoms: [Atom],
        bonds: [Bond],
        chains: [Chain],
        center: [Float],
        maxExtent: Float,
        formula: String,
        molecularWeight: Float,
        modelCount: Int = 1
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
        self.modelCount = modelCount

        var residues = Backbone.residues(of: atoms)
        segments = Backbone.segments(of: atoms, residues)
        // A ligand may have an atom of the same name as the chain has. It is not a part of it.
        let inChain = Set(segments.joined())
        for r in residues.indices where atoms[residues[r].first].isHetero && !inChain.contains(r) { residues[r].trace = nil }
        self.residues = residues

        disulfideBonds = Contacts.disulfides(atoms)
        polarContacts = Contacts.polar(atoms)
        minB = atoms.map(\.tempFactor).min() ?? 0
        maxB = atoms.map(\.tempFactor).max() ?? 100

        let traced = residues.compactMap { $0.trace.map { atoms[$0] } }
        chainRanges = Dictionary(grouping: traced, by: \.chainId).mapValues { all in
            all.reduce(all[0].resSeq...all[0].resSeq) { min($0.lowerBound, $1.resSeq)...max($0.upperBound, $1.resSeq) }
        }
        helixResidueCount = traced.filter(\.isHelix).count
        sheetResidueCount = traced.filter(\.isSheet).count
        totalResidues = traced.count
    }

    /// The number of the residue that an atom belongs to.
    func residueIndex(of atom: Int) -> Int? {
        var low = 0, high = residues.count - 1
        while low <= high {
            let middle = (low + high) / 2
            if residues[middle].last < atom { low = middle + 1 } else if residues[middle].first > atom { high = middle - 1 } else { return middle }
        }
        return nil
    }

    /// The atom that stands for a residue: where its label goes.
    public func atom(chainId: String, resSeq: Int, insCode: String = "") -> Atom? {
        guard let residue = residues.first(where: {
            let a = atoms[$0.first]
            return a.resSeq == resSeq && a.chainId == chainId && a.insCode == insCode
        }) else { return nil }
        return atoms[residue.trace ?? residue.first]
    }

    /// Where the atom is in the file, not in the picture.
    public func placeInFile(_ atom: Atom) -> SIMD3<Float> { atom.place + SIMD3(center[0], center[1], center[2]) }

    public static let empty = Molecule(
        id: "", title: "", atoms: [], bonds: [], chains: [], center: [0, 0, 0], maxExtent: 10, formula: "", molecularWeight: 0
    )
}

enum Backbone {
    static func residues(of atoms: [Atom]) -> [Residue] {
        guard !atoms.isEmpty else { return [] }
        var found: [Residue] = []
        var first = 0
        for i in 1...atoms.count {
            if i < atoms.count && atoms[i].isSameResidue(as: atoms[first]) { continue }
            let all = first..<i
            let trace = all.first { atoms[$0].isAlphaCarbon } ?? all.first { atoms[$0].name == "C4'" || atoms[$0].name == "C4*" }
            found.append(Residue(first: first, last: i - 1, trace: trace))
            first = i
        }
        return found
    }

    /// Chains without their gaps: neighbors are as far apart as the bond between them allows.
    static func segments(of atoms: [Atom], _ residues: [Residue]) -> [[Int]] {
        var found: [[Int]] = []
        var current: [Int] = []
        func finish() {
            if current.count >= 2 { found.append(current) }
            current = []
        }
        for (i, residue) in residues.enumerated() {
            guard let trace = residue.trace else {
                finish()
                continue
            }
            let here = atoms[trace]
            if let last = current.last, let before = residues[last].trace.map({ atoms[$0] }) {
                let isNext = before.chainId == here.chainId && before.name == here.name && before.distance(to: here) < (here.isAlphaCarbon ? 4.6 : 8)
                if !isNext { finish() }
            }
            current.append(i)
        }
        finish()
        return found
    }
}

enum Contacts {
    /// Bridges between two cysteines.
    static func disulfides(_ atoms: [Atom]) -> [Contact] {
        func isSulfur(_ a: Atom) -> Bool { a.name == "SG" && a.resName == "CYS" }
        let grid = AtomGrid(atoms, reach: 2.5, include: isSulfur)
        var found: [Contact] = []
        for i in atoms.indices where isSulfur(atoms[i]) {
            grid.near(i) { j, distance in
                if j > i && distance >= 1.8 { found.append(Contact(atom1Index: i, atom2Index: j, distance: distance)) }
            }
        }
        return found
    }

    /// Polar atoms that are 2.4 to 3.3 Å apart, without water and without direct neighbors in the chain.
    static func polar(_ atoms: [Atom]) -> [Contact] {
        func isPolar(_ a: Atom) -> Bool {
            switch a.element.atomicNumber {
            case 7, 8, 16: return !a.isWater
            default: return false
            }
        }
        let isIncluded = atoms.map(isPolar)
        let grid = AtomGrid(atoms, reach: 3.3, include: isPolar)
        var found: [Contact] = []
        for i in atoms.indices where isIncluded[i] {
            let a = atoms[i]
            grid.near(i) { j, distance in
                let b = atoms[j]
                if j > i && distance >= 2.4 && (a.chainId != b.chainId || abs(a.resSeq - b.resSeq) >= 2) {
                    found.append(Contact(atom1Index: i, atom2Index: j, distance: distance))
                }
            }
        }
        return found
    }
}

public enum Representation: String, CaseIterable, Sendable {
    case ribbon = "Ribbon (Cartoon)"
    case ballAndStick = "Ball & Stick"
    case spacefill = "Spacefill (vdW)"
    case sticks = "Sticks"
    case backbone = "Backbone Trace"
    case wireframe = "Wireframe"

    public var displayName: String { rawValue }
}

public enum ColorScheme: String, CaseIterable, Sendable {
    case cpk = "Element (CPK)"
    case rainbow = "Rainbow (N→C)"
    case secondaryStructure = "Secondary Structure"
    case hydrophobicity = "Hydrophobicity"
    case chain = "By Chain"
    case bFactor = "B-Factor Heat"
    case residue = "Residue Type"

    public var displayName: String { rawValue }
}

public enum LabelMode: String, CaseIterable, Sendable {
    case none = "No Labels"
    case keySites = "Key Sites (S-S)"
    case every5 = "Every 5th Residue"
    case allResidues = "All Residues"
    case ligands = "Ligands & Hetero"

    public var displayName: String { rawValue }
}

public enum BackgroundTheme: String, CaseIterable, Sendable {
    case darkSlate = "Dark Slate"
    case deepBlack = "Deep Black"
    case navy = "Navy Blueprint"
    case publicationLight = "Publication Light"

    public var displayName: String { rawValue }

    public var colorHex: Int {
        switch self {
        case .darkSlate: return 0x0B0F19
        case .deepBlack: return 0x000000
        case .navy: return 0x0A192F
        case .publicationLight: return 0xF6F8FA
        }
    }

    public var isDark: Bool { self != .publicationLight }
}
