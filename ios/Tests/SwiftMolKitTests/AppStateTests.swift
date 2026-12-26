import XCTest
@testable import SwiftMolKit

@MainActor
final class AppStateTests: XCTestCase {
    private var store: UserDefaults!
    private let suite = "swiftmol-tests-\(UUID().uuidString)"

    override func setUp() async throws { store = UserDefaults(suiteName: suite) }

    override func tearDown() async throws { store.removePersistentDomain(forName: suite) }

    private func wait(_ what: String, until isTrue: () -> Bool) async throws {
        for _ in 0..<500 {
            if isTrue() { return }
            try await Task.sleep(nanoseconds: 10_000_000)
        }
        XCTFail("Waited in vain: \(what)")
    }

    private func structure(_ id: String) -> Molecule {
        try! PdbParser.parse(Pdb.atom(1, "CA", "GLY", 7, 0, 0, 0, "C", chain: "B"), defaultId: id)
    }

    func testStartsWithASample() {
        let state = AppState(store: store)
        XCTAssertEqual(state.molecule.id, "1CRN")
        XCTAssertEqual(state.sampleIndex, 0)
        XCTAssertNil(state.loading)
        XCTAssertNil(state.message)
    }

    func testOnlyTheLastRequestCounts() async throws {
        let state = AppState(store: store) { id in
            if id == "1SLO" { try? await Task.sleep(nanoseconds: 300_000_000) }
            return try PdbParser.parse(Pdb.atom(1, "O", "HOH", 1, 0, 0, 0, "O"), defaultId: id)
        }
        state.fetch("1SLO")
        XCTAssertNotNil(state.loading)
        state.fetch("1NEW")
        try await wait("1NEW") { state.loading == nil }
        XCTAssertEqual(state.molecule.id, "1NEW")
        XCTAssertNil(state.sampleIndex)
        try await Task.sleep(nanoseconds: 400_000_000)
        XCTAssertEqual(state.molecule.id, "1NEW")

        state.fetch("1SLO")
        state.cancelLoading()
        XCTAssertNil(state.loading)
        try await Task.sleep(nanoseconds: 400_000_000)
        XCTAssertEqual(state.molecule.id, "1NEW")
    }

    func testAProblemIsSaidAndKeepsWhatIsShown() async throws {
        let state = AppState(store: store) { _ in throw UnreadableStructure("Not today.") }
        state.showFetchDialog = true
        state.fetch("9ZZZ")
        try await wait("the problem") { state.loading == nil }
        XCTAssertEqual(state.message, Message(text: "Not today.", isProblem: true))
        XCTAssertEqual(state.molecule.id, "1CRN")
        XCTAssertTrue(state.showFetchDialog)
        state.open(URL(fileURLWithPath: "/nowhere/x.pdb"))
        try await wait("the file") { state.loading == nil }
        XCTAssertEqual(state.message?.text, "The file could not be read.")
    }

    func testAnotherStructureOfTheSameNameIsShown() async throws {
        let other = structure("1CRN")
        let state = AppState(store: store) { _ in other }
        state.focus(on: 300)
        state.fetch("1CRN")
        try await wait("1CRN") { state.loading == nil }
        XCTAssertTrue(state.molecule === other)
        XCTAssertNil(state.focusedAtom)
        XCTAssertTrue(state.focusedPairs.isEmpty)
    }

    func testNotesAndPinsAreKeptForEachStructure() async throws {
        let state = AppState(store: store)
        state.notes.notes = "Zn\tsite 100 % sure,\nsecond line α→β"
        state.pin(state.molecule.atoms[0], text: "  Start ")
        state.pin(state.molecule.atoms[0], text: "  ")
        XCTAssertEqual(state.labels.map(\.text), ["Start"])
        state.loadSample(1)
        XCTAssertEqual(state.notes, StructureNotes())
        XCTAssertTrue(state.labels.isEmpty)

        let again = AppState(store: store)
        XCTAssertEqual(again.notes.notes, "Zn\tsite 100 % sure,\nsecond line α→β")
        XCTAssertEqual(again.notes.pins.map(\.residueLabel), ["THR 1"])
        XCTAssertEqual(again.labels.count, 1)
        again.unpin(again.notes.pins[0].id)
        again.notes.notes = ""
        XCTAssertTrue(again.labels.isEmpty)
        XCTAssertEqual(AppState(store: store).notes, StructureNotes())
    }

    func testResiduesAreFoundAsTheyAreTyped() async throws {
        let mol = try Pdb.parse(
            Pdb.atom(1, "CA", "ALA", -3, 0, 0, 0, "C"), Pdb.atom(2, "CA", "GLY", 52, 9, 0, 0, "C", insertion: "A"), Pdb.atom(3, "CA", "LYS", 52, 20, 0, 0, "C", chain: "B")
        )
        let state = AppState(store: store) { _ in mol }
        state.fetch("1ABC")
        try await wait("1ABC") { state.loading == nil }
        XCTAssertEqual(state.residue(" -3 ", chain: "A")?.resName, "ALA")
        XCTAssertEqual(state.residue("52a", chain: "A")?.resName, "GLY")
        XCTAssertEqual(state.residue("52", chain: "B")?.resName, "LYS")
        for typed in ["", "-", "A", "52", "5 2", "99999999999999999999"] { XCTAssertNil(state.residue(typed, chain: "A"), typed) }
    }

    func testHidingWatersAlsoCountsForTheAtomThatIsLookedAt() {
        let state = AppState(store: store)
        let near = state.molecule.atoms.indices.first { i in state.molecule.focusedHBondPairs(for: state.molecule.atoms[i]).contains { $0.atomB.isWater } }
        state.focus(on: near)
        let all = state.focusedPairs.count
        state.settings.filterWaters = true
        XCTAssertLessThan(state.focusedPairs.count, all)
        state.resetView()
        XCTAssertNil(state.focusedAtom)
        XCTAssertEqual(state.resets, 1)
    }
}

/// Answers instead of the real Protein Data Bank.
private final class PretendServer: URLProtocol {
    override class func canInit(with request: URLRequest) -> Bool { true }

    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let url = request.url!
        switch url.lastPathComponent {
        case "1OFF.pdb": client?.urlProtocol(self, didFailWithError: URLError(.notConnectedToInternet))
        case "1LAT.pdb": client?.urlProtocol(self, didFailWithError: URLError(.timedOut))
        case "1SLO.pdb": break
        case let name:
            let (code, text) = name == "1CRN.pdb" ? (200, "TITLE     FOUND\n" + Pdb.atom(1, "O", "HOH", 1, 0, 0, 0, "O"))
                : name == "1BAD.pdb" ? (200, "<html>Sorry</html>") : name == "5XXX.pdb" ? (503, "busy") : (404, "nothing")
            client?.urlProtocol(self, didReceive: HTTPURLResponse(url: url, statusCode: code, httpVersion: nil, headerFields: nil)!, cacheStoragePolicy: .notAllowed)
            client?.urlProtocol(self, didLoad: Data(text.utf8))
            client?.urlProtocolDidFinishLoading(self)
        }
    }

    override func stopLoading() {}
}

final class RcsbClientTests: XCTestCase {
    private let client: RcsbClient = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [PretendServer.self]
        return RcsbClient(session: URLSession(configuration: configuration))
    }()

    private func problem(_ id: String) async -> String {
        do {
            _ = try await client.fetch(id)
            return "none"
        } catch { return (error as? UnreadableStructure)?.message ?? "\(error)" }
    }

    func testAStructureIsFoundByItsID() async throws {
        let mol = try await client.fetch("1CRN")
        XCTAssertEqual(mol.id, "1CRN")
        XCTAssertEqual(mol.title, "FOUND")
    }

    func testProblemsAreExplained() async {
        for (id, words) in [
            ("9ZZZ", "9ZZZ was not found"), ("5XXX", "503"), ("1BAD", "no atoms"), ("../x", "digit"), ("1OFF", "internet connection"), ("1LAT", "in time")
        ] {
            let text = await problem(id)
            XCTAssertTrue(text.contains(words), text)
        }
    }

    func testIDsAreADigitAndThreeMore() {
        for id in ["1CRN", "4HHB", "7KRR"] { XCTAssertTrue(RcsbClient.isId(id), id) }
        for id in ["", "1CR", "CRN1", "1CRNN", "1C N", "1crn", "1CRÉ", "١CRN"] { XCTAssertFalse(RcsbClient.isId(id), id) }
    }

    func testWaitingCanBeCancelled() async {
        let client = self.client
        let waiting = Task { try await client.fetch("1SLO") }
        try? await Task.sleep(nanoseconds: 100_000_000)
        waiting.cancel()
        let result = await waiting.result
        XCTAssertThrowsError(try result.get())
    }
}
