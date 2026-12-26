import Foundation
import simd

/// A rectangle on the screen, in points.
public struct Box: Equatable, Sendable {
    public var left: Float
    public var top: Float
    public var right: Float
    public var bottom: Float

    public init(left: Float, top: Float, right: Float, bottom: Float) {
        self.left = left
        self.top = top
        self.right = right
        self.bottom = bottom
    }

    var width: Float { right - left }
    var height: Float { bottom - top }

    func touches(_ other: Box) -> Bool { left < other.right && other.left < right && top < other.bottom && other.top < bottom }

    func towards(_ other: Box, _ part: Float) -> Box {
        func mix(_ a: Float, _ b: Float) -> Float { abs(b - a) < 0.5 ? b : a + (b - a) * part }
        return Box(left: mix(left, other.left), top: mix(top, other.top), right: mix(right, other.right), bottom: mix(bottom, other.bottom))
    }
}

/// Where the structure is looked at from.
///
/// The structure is turned around the target. The pan is measured in Å at the distance of the target.
public struct Camera: Equatable, Sendable {
    /// In degrees.
    public var rotX: Float = 15
    public var rotY: Float = 25
    public var panX: Float = 0
    public var panY: Float = 0
    public var zoom: Float = 1
    public var target = SIMD3<Float>()

    public init() {}

    static let zooms: ClosedRange<Float> = 0.2...80

    /// How much is seen around an atom, in Å.
    private static let pocket: Float = 9

    /// Close to an atom, which then is in the middle and the point that everything turns around.
    func focused(on atom: Atom, extent: Float) -> Camera {
        var close = self
        close.panX = 0
        close.panY = 0
        close.zoom = max(zoom, (extent + 2) / Self.pocket)
        close.target = atom.place
        return close
    }

    mutating func turn(_ dx: Float, _ dy: Float) {
        rotX = min(max(rotX + dy, -89), 89)
        rotY = (rotY + dx).truncatingRemainder(dividingBy: 360)
    }

    /// The way from here to `other`, at `part` of it. It turns the shorter way round.
    func towards(_ other: Camera, _ part: Float) -> Camera {
        func mix(_ a: Float, _ b: Float) -> Float { a + (b - a) * part }
        var there = other
        there.rotX = mix(rotX, other.rotX)
        there.rotY = rotY + (other.rotY - rotY).remainder(dividingBy: 360) * part
        there.panX = mix(panX, other.panX)
        there.panY = mix(panY, other.panY)
        there.zoom = zoom * pow(other.zoom / zoom, part)
        there.target = target + (other.target - target) * part
        return there
    }

    func isClose(to other: Camera) -> Bool {
        abs(rotX - other.rotX) < 0.1 && abs((rotY - other.rotY).remainder(dividingBy: 360)) < 0.1 && abs(panX - other.panX) < 0.01 && abs(panY - other.panY) < 0.01
            && abs(zoom / other.zoom - 1) < 0.001 && simd_length(target - other.target) < 0.01
    }
}

/// A place on the screen, and how far it is from the eye.
public struct Spot: Equatable, Sendable {
    public let x: Float
    public let y: Float
    public let depth: Float
}

/// Turns places of the structure into places on the screen. The structure is shown in the middle of what the bars and panels leave
/// free, and at zoom 1 it just fits there.
public struct Projection: Sendable {
    public let camera: Camera
    public let extent: Float
    public let width: Float
    public let height: Float

    let centerX: Float
    let centerY: Float
    /// How many points an Å at the distance of 1 Å is.
    let focal: Float
    /// From the eye to the target.
    let distance: Float
    let near: Float
    let far: Float
    /// Turns the structure and moves it in front of the eye, which looks along -z.
    let modelView: simd_float4x4

    /// How high the view is, in degrees.
    static let angle: Float = 45
    private static let halfAngle: Float = tan(angle * .pi / 360)

    public init(camera: Camera, extent: Float, width: Float, height: Float, free: Box? = nil) {
        self.camera = camera
        self.extent = extent
        self.width = max(width, 1)
        self.height = max(height, 1)

        // Whatever is in the way: at least a third of the screen is for the structure.
        let left = min(max(free?.left ?? 0, 0), self.width * 2 / 3)
        let top = min(max(free?.top ?? 0, 0), self.height * 2 / 3)
        let right = min(max(free?.right ?? self.width, left + self.width / 3), self.width)
        let bottom = min(max(free?.bottom ?? self.height, top + self.height / 3), self.height)
        centerX = (left + right) / 2
        centerY = (top + bottom) / 2

        focal = self.height / 2 / Self.halfAngle
        distance = (extent + 2) * 1.03 / sin(atan(min(right - left, bottom - top) / 2 / focal))
        let reach = camera.zoom * (extent + 4 + simd_length(camera.target))
        near = max(1, distance - reach)
        far = distance + reach

        let x = camera.rotX * .pi / 180, y = camera.rotY * .pi / 180, s = camera.zoom
        var m = simd_float4x4(1)
        m.columns.0 = SIMD4(s * cos(y), s * sin(x) * sin(y), -s * cos(x) * sin(y), 0)
        m.columns.1 = SIMD4(0, s * cos(x), s * sin(x), 0)
        m.columns.2 = SIMD4(s * sin(y), -s * sin(x) * cos(y), s * cos(x) * cos(y), 0)
        let turned = m * SIMD4(camera.target, 0)
        m.columns.3 = SIMD4(camera.panX - turned.x, camera.panY - turned.y, -distance - turned.z, 1)
        modelView = m
    }

    /// How large a point is at the distance of the target, in Å.
    var unitsPerPoint: Float { distance / focal }

    var fogNear: Float { max(1, distance - extent * camera.zoom * 0.7) }
    var fogFar: Float { max(fogNear + 5, distance + extent * camera.zoom * 1.6) }

    /// Like `modelView`, for a camera that always has the target in the middle of the screen. The structure is slanted a little instead,
    /// so that the picture is the same. SceneKit takes what is behind for what is in front when it is given a projection matrix.
    var slantedModelView: simd_float4x4 {
        var slant = simd_float4x4(1)
        slant.columns.2.x = (width / 2 - centerX) / focal
        slant.columns.2.y = (centerY - height / 2) / focal
        return slant * modelView
    }

    /// Nil when the place is behind the eye.
    func project(_ place: SIMD3<Float>) -> Spot? {
        let seen = modelView * SIMD4(place, 1)
        let depth = -seen.z
        guard depth >= near else { return nil }
        return Spot(x: centerX + focal * seen.x / depth, y: centerY - focal * seen.y / depth, depth: depth)
    }

    /// The camera after the fingers moved by (`dx`, `dy`) and spread by `spread` around the place (`x`, `y`), which stays under them.
    func moved(_ dx: Float, _ dy: Float, spread: Float = 1, x: Float? = nil, y: Float? = nil) -> Camera {
        var moved = camera
        moved.zoom = min(max(camera.zoom * spread, Camera.zooms.lowerBound), Camera.zooms.upperBound)
        let factor = moved.zoom / camera.zoom
        let atX = ((x ?? centerX) - centerX) * unitsPerPoint
        let atY = -((y ?? centerY) - centerY) * unitsPerPoint
        moved.panX = atX + (camera.panX - atX) * factor + dx * unitsPerPoint
        moved.panY = atY + (camera.panY - atY) * factor - dy * unitsPerPoint
        return moved
    }
}

/// How the view moves: by fingers, by itself, and smoothly from one place to the next.
public struct CameraMotion: Sendable {
    public private(set) var camera = Camera()
    /// What the bars and panels leave free. Nil until it is known.
    public private(set) var free: Box?
    private var goal: Camera?
    private var freeGoal: Box?
    /// What to go back to when the closer look at an atom ends.
    private var overview: Camera?

    public init() {}

    public var isMoving: Bool { goal != nil || free != freeGoal }

    /// For another structure.
    public mutating func start() {
        camera = Camera()
        goal = nil
        overview = nil
        free = freeGoal
    }

    /// The first time at once, then smoothly.
    public mutating func setFree(_ box: Box, smoothly: Bool = true) {
        freeGoal = box
        if free == nil || !smoothly { free = box }
    }

    /// For a screen that was turned: everything is somewhere else now, so nothing has to move there.
    public mutating func skipToFree() { free = freeGoal }

    public mutating func focus(on atom: Atom, extent: Float) {
        if overview == nil { overview = goal ?? camera }
        goal = camera.focused(on: atom, extent: extent)
    }

    public mutating func leaveFocus() {
        guard var back = overview else { return }
        back.rotX = camera.rotX
        back.rotY = camera.rotY
        goal = back
        overview = nil
    }

    public mutating func reset() {
        goal = Camera()
        overview = nil
    }

    public mutating func turn(_ dx: Float, _ dy: Float) {
        camera.turn(dx, dy)
        goal?.rotX = camera.rotX
        goal?.rotY = camera.rotY
    }

    public mutating func move(_ projection: Projection, _ dx: Float, _ dy: Float, spread: Float = 1, x: Float? = nil, y: Float? = nil) {
        goal = nil
        camera = projection.moved(dx, dy, spread: spread, x: x, y: y)
    }

    /// Goes on by `time` seconds.
    public mutating func step(_ time: Float, isSpinning: Bool = false) {
        if isSpinning { turn(24 * time, 0) }
        let part = 1 - exp(-9.5 * time)
        if let goal {
            camera = camera.towards(goal, part)
            if camera.isClose(to: goal) {
                camera = goal
                self.goal = nil
            }
        }
        if let from = free, let to = freeGoal, from != to { free = from.towards(to, part) }
    }
}
