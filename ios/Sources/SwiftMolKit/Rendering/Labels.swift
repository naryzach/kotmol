import Foundation

/// A text that is attached to a place of the structure.
public struct PlaceLabel: Equatable, Sendable {
    let place: SIMD3<Float>
    public let text: String
    public let detail: String?
    public let colorHex: Int
    public let isPin: Bool

    static let cyan = 0x22D3EE
    static let gold = 0xFDE047

    /// The pins first, then those that the mode asks for.
    static func of(_ molecule: Molecule, mode: LabelMode, pins: [CustomAnnotation]) -> [PlaceLabel] {
        let atoms = molecule.atoms
        let bridged = Set(molecule.disulfideBonds.flatMap { [$0.atom1Index, $0.atom2Index] }.compactMap { molecule.residueIndex(of: $0) })

        func label(_ index: Int) -> PlaceLabel {
            let residue = molecule.residues[index]
            let a = atoms[residue.trace ?? (residue.first + residue.last) / 2]
            return PlaceLabel(
                place: a.place, text: molecule.residueName(of: a), detail: nil,
                colorHex: bridged.contains(index) ? gold : cyan, isPin: false
            )
        }
        func traced(_ isWanted: (Atom) -> Bool) -> [PlaceLabel] {
            molecule.residues.indices.filter { molecule.residues[$0].trace.map { isWanted(atoms[$0]) } ?? false }.map(label)
        }

        var labels: [PlaceLabel] = pins.compactMap { pin in
            molecule.atom(chainId: pin.chainId, resSeq: pin.resSeq, insCode: pin.insCode).map {
                PlaceLabel(place: $0.place, text: pin.text, detail: $0.residueLabel, colorHex: pin.colorHex, isPin: true)
            }
        }
        switch mode {
        case .none: break
        case .keySites: labels += bridged.sorted().map(label)
        case .every5: labels += traced { $0.resSeq % 5 == 0 || $0.resSeq == molecule.chainRanges[$0.chainId]?.lowerBound }
        case .allResidues: labels += traced { _ in true }
        case .ligands:
            let ligands = molecule.residues.indices.filter {
                let first = atoms[molecule.residues[$0].first]
                return molecule.residues[$0].trace == nil && first.isHetero && !first.isWater
            }
            if molecule.totalResidues > 0 {
                labels += ligands.map(label)
            } else { // The atoms of a small molecule have names of their own.
                labels += ligands.flatMap { molecule.residues[$0].atoms }.map {
                    PlaceLabel(place: atoms[$0].place, text: atoms[$0].name, detail: nil, colorHex: cyan, isPin: false)
                }
            }
        }
        return labels
    }
}

/// Finds room for texts, so that none covers another one and none is cut off. What comes first has the choice.
public struct Room {
    private let area: Box
    private let most: Int
    private var taken: [Box] = []

    public init(_ area: Box, most: Int = 60) {
        self.area = area
        self.most = most
    }

    public var isFull: Bool { taken.count >= most }

    public mutating func place(x: Float, y: Float, width: Float, height: Float) -> Box? {
        let box = Box(left: x - width / 2, top: y - height / 2, right: x + width / 2, bottom: y + height / 2)
        if isFull || box.left < area.left || box.top < area.top || box.right > area.right || box.bottom > area.bottom { return nil }
        if taken.contains(where: { $0.touches(box) }) { return nil }
        taken.append(box)
        return box
    }
}

public extension Molecule {
    /// The residue of an atom, such as "CYS 3", or "CYS 3 A" when there are several chains.
    func residueName(of atom: Atom) -> String { totalChains > 1 ? "\(atom.residueLabel) \(atom.chainId)" : atom.residueLabel }
}
