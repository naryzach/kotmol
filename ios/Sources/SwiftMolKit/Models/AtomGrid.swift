import Foundation

/// Finds the atoms near another one without looking at all of them.
struct AtomGrid {
    private let atoms: [Atom]
    private let reach: Float
    private var last: [Int64: Int32] = [:]
    private var previous: [Int32]

    init(_ atoms: [Atom], reach: Float, include: (Atom) -> Bool = { _ in true }) {
        self.atoms = atoms
        self.reach = reach
        previous = [Int32](repeating: -1, count: atoms.count)
        for i in atoms.indices where include(atoms[i]) {
            let a = atoms[i]
            let key = Self.key(cell(a.x), cell(a.y), cell(a.z))
            previous[i] = last[key] ?? -1
            last[key] = Int32(i)
        }
    }

    private func cell(_ value: Float) -> Int64 { Int64((value / reach).rounded(.down)) }

    private static func key(_ x: Int64, _ y: Int64, _ z: Int64) -> Int64 {
        ((x & 0x1FFFFF) << 42) | ((y & 0x1FFFFF) << 21) | (z & 0x1FFFFF)
    }

    /// Calls `found` with every other atom that is at most `reach` away, and how far.
    func near(_ index: Int, found: (_ other: Int, _ distance: Float) -> Void) {
        let a = atoms[index]
        let x = cell(a.x), y = cell(a.y), z = cell(a.z)
        for dx in Int64(-1)...1 {
            for dy in Int64(-1)...1 {
                for dz in Int64(-1)...1 {
                    var other = Int(last[Self.key(x + dx, y + dy, z + dz)] ?? -1)
                    while other >= 0 {
                        if other != index {
                            let distance = a.distance(to: atoms[other])
                            if distance <= reach { found(other, distance) }
                        }
                        other = Int(previous[other])
                    }
                }
            }
        }
    }
}
