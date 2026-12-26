import XCTest
#if canImport(SceneKit)
import SceneKit
#endif
@testable import SwiftMolKit

final class SceneTests: XCTestCase {
    private let crambin = Pdb.crambin

    private func view(_ camera: Camera = Camera(), _ m: Molecule? = nil, width: Float = 393, height: Float = 852, free: Box? = nil) -> Projection {
        Projection(camera: camera, extent: (m ?? crambin).maxExtent, width: width, height: height, free: free)
    }

    private func camera(_ change: (inout Camera) -> Void) -> Camera {
        var camera = Camera()
        change(&camera)
        return camera
    }

    private func settings(_ representation: Representation = .ballAndStick, _ change: (inout RenderSettings) -> Void = { _ in }) -> RenderSettings {
        var settings = RenderSettings()
        settings.representation = representation
        change(&settings)
        return settings
    }

    func testEverythingFitsIntoTheFreePartOfTheScreen() {
        let screens: [(Float, Float, Box?)] = [
            (393, 852, nil), (393, 852, Box(left: 0, top: 110, right: 393, bottom: 560)), (852, 393, Box(left: 380, top: 0, right: 800, bottom: 393)), (300, 300, nil)
        ]
        for (width, height, free) in screens {
            for turn in stride(from: Float(0), to: 350, by: 35) {
                for m in [crambin, Pdb.caffeine, Pdb.water] {
                    let view = view(camera { $0.rotX = turn * 0.7; $0.rotY = turn }, m, width: width, height: height, free: free)
                    let box = free ?? Box(left: 0, top: 0, right: width, bottom: height)
                    for a in m.atoms {
                        guard let spot = view.project(a.place) else { return XCTFail("An atom is behind the eye") }
                        XCTAssertTrue(spot.x >= box.left && spot.x <= box.right && spot.y >= box.top && spot.y <= box.bottom, "\(m.id): \(spot) in \(box)")
                    }
                }
            }
        }
    }

    func testATappedAtomMovesToTheMiddleAndStaysThere() {
        for a in crambin.atoms where a.name == "CB" {
            var motion = CameraMotion()
            motion.focus(on: a, extent: crambin.maxExtent)
            motion.turn(50, -30)
            for _ in 0..<600 where motion.isMoving { motion.step(1 / 60) }
            XCTAssertFalse(motion.isMoving)
            for _ in 0..<2 {
                let spot = view(motion.camera).project(a.place)!
                XCTAssertEqual(spot.x, 196.5, accuracy: 0.1)
                XCTAssertEqual(spot.y, 426, accuracy: 0.1)
                motion.turn(77, 20)
            }
            XCTAssertGreaterThan(motion.camera.zoom, 1)
        }
    }

    func testTheOverviewComesBackAndTheTurnStays() {
        var motion = CameraMotion()
        motion.move(view(), 30, 0, spread: 1.4)
        let before = motion.camera
        func settle() { for _ in 0..<600 where motion.isMoving { motion.step(1 / 60) } }
        motion.focus(on: crambin.atoms[10], extent: crambin.maxExtent)
        settle()
        motion.focus(on: crambin.atoms[200], extent: crambin.maxExtent)
        motion.step(0.1)
        motion.turn(40, 0)
        motion.leaveFocus()
        settle()
        XCTAssertEqual(motion.camera.zoom, before.zoom, accuracy: 0.001)
        XCTAssertEqual(motion.camera.panX, before.panX, accuracy: 0.001)
        XCTAssertEqual(motion.camera.target, before.target)
        XCTAssertEqual(motion.camera.rotY, before.rotY + 40, accuracy: 0.001)
        motion.reset()
        settle()
        XCTAssertEqual(motion.camera, Camera())
    }

    func testTheStructureMovesToWhereThePanelsLeaveItRoom() {
        let first = Box(left: 0, top: 50, right: 390, bottom: 500), second = Box(left: 330, top: 0, right: 780, bottom: 390)
        var motion = CameraMotion()
        XCTAssertNil(motion.free)
        motion.setFree(first)
        XCTAssertEqual(motion.free, first)
        motion.setFree(second)
        XCTAssertEqual(motion.free, first)
        XCTAssertTrue(motion.isMoving)
        motion.step(0.05)
        XCTAssertGreaterThan(motion.free!.left, 0)
        motion.skipToFree()
        XCTAssertEqual(motion.free, second)
        XCTAssertFalse(motion.isMoving)
        motion.setFree(first)
        for _ in 0..<600 where motion.isMoving { motion.step(1 / 60) }
        XCTAssertEqual(motion.free, first)
    }

    func testTheWayBackIsTheShortOne() {
        let there = camera { $0.rotY = 350 }.towards(camera { $0.rotY = 10 }, 0.5)
        XCTAssertEqual(there.rotY, 360, accuracy: 0.01)
        XCTAssertTrue(camera { $0.rotY = 385 }.isClose(to: Camera()))
    }

    func testFingersKeepWhatIsUnderThem() {
        let view = view(camera { $0.zoom = 1.3; $0.panX = 2 })
        let before = view.project(.zero)!
        let spread = self.view(view.moved(0, 0, spread: 1.5, x: 250, y: 300)).project(.zero)!
        XCTAssertEqual((before.x - 250) * 1.5, spread.x - 250, accuracy: 0.1)
        XCTAssertEqual((before.y - 300) * 1.5, spread.y - 300, accuracy: 0.1)
        let moved = self.view(view.moved(30, -40)).project(.zero)!
        XCTAssertEqual(moved.x, before.x + 30, accuracy: 0.1)
        XCTAssertEqual(moved.y, before.y - 40, accuracy: 0.1)
        XCTAssertEqual(view.moved(0, 0, spread: 1000).zoom, Camera.zooms.upperBound)
        XCTAssertEqual(view.moved(0, 0, spread: 0.0001).zoom, Camera.zooms.lowerBound)
    }

    func testTrianglesLookOutwards() throws {
        for m in [crambin, try PdbParser.parse(Pdb.protein(2, perChain: 2)), try PdbParser.parse(Pdb.protein(1700))] {
            for representation in Representation.allCases {
                let mesh = Drawing(m, settings(representation) { $0.showPolarContacts = m === self.crambin }).mesh
                XCTAssertTrue(mesh.vertices.allSatisfy(\.isFinite))
                XCTAssertLessThan(Int(mesh.indices.max()!), mesh.vertexCount)
                func vector(_ index: UInt32, _ offset: Int) -> SIMD3<Float> {
                    let at = Int(index) * Mesh.floatsPerVertex + offset
                    return SIMD3(mesh.vertices[at], mesh.vertices[at + 1], mesh.vertices[at + 2])
                }
                var wrong = 0, checked = 0
                for t in stride(from: 0, to: mesh.indices.count, by: 3 * max(1, mesh.triangleCount / 40_000)) {
                    let corners = mesh.indices[t..<t + 3]
                    let places = corners.map { vector($0, 0) }, normals = corners.map { vector($0, 3) }
                    for n in normals { XCTAssertEqual(simd_length(n), 1, accuracy: 0.01) }
                    let flat = simd_cross(places[1] - places[0], places[2] - places[0])
                    if simd_length(flat) < 1e-4 { continue }
                    checked += 1
                    if simd_dot(simd_normalize(flat), normals[0] + normals[1] + normals[2]) < -0.05 { wrong += 1 }
                }
                XCTAssertGreaterThan(checked, 0)
                XCTAssertLessThanOrEqual(wrong, checked / 200, "\(m.id) as \(representation)")
            }
        }
    }

    func testTheRibbonGoesPastEveryResidue() {
        let mesh = Drawing(crambin, settings(.ribbon) { $0.filterSideChains = true; $0.filterWaters = true; $0.filterLigands = true }).mesh
        for residue in crambin.residues {
            guard let trace = residue.trace else { continue }
            let a = crambin.atoms[trace].place
            XCTAssertTrue((0..<mesh.vertexCount).contains { i in
                let at = i * Mesh.floatsPerVertex
                return simd_distance(a, SIMD3(mesh.vertices[at], mesh.vertices[at + 1], mesh.vertices[at + 2])) < 1.5
            })
        }
    }

    func testTapsOnlyFindWhatCanBeSeen() {
        let backbone = Drawing(crambin, settings(.backbone) { $0.filterWaters = true; $0.filterLigands = true })
        let all = Drawing(crambin, settings(.spacefill))
        let view = view()
        let front = crambin.atoms.indices.max { view.project(crambin.atoms[$0].place)!.depth > view.project(crambin.atoms[$1].place)!.depth }!
        let spot = view.project(crambin.atoms[front].place)!
        XCTAssertEqual(all.pick(view, x: spot.x, y: spot.y, reach: 30), front)
        XCTAssertNil(all.pick(view, x: 3, y: 3, reach: 30))
        for x in stride(from: Float(20), to: 380, by: 15) {
            for y in stride(from: Float(250), to: 600, by: 15) {
                if let hit = backbone.pick(view, x: x, y: y, reach: 30) { XCTAssertEqual(crambin.atoms[hit].name, "CA") }
            }
        }
    }

    func testFiltersLeaveOutWhatTheyNameButNotWhatIsLookedAt() {
        func shown(_ settings: RenderSettings) -> [Atom] {
            let drawing = Drawing(crambin, settings)
            return crambin.atoms.indices.filter(drawing.isShown).map { crambin.atoms[$0] }
        }
        XCTAssertFalse(shown(settings { $0.filterWaters = true }).contains(where: \.isWater))
        let withoutLigands = shown(settings { $0.filterLigands = true })
        XCTAssertTrue(withoutLigands.contains(where: \.isWater))
        XCTAssertFalse(withoutLigands.contains { $0.resName == "ZN" })
        XCTAssertFalse(shown(settings { $0.filterSideChains = true }).contains(where: \.isSideChain))
        XCTAssertTrue(shown(settings(.ribbon)).contains { $0.resName == "ZN" })
        let zinc = crambin.atoms.firstIndex { $0.resName == "ZN" }
        XCTAssertTrue(shown(settings(.ribbon) { $0.filterLigands = true; $0.focusedIndex = zinc }).contains { $0.resName == "ZN" })

        let tyrosine = crambin.atoms.firstIndex { $0.name == "OH" }!
        let pairs = crambin.focusedHBondPairs(for: crambin.atoms[tyrosine])
        XCTAssertFalse(pairs.isEmpty)
        let pocket = Drawing(crambin, settings(.ribbon) { $0.filterSideChains = true; $0.focusedIndex = tyrosine })
        for pair in pairs { XCTAssertTrue(pocket.isShown(pair.indexA) && pocket.isShown(pair.indexB)) }
    }

    func testChainsAndBackgroundsHaveColorsThatCanBeToldApart() throws {
        let many = try PdbParser.parse(Pdb.protein(24, perChain: 2))
        let byChain = AtomColors(many, scheme: .chain, background: .darkSlate)
        XCTAssertEqual(Set(many.atoms.indices.map(byChain.of)).count, 12)
        // What is not part of a chain keeps the colors of its elements.
        for scheme in [ColorScheme.rainbow, .secondaryStructure, .hydrophobicity, .residue] {
            let colors = AtomColors(Pdb.caffeine, scheme: scheme, background: .darkSlate)
            XCTAssertEqual(Set(Pdb.caffeine.atoms.indices.map(colors.of)).count, 4, scheme.displayName)
        }
        let carbon = crambin.atoms.firstIndex { $0.name == "CA" }!
        XCTAssertNotEqual(AtomColors(crambin, scheme: .cpk, background: .darkSlate).of(carbon), AtomColors(crambin, scheme: .cpk, background: .publicationLight).of(carbon))
    }

    func testNothingToShowIsNoProblem() {
        let drawing = Drawing(.empty, RenderSettings())
        XCTAssertEqual(drawing.mesh.triangleCount, 0)
        XCTAssertNil(drawing.pick(view(), x: 5, y: 5, reach: 50))
        XCTAssertNotNil(Projection(camera: Camera(), extent: 10, width: 0, height: 0).project(.zero))
    }

    func testLargeStructuresAreOneSmallMesh() throws {
        let mol = try PdbParser.parse(Pdb.protein(3200))
        XCTAssertEqual(mol.totalAtoms, 25_600)
        for representation in Representation.allCases {
            let start = Date()
            let mesh = Drawing(mol, settings(representation)).mesh
            print("\(representation.displayName): \(mesh.vertexCount) vertices, \(mesh.triangleCount) triangles, \(Date().timeIntervalSince(start)) s")
            XCTAssertLessThan(mesh.triangleCount, 4_000_000)
        }
    }

    // MARK: - Labels

    func testPinsAndLabelsStayWithTheirChain() throws {
        let mol = try Pdb.parse(
            Pdb.atom(1, "CA", "SER", 1, 0, 0, 0, "C"), Pdb.atom(2, "CA", "GLY", 5, 20, 0, 0, "C"),
            Pdb.atom(3, "CA", "LYS", 1, 40, 0, 0, "C", chain: "B"), Pdb.atom(4, "CA", "ASP", 5, 60, 0, 0, "C", chain: "B")
        )
        let pins = ["B", "C"].map { CustomAnnotation(chainId: $0, resSeq: 1, text: "Active site") }
        let labels = PlaceLabel.of(mol, mode: .none, pins: pins)
        XCTAssertEqual(labels.map(\.detail), ["LYS 1"])
        XCTAssertEqual(labels[0].place, mol.atoms[2].place)
        XCTAssertEqual(PlaceLabel.of(mol, mode: .every5, pins: []).map(\.text), ["SER 1 A", "GLY 5 A", "LYS 1 B", "ASP 5 B"])
    }

    func testLabelsOfTheSamples() {
        func labels(_ mode: LabelMode) -> [String] { PlaceLabel.of(crambin, mode: mode, pins: []).map(\.text) }
        XCTAssertEqual(labels(.keySites), ["CYS 3", "CYS 4", "CYS 16", "CYS 26", "CYS 32", "CYS 40"])
        XCTAssertEqual(labels(.allResidues).count, 46)
        XCTAssertEqual(labels(.ligands), ["ZN 201"])
        XCTAssertEqual(PlaceLabel.of(Pdb.caffeine, mode: .ligands, pins: []).first?.text, "N1")
    }

    func testTextsDoNotCoverEachOther() {
        var room = Room(Box(left: 0, top: 0, right: 100, bottom: 100), most: 3)
        XCTAssertNotNil(room.place(x: 50, y: 50, width: 20, height: 10))
        XCTAssertNil(room.place(x: 55, y: 55, width: 20, height: 10))
        XCTAssertNil(room.place(x: 5, y: 50, width: 20, height: 10), "It would be cut off")
        XCTAssertNotNil(room.place(x: 50, y: 61, width: 20, height: 10))
        XCTAssertNotNil(room.place(x: 50, y: 80, width: 20, height: 10))
        XCTAssertTrue(room.isFull)
        XCTAssertNil(room.place(x: 20, y: 20, width: 5, height: 5))
    }

    // MARK: - What the graphics chip makes of it

    #if canImport(SceneKit) && os(macOS)
    /// Draws a picture. Every pixel is a list of red, green and blue.
    private func picture(_ drawing: Drawing, _ view: Projection, _ background: BackgroundTheme = .deepBlack, hasFog: Bool = false) throws -> (Int, Int) -> [Int] {
        guard let device = MTLCreateSystemDefaultDevice() else { throw XCTSkip("There is no graphics chip") }
        let scene = StructureScene()
        scene.show(StructureScene.geometry(of: drawing.mesh), on: background)
        scene.look(view, hasFog: hasFog)
        let renderer = SCNRenderer(device: device)
        scene.attach(to: renderer)
        let size = CGSize(width: CGFloat(view.width), height: CGFloat(view.height))
        let image = renderer.snapshot(atTime: 0, with: size, antialiasingMode: .none)
        let picture = try XCTUnwrap(image.cgImage(forProposedRect: nil, context: nil, hints: nil))
        let width = Int(size.width), height = Int(size.height)
        var bytes = [UInt8](repeating: 0, count: width * height * 4)
        let space = try XCTUnwrap(CGColorSpace(name: CGColorSpace.sRGB))
        bytes.withUnsafeMutableBytes {
            CGContext(
                data: $0.baseAddress, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4, space: space,
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            )?.draw(picture, in: CGRect(x: 0, y: 0, width: width, height: height))
        }
        let pixels = bytes
        return { x, y in (0..<3).map { Int(pixels[(y * width + x) * 4 + $0]) } }
    }

    func testTheGraphicsChipDrawsAtomsWhereTheLabelsAre() throws {
        let free = Box(left: 60, top: 40, right: 400, bottom: 300)
        let view = view(camera { $0.rotX = 33; $0.rotY = -70; $0.zoom = 1.7; $0.panX = 2; $0.target = SIMD3(1, 2, -4) }, width: 400, height: 500, free: free)
        for index in [5, 60, 150, 250, 320] {
            let alone = try Pdb.parse(Pdb.atom(1, "O", "HOH", 1, 0, 0, 0, "O", isHetero: true))
            // One red ball at the place of the atom
            var atom = alone.atoms[0]
            let place = crambin.atoms[index].place
            (atom.x, atom.y, atom.z) = (place.x, place.y, place.z)
            let mol = Molecule(id: "", title: "", atoms: [atom], bonds: [], chains: alone.chains, center: [0, 0, 0], maxExtent: 5, formula: "", molecularWeight: 0)
            let drawing = Drawing(mol, settings(.spacefill))
            let pixel = try picture(drawing, view)
            let red = (0..<500).flatMap { y in (0..<400).map { ($0, y) } }.filter { pixel($0.0, $0.1)[0] > 60 }
            let spot = try XCTUnwrap(view.project(place))
            XCTAssertGreaterThan(red.count, 30)
            guard !red.isEmpty else { continue }
            XCTAssertEqual(Float(red.map(\.0).reduce(0, +)) / Float(red.count) + 0.5, spot.x, accuracy: 1.5)
            XCTAssertEqual(Float(red.map(\.1).reduce(0, +)) / Float(red.count) + 0.5, spot.y, accuracy: 1.5)
            let radius = (Float(red.count) / .pi).squareRoot()
            XCTAssertEqual(radius, 1.52 * view.camera.zoom * view.focal / spot.depth, accuracy: 1)
        }
    }

    func testWhatIsInFrontCoversWhatIsBehind() throws {
        // Oxygen (red) in front of nitrogen (blue), then the other way round
        for (first, second, wanted) in [("O", "N", 0), ("N", "O", 2)] {
            let mol = try Pdb.parse(Pdb.atom(1, first, "LIG", 1, 0, 0, 4, first, isHetero: true), Pdb.atom(2, second, "LIG", 2, 0, 0, -4, second, isHetero: true))
            let front = camera { $0.rotX = 0; $0.rotY = 0 }
            let pixel = try picture(Drawing(mol, settings(.spacefill)), view(front, mol, width: 200, height: 200))(100, 100)
            XCTAssertEqual(pixel.firstIndex(of: pixel.max()!), wanted, "\(pixel)")
            let light = try picture(Drawing(mol, settings(.spacefill)), view(front, mol, width: 200, height: 200), .publicationLight)
            XCTAssertEqual(light(2, 2)[0], 0xF6, accuracy: 3)
            XCTAssertEqual(light(2, 2)[2], 0xFA, accuracy: 3)
        }
    }

    func testEveryLookShowsEveryKindOfStructure() throws {
        for m in [crambin, Pdb.caffeine, Pdb.water] {
            for representation in Representation.allCases {
                for hasFog in [false, true] {
                    let view = view(m, width: 180, height: 320)
                    let pixel = try picture(Drawing(m, settings(representation)), view, hasFog: hasFog)
                    let drawn = (0..<320).reduce(0) { count, y in count + (0..<180).filter { pixel($0, y).max()! > 40 }.count }
                    XCTAssertGreaterThan(drawn, 60, "\(m.id) as \(representation), fog \(hasFog)")
                }
            }
        }
    }

    private func view(_ m: Molecule, width: Float, height: Float) -> Projection { view(Camera(), m, width: width, height: height) }
    #endif
}
