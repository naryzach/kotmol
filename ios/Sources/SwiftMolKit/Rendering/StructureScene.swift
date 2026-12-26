#if canImport(SceneKit)
import SceneKit

/// Puts a drawing on the screen. The eye stays where it is, and the structure is moved in front of it.
public final class StructureScene {
    private let scene = SCNScene()
    private let eye = SCNNode()
    private let structure = SCNNode()

    public init() {
        let camera = SCNCamera()
        camera.fieldOfView = CGFloat(Projection.angle)
        camera.projectionDirection = .vertical
        eye.camera = camera
        scene.rootNode.addChildNode(eye)
        scene.rootNode.addChildNode(structure)

        func light(_ type: SCNLight.LightType, _ intensity: CGFloat, _ direction: SIMD3<Float> = SIMD3(0, 0, -1)) {
            let node = SCNNode()
            let lamp = SCNLight()
            lamp.type = type
            lamp.intensity = intensity
            node.light = lamp
            node.simdOrientation = simd_quatf(from: SIMD3(0, 0, -1), to: simd_normalize(direction))
            scene.rootNode.addChildNode(node)
        }
        light(.ambient, 380)
        light(.directional, 820, SIMD3(0.45, -0.6, -1))
        light(.directional, 180, SIMD3(-0.8, 0.5, -0.4))
    }

    /// Lets a view or a renderer draw this.
    public func attach(to renderer: SCNSceneRenderer) {
        renderer.scene = scene
        renderer.pointOfView = eye
    }

    public func show(_ geometry: SCNGeometry?, on background: BackgroundTheme) {
        structure.geometry = geometry
        let hex = background.colorHex
        let color = CGColor(
            srgbRed: CGFloat(hex >> 16 & 0xFF) / 255, green: CGFloat(hex >> 8 & 0xFF) / 255, blue: CGFloat(hex & 0xFF) / 255, alpha: 1
        )
        scene.background.contents = color
        scene.fogColor = color
    }

    public func look(_ view: Projection, hasFog: Bool) {
        SCNTransaction.begin()
        SCNTransaction.disableActions = true
        structure.simdTransform = view.slantedModelView
        eye.camera?.zNear = Double(view.near)
        eye.camera?.zFar = Double(view.far)
        scene.fogStartDistance = hasFog ? CGFloat(view.fogNear) : 0
        scene.fogEndDistance = hasFog ? CGFloat(view.fogFar) : 0
        SCNTransaction.commit()
    }

    /// May be called on any thread.
    public static func geometry(of mesh: Mesh) -> SCNGeometry? {
        guard mesh.triangleCount > 0 else { return nil }
        let size = MemoryLayout<Float>.size
        let data = mesh.vertices.withUnsafeBufferPointer { Data(buffer: $0) }
        func source(_ semantic: SCNGeometrySource.Semantic, at offset: Int) -> SCNGeometrySource {
            SCNGeometrySource(
                data: data, semantic: semantic, vectorCount: mesh.vertexCount, usesFloatComponents: true, componentsPerVector: 3,
                bytesPerComponent: size, dataOffset: offset * size, dataStride: Mesh.floatsPerVertex * size
            )
        }
        let triangles = SCNGeometryElement(
            data: mesh.indices.withUnsafeBufferPointer { Data(buffer: $0) }, primitiveType: .triangles, primitiveCount: mesh.triangleCount,
            bytesPerIndex: MemoryLayout<UInt32>.size
        )
        let geometry = SCNGeometry(sources: [source(.vertex, at: 0), source(.normal, at: 3), source(.color, at: 6)], elements: [triangles])
        let material = SCNMaterial()
        material.lightingModel = .blinn
        material.diffuse.contents = CGColor(gray: 1, alpha: 1)
        material.specular.contents = CGColor(gray: 0.35, alpha: 1)
        material.shininess = 0.2 // of 128
        geometry.materials = [material]
        return geometry
    }
}
#endif
