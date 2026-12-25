import Foundation

public struct HBondPair: Identifiable, Equatable, Hashable, Sendable {
    public var id: String {
        let lo = min(atomA.serial, atomB.serial)
        let hi = max(atomA.serial, atomB.serial)
        return "\(lo)-\(hi)"
    }
    public let atomA: Atom
    public let atomB: Atom
    public let distance: Float

    public init(atomA: Atom, atomB: Atom, distance: Float) {
        self.atomA = atomA
        self.atomB = atomB
        self.distance = distance
    }
}

public struct ResidueIdentifier: Equatable, Hashable, Sendable {
    public let chainId: String
    public let resSeq: Int

    public init(chainId: String, resSeq: Int) {
        self.chainId = chainId
        self.resSeq = resSeq
    }
}

public struct FocusInteractionPocket: Equatable, Sendable {
    public let focusedAtom: Atom
    public let hBondPairs: [HBondPair]
    public let pocketResidues: Set<ResidueIdentifier>
    public let pocketAtomIndices: Set<Int>

    public init(
        focusedAtom: Atom,
        hBondPairs: [HBondPair],
        pocketResidues: Set<ResidueIdentifier>,
        pocketAtomIndices: Set<Int>
    ) {
        self.focusedAtom = focusedAtom
        self.hBondPairs = hBondPairs
        self.pocketResidues = pocketResidues
        self.pocketAtomIndices = pocketAtomIndices
    }
}

public extension Molecule {
    static let polarHBondElementSymbols: Set<String> = ["N", "O", "S", "F"]
    static let hBondMinDistance: Float = 2.1
    static let hBondMaxDistance: Float = 3.6

    /// Computes residue-level polar contacts / hydrogen bonds across all polar atoms
    /// (`N`, `O`, `S`, `F`) in the focused atom's residue within `2.1–3.6 Å`.
    /// Water-mediated contacts are included unless `filterWaters` is `true`.
    func focusedHBondPairs(
        for focusedAtom: Atom,
        filterWaters: Bool = false
    ) -> [HBondPair] {
        guard !atoms.isEmpty else { return [] }

        let polarSymbols = Self.polarHBondElementSymbols
        let minDistSq = Self.hBondMinDistance * Self.hBondMinDistance
        let maxDistSq = Self.hBondMaxDistance * Self.hBondMaxDistance

        let focusPolarAtoms = atoms.filter { atom in
            atom.chainId == focusedAtom.chainId &&
            atom.resSeq == focusedAtom.resSeq &&
            (!filterWaters || !atom.isWater) &&
            polarSymbols.contains(atom.element.symbol.uppercased())
        }

        guard !focusPolarAtoms.isEmpty else { return [] }

        let candidatePolarAtoms = atoms.filter { atom in
            (!filterWaters || !atom.isWater) &&
            polarSymbols.contains(atom.element.symbol.uppercased()) &&
            !(atom.chainId == focusedAtom.chainId && atom.resSeq == focusedAtom.resSeq)
        }

        var seen: Set<String> = []
        var pairs: [HBondPair] = []

        for a in focusPolarAtoms {
            for b in candidatePolarAtoms {
                // If both are backbone atoms on the same chain, require >= 2 residue separation
                if a.chainId == b.chainId && a.isBackbone && b.isBackbone {
                    if abs(a.resSeq - b.resSeq) < 2 { continue }
                }

                let dx = a.x - b.x
                let dy = a.y - b.y
                let dz = a.z - b.z
                let distSq = dx * dx + dy * dy + dz * dz

                if distSq >= minDistSq && distSq <= maxDistSq {
                    let lo = min(a.serial, b.serial)
                    let hi = max(a.serial, b.serial)
                    let key = "\(lo)-\(hi)"
                    if seen.insert(key).inserted {
                        pairs.append(HBondPair(atomA: a, atomB: b, distance: sqrt(distSq)))
                    }
                }
            }
        }

        pairs.sort { $0.distance < $1.distance }
        return pairs
    }

    /// Computes the local interaction pocket for a focused atom: the focused residue plus all
    /// H-bond partner residues (and water partners unless `filterWaters` is enabled).
    func focusInteractionPocket(
        for focusedAtom: Atom,
        filterWaters: Bool = false
    ) -> FocusInteractionPocket {
        let pairs = focusedHBondPairs(for: focusedAtom, filterWaters: filterWaters)

        var pocketResidues: Set<ResidueIdentifier> = [
            ResidueIdentifier(chainId: focusedAtom.chainId, resSeq: focusedAtom.resSeq)
        ]

        for pair in pairs {
            pocketResidues.insert(ResidueIdentifier(chainId: pair.atomA.chainId, resSeq: pair.atomA.resSeq))
            pocketResidues.insert(ResidueIdentifier(chainId: pair.atomB.chainId, resSeq: pair.atomB.resSeq))
        }

        var pocketIndices: Set<Int> = []
        for (index, atom) in atoms.enumerated() {
            if filterWaters && atom.isWater { continue }
            let resId = ResidueIdentifier(chainId: atom.chainId, resSeq: atom.resSeq)
            if pocketResidues.contains(resId) {
                pocketIndices.insert(index)
            }
        }

        return FocusInteractionPocket(
            focusedAtom: focusedAtom,
            hBondPairs: pairs,
            pocketResidues: pocketResidues,
            pocketAtomIndices: pocketIndices
        )
    }
}
