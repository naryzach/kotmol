#if canImport(SceneKit) && os(macOS)
import SceneKit
import XCTest
@testable import SwiftMolKit

final class DepthProbe: XCTestCase {
    func testProbe() throws {
        let device = MTLCreateSystemDefaultDevice()!
        for isSwapped in [false, true] {
            // The first ball is red and in front, unless swapped: then it is drawn last.
            var mesh = Mesh()
            let shape = SphereShape.levels[2]
            let red = (SIMD3<Float>(0, 0, 4), SIMD3<Float>(1, 0, 0)), blue = (SIMD3<Float>(0, 0, -4), SIMD3<Float>(0, 0, 1))
            for ball in isSwapped ? [blue, red] : [red, blue] { mesh.sphere(ball.0, radius: 1.5, color: ball.1, shape: shape) }
            for reverse in [true, false] {
                for kind in ["own", "gl", "metal", "reversed", "negative", "pov-perspective"] {
                    let scene = SCNScene()
                    let eye = SCNNode(), node = SCNNode(geometry: StructureScene.geometry(of: mesh)), sun = SCNNode()
                    eye.camera = SCNCamera()
                    sun.light = SCNLight()
                    sun.light?.type = .ambient
                    for n in [eye, node, sun] { scene.rootNode.addChildNode(n) }
                    node.simdPosition = SIMD3(0, 0, -20)
                    let n: Float = 10, f: Float = 30
                    var m = simd_float4x4(diagonal: SIMD4(2, 2, 1, 0))
                    m.columns.2.w = -1
                    switch kind {
                    case "gl": (m.columns.2.z, m.columns.3.z) = ((f + n) / (n - f), 2 * f * n / (n - f))
                    case "metal": (m.columns.2.z, m.columns.3.z) = (f / (n - f), f * n / (n - f))
                    case "reversed": (m.columns.2.z, m.columns.3.z) = (n / (f - n), f * n / (f - n))
                    default: (m.columns.2.z, m.columns.3.z) = (-(f + n) / (n - f), -2 * f * n / (n - f))
                    }
                    eye.camera?.zNear = 10
                    eye.camera?.zFar = 30
                    if kind == "own" || kind == "pov-perspective" { eye.camera?.fieldOfView = 50 } else { eye.camera?.projectionTransform = SCNMatrix4(m) }
                    if kind == "pov-perspective" { eye.camera?.projectionTransform = eye.camera!.projectionTransform }
                    let renderer = SCNRenderer(device: device)
                    renderer.scene = scene
                    renderer.pointOfView = eye
                    renderer.usesReverseZ = reverse
                    let image = renderer.snapshot(atTime: 0, with: CGSize(width: 100, height: 100), antialiasingMode: .none)
                    let picture = image.cgImage(forProposedRect: nil, context: nil, hints: nil)!
                    var bytes = [UInt8](repeating: 0, count: 40_000)
                    bytes.withUnsafeMutableBytes {
                        CGContext(data: $0.baseAddress, width: 100, height: 100, bitsPerComponent: 8, bytesPerRow: 400, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
                            .draw(picture, in: CGRect(x: 0, y: 0, width: 100, height: 100))
                    }
                    let at = 50 * 400 + 200
                    print("PROBE front last: \(isSwapped), reverse: \(reverse), \(kind): \(bytes[at]) \(bytes[at + 1]) \(bytes[at + 2]) matrix33 \(eye.camera!.projectionTransform.m33) m43 \(eye.camera!.projectionTransform.m43)")
                }
            }
        }
    }
}
#endif
