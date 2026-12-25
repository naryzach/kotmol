import Foundation
import simd

/// The course of the chains: a flat band for helices, an arrow for strands, and a thin tube for the rest. The band lies the way the
/// backbone does: its broad side follows the oxygen atoms, which point along the axis of a helix and across to the next strand.
enum Ribbon {
    private static let tube: Float = 0.25

    /// One outline of the band.
    private struct Ring {
        var center: SIMD3<Float>
        var side: SIMD3<Float>
        var up: SIMD3<Float>
        var width: Float
        var height: Float
        var color: SIMD3<Float>
        /// Where the closed end looks to.
        var end: SIMD3<Float>?
    }

    static func add(_ molecule: Molecule, _ colors: [SIMD3<Float>], to mesh: inout Mesh) {
        let count = molecule.segments.reduce(0) { $0 + $1.count }
        // Large structures are drawn small, so they need fewer corners.
        let steps = count <= 1500 ? 6 : count <= 5000 ? 4 : 3
        let corners = count <= 1500 ? 10 : count <= 5000 ? 6 : 4
        mesh.reserve(vertices: count * steps * corners, triangles: count * steps * corners * 2)
        for segment in molecule.segments {
            let outlines = rings(molecule, colors, segment, steps)
            let start = mesh.vertexCount
            for ring in outlines {
                for corner in 0..<corners {
                    let angle = 2 * Float.pi * Float(corner) / Float(corners)
                    let x = cos(angle), y = sin(angle)
                    let place = ring.center + ring.side * (x * ring.width) + ring.up * (y * ring.height)
                    let normal = ring.end ?? unit(ring.side * (x * ring.height) + ring.up * (y * ring.width)) ?? ring.up
                    mesh.vertex(place, normal, ring.color)
                }
            }
            mesh.join(rings: outlines.count, corners: corners, from: start)
        }
    }

    private static func unit(_ v: SIMD3<Float>) -> SIMD3<Float>? {
        let length = simd_length(v)
        return length < 1e-3 ? nil : v / length
    }

    /// The part of a vector that is at a right angle to an axis.
    private static func across(_ v: SIMD3<Float>, _ axis: SIMD3<Float>) -> SIMD3<Float>? { unit(v - axis * simd_dot(v, axis)) }

    private static func rings(_ molecule: Molecule, _ colors: [SIMD3<Float>], _ segment: [Int], _ steps: Int) -> [Ring] {
        let atoms = molecule.atoms
        let residues = segment.map { molecule.residues[$0] }
        let traceIndices = residues.map { $0.trace ?? $0.first }
        let traces = traceIndices.map { atoms[$0] }
        let points = traces.map(\.place)
        let n = points.count
        let axes = (0..<n).map { unit(points[min($0 + 1, n - 1)] - points[max($0 - 1, 0)]) ?? SIMD3<Float>(0, 0, 1) }

        var sides: [SIMD3<Float>] = []
        for i in 0..<n {
            var side: SIMD3<Float>?
            if traces[i].isAlphaCarbon, let oxygen = residues[i].atoms.first(where: { atoms[$0].name == "O" }) {
                side = across(atoms[oxygen].place - points[i], axes[i])
            }
            if side == nil && n >= 3 {
                let k = min(max(i, 1), n - 2)
                side = across(simd_cross(points[k] - points[k - 1], points[k + 1] - points[k]), axes[i])
            }
            if side == nil, let last = sides.last { side = across(last, axes[i]) }
            let found = side ?? across(SIMD3(0, 1, 0), axes[i]) ?? across(SIMD3(1, 0, 0), axes[i]) ?? SIMD3(1, 0, 0)
            // Oxygen atoms of a strand point to one side and the other. The band must not turn over each time.
            if let last = sides.last, simd_dot(last, found) < 0 { sides.append(-found) } else { sides.append(found) }
        }

        func isTip(_ i: Int) -> Bool { traces[i].isSheet && (i == n - 1 || !traces[i + 1].isSheet) && i > 0 && traces[i - 1].isSheet }
        func width(_ i: Int) -> Float {
            if traces[i].isHelix { return 1.2 }
            if traces[i].isSheet && !isTip(i) { return 1.1 }
            return traces[i].isAlphaCarbon ? tube : 0.6
        }
        func height(_ i: Int) -> Float { traces[i].isHelix || (traces[i].isSheet && !isTip(i)) ? 0.18 : tube }

        var rings: [Ring] = []
        rings.reserveCapacity(n * steps + 4)
        func ring(_ i: Int, _ t: Float, _ width: Float) {
            let j = min(i + 1, n - 1)
            let p0 = points[max(i - 1, 0)], p1 = points[i], p2 = points[j], p3 = points[min(i + 2, n - 1)]
            // A curve through all points (Catmull-Rom).
            let square: SIMD3<Float> = p0 * 2 - p1 * 5 + p2 * 4 - p3
            let cube: SIMD3<Float> = p1 * 3 - p0 - p2 * 3 + p3
            let start: SIMD3<Float> = p2 - p0
            var center: SIMD3<Float> = p1 * 2 + start * t
            center += square * (t * t)
            center += cube * (t * t * t)
            center *= 0.5
            var direction: SIMD3<Float> = start + square * (2 * t)
            direction += cube * (3 * t * t)
            let axis = unit(direction) ?? axes[i]
            let side = across(sides[i] * (1 - t) + sides[j] * t, axis) ?? rings.last?.side ?? sides[i]
            rings.append(Ring(
                center: center, side: side, up: simd_cross(axis, side), width: width, height: height(i) + (height(j) - height(i)) * t,
                color: colors[traceIndices[t < 0.5 ? i : j]]
            ))
        }
        for i in 0..<n - 1 {
            let isArrow = isTip(i + 1)
            if isArrow { ring(i, 0, width(i)) }
            for s in 0..<steps {
                let t = Float(s) / Float(steps)
                ring(i, t, isArrow ? 1.9 + (tube - 1.9) * t : width(i) + (width(i + 1) - width(i)) * (t * t * (3 - 2 * t)))
            }
        }
        ring(n - 1, 0, width(n - 1))

        func closed(_ ring: Ring, _ end: SIMD3<Float>) -> Ring {
            var point = ring
            point.width = 0
            point.height = 0
            point.end = end
            return point
        }
        return [closed(rings[0], -axes[0])] + rings + [closed(rings[rings.count - 1], axes[n - 1])]
    }
}
