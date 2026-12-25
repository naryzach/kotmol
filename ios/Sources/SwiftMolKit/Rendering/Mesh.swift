import Foundation
import simd

/// Triangles for the graphics chip. All of a structure is one mesh: thousands of single spheres would be far too slow.
public struct Mesh: Sendable {
    /// Every vertex has a place, a normal and a color.
    static let floatsPerVertex = 9

    private(set) var vertices: [Float] = []
    private(set) var indices: [UInt32] = []

    public var vertexCount: Int { vertices.count / Self.floatsPerVertex }
    public var triangleCount: Int { indices.count / 3 }

    mutating func reserve(vertices count: Int, triangles: Int) {
        vertices.reserveCapacity(vertices.count + count * Self.floatsPerVertex)
        indices.reserveCapacity(indices.count + triangles * 3)
    }

    mutating func vertex(_ place: SIMD3<Float>, _ normal: SIMD3<Float>, _ color: SIMD3<Float>) {
        vertices.append(place.x)
        vertices.append(place.y)
        vertices.append(place.z)
        vertices.append(normal.x)
        vertices.append(normal.y)
        vertices.append(normal.z)
        vertices.append(color.x)
        vertices.append(color.y)
        vertices.append(color.z)
    }

    private mutating func triangle(_ a: Int, _ b: Int, _ c: Int) {
        indices.append(UInt32(a))
        indices.append(UInt32(b))
        indices.append(UInt32(c))
    }

    mutating func sphere(_ center: SIMD3<Float>, radius: Float, color: SIMD3<Float>, shape: SphereShape) {
        let start = UInt32(vertexCount)
        for point in shape.points { vertex(center + point * radius, point, color) }
        for index in shape.triangles { indices.append(start + index) }
    }

    /// A round stick. Its ends are open unless they are `closed`: mostly there is a sphere around them.
    mutating func stick(_ a: SIMD3<Float>, _ b: SIMD3<Float>, radius: Float, color: SIMD3<Float>, sides: Int, closed: Bool = false) {
        let length = simd_distance(a, b)
        guard length > 1e-4 else { return }
        let axis = (b - a) / length
        let side = simd_normalize(simd_cross(axis, abs(axis.x) < 0.9 ? SIMD3(1, 0, 0) : SIMD3(0, 1, 0)))
        let up = simd_cross(axis, side)
        let start = vertexCount
        for end in [a, b] {
            for i in 0..<sides {
                let angle = 2 * Float.pi * Float(i) / Float(sides)
                let normal = side * cos(angle) + up * sin(angle)
                vertex(end + normal * radius, normal, color)
            }
        }
        join(rings: 2, corners: sides, from: start)
        guard closed else { return }
        for (end, normal) in [(a, -axis), (b, axis)] {
            let middle = vertexCount
            vertex(end, normal, color)
            for i in 0..<sides {
                let angle = 2 * Float.pi * Float(i) / Float(sides)
                vertex(end + (side * cos(angle) + up * sin(angle)) * radius, normal, color)
            }
            for i in 0..<sides {
                let here = middle + 1 + i, next = middle + 1 + (i + 1) % sides
                if normal == axis { triangle(middle, here, next) } else { triangle(middle, next, here) }
            }
        }
    }

    /// Connects rings of corners that were added one after the other.
    mutating func join(rings: Int, corners: Int, from start: Int) {
        guard rings > 1 else { return }
        for ring in 0..<rings - 1 {
            for corner in 0..<corners {
                let a = start + ring * corners + corner, b = start + ring * corners + (corner + 1) % corners
                triangle(a, b, a + corners)
                triangle(b, b + corners, a + corners)
            }
        }
    }

    /// Colors are given as they look on the screen. The graphics chip counts light, which is not the same.
    static func light(_ rgb: Int) -> SIMD3<Float> {
        func part(_ shift: Int) -> Float {
            let value = Float(rgb >> shift & 0xFF) / 255
            return value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4)
        }
        return SIMD3(part(16), part(8), part(0))
    }
}

/// A ball of radius 1 made of triangles.
struct SphereShape: Sendable {
    private(set) var points: [SIMD3<Float>]
    private(set) var triangles: [UInt32]

    /// From 12 to 642 points.
    static let levels: [SphereShape] = {
        var all = [icosahedron]
        for _ in 1...3 { all.append(all[all.count - 1].finer()) }
        return all
    }()

    /// Large structures are drawn small, so their atoms need fewer corners.
    static func forAtoms(_ count: Int) -> SphereShape {
        levels[count <= 700 ? 3 : count <= 8_000 ? 2 : count <= 40_000 ? 1 : 0]
    }

    private static let icosahedron: SphereShape = {
        let t = (1 + Float(5).squareRoot()) / 2
        let corners: [SIMD3<Float>] = [
            SIMD3(-1, t, 0), SIMD3(1, t, 0), SIMD3(-1, -t, 0), SIMD3(1, -t, 0), SIMD3(0, -1, t), SIMD3(0, 1, t),
            SIMD3(0, -1, -t), SIMD3(0, 1, -t), SIMD3(t, 0, -1), SIMD3(t, 0, 1), SIMD3(-t, 0, -1), SIMD3(-t, 0, 1)
        ]
        let faces: [UInt32] = [
            0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8,
            3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1
        ]
        return SphereShape(points: corners.map { simd_normalize($0) }, triangles: faces)
    }()

    /// Every triangle becomes four.
    private func finer() -> SphereShape {
        var points = self.points
        var triangles: [UInt32] = []
        var middles: [UInt64: UInt32] = [:]
        func middle(_ a: UInt32, _ b: UInt32) -> UInt32 {
            let key = UInt64(min(a, b)) << 32 | UInt64(max(a, b))
            if let known = middles[key] { return known }
            points.append(simd_normalize(points[Int(a)] + points[Int(b)]))
            middles[key] = UInt32(points.count - 1)
            return UInt32(points.count - 1)
        }
        for i in stride(from: 0, to: self.triangles.count, by: 3) {
            let a = self.triangles[i], b = self.triangles[i + 1], c = self.triangles[i + 2]
            let ab = middle(a, b), bc = middle(b, c), ca = middle(c, a)
            triangles += [a, ab, ca, b, bc, ab, c, ca, bc, ab, bc, ca]
        }
        return SphereShape(points: points, triangles: triangles)
    }
}
