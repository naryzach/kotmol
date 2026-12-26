import Foundation

/// A hydrogen bond, from the residue that is looked at to something around it.
public struct HBondPair: Identifiable, Equatable, Hashable, Sendable {
    public let indexA: Int
    public let indexB: Int
    public let atomA: Atom
    public let atomB: Atom
    public let distance: Float

    public var id: String { "\(indexA)-\(indexB)" }
}

public struct ResidueIdentifier: Equatable, Hashable, Sendable {
    public let chainId: String
    public let resSeq: Int
    public let insCode: String

    public init(chainId: String, resSeq: Int, insCode: String = "") {
        self.chainId = chainId
        self.resSeq = resSeq
        self.insCode = insCode
    }

    init(_ atom: Atom) { self.init(chainId: atom.chainId, resSeq: atom.resSeq, insCode: atom.insCode) }
}

public struct FocusInteractionPocket: Equatable, Sendable {
    public let hBondPairs: [HBondPair]
    public let pocketResidues: Set<ResidueIdentifier>
    public let pocketAtomIndices: Set<Int>
}

public extension Molecule {
    static let hBondDistances: ClosedRange<Float> = 2.1...3.6

    /// Hydrogen bonds between the residue of an atom and everything around it, the shortest first. All of its polar atoms count
    /// (N, O, S and F). Waters are left out when `filterWaters` is set.
    func focusedHBondPairs(for focusedAtom: Atom, filterWaters: Bool = false) -> [HBondPair] {
        func counts(_ a: Atom) -> Bool {
            switch a.element.atomicNumber {
            case 7, 8, 9, 16: return !(filterWaters && a.isWater)
            default: return false
            }
        }
        let reach = Self.hBondDistances.upperBound
        let own = atoms.indices.filter { atoms[$0].isSameResidue(as: focusedAtom) && counts(atoms[$0]) }
        var pairs: [HBondPair] = []
        for i in own {
            let a = atoms[i]
            for j in atoms.indices {
                let b = atoms[j]
                guard abs(a.x - b.x) <= reach, abs(a.y - b.y) <= reach, abs(a.z - b.z) <= reach, !b.isSameResidue(as: a), counts(b) else { continue }
                // The backbones of neighbors are always this close.
                if a.isBackbone && b.isBackbone && a.chainId == b.chainId && abs(a.resSeq - b.resSeq) < 2 { continue }
                let distance = a.distance(to: b)
                if Self.hBondDistances.contains(distance) { pairs.append(HBondPair(indexA: i, indexB: j, atomA: a, atomB: b, distance: distance)) }
            }
        }
        return pairs.sorted { $0.distance < $1.distance }
    }

    /// The residue of an atom, and all residues and waters that it has hydrogen bonds with.
    func focusInteractionPocket(for focusedAtom: Atom, filterWaters: Bool = false) -> FocusInteractionPocket {
        let pairs = focusedHBondPairs(for: focusedAtom, filterWaters: filterWaters)
        let residues = Set([ResidueIdentifier(focusedAtom)] + pairs.map { ResidueIdentifier($0.atomB) })
        return FocusInteractionPocket(
            hBondPairs: pairs,
            pocketResidues: residues,
            pocketAtomIndices: Set(atoms.indices.filter { residues.contains(ResidueIdentifier(atoms[$0])) })
        )
    }
}
