import XCTest

/// Goes through the app like a person would, and saves a picture of every screen.
final class ScreensTest: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() {
        continueAfterFailure = true
        XCUIDevice.shared.orientation = .portrait
        app.launch()
    }

    override func tearDown() { XCUIDevice.shared.orientation = .portrait }

    private func picture(_ name: String, after seconds: Double = 1) {
        Thread.sleep(forTimeInterval: seconds)
        guard let folder = ProcessInfo.processInfo.environment["SCREENS"] else { return }
        let shot = XCUIScreen.main.screenshot().image
        let size = app.frame.size
        let file = "\(Int(min(size.width, size.height)))-\(name).jpg"
        try? FileManager.default.createDirectory(atPath: folder, withIntermediateDirectories: true)
        try? shot.jpegData(compressionQuality: 0.8)?.write(to: URL(fileURLWithPath: folder).appendingPathComponent(file))
    }

    /// Taps a button, and moves its row sideways first when it is not completely on the screen.
    private func tap(_ name: String, line: UInt = #line) {
        let button = app.buttons[name].firstMatch
        guard button.waitForExistence(timeout: 5) else { return XCTFail("There is no button \(name)", line: line) }
        for _ in 0..<5 {
            let frame = button.frame, screen = app.frame
            if frame.minX >= screen.minX && frame.maxX <= screen.maxX { break }
            let row = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: screen.midX, dy: frame.midY))
            let way = CGVector(dx: frame.minX < screen.minX ? 150 : -150, dy: 0)
            row.press(forDuration: 0.05, thenDragTo: row.withOffset(way), withVelocity: .slow, thenHoldForDuration: 0.2) // It must not roll on.
        }
        button.tap()
    }

    private func choose(_ name: String, line: UInt = #line) {
        tap(name, line: line)
        XCTAssertTrue(app.buttons[name].firstMatch.isSelected, "\(name) is not chosen", line: line)
    }

    private func tapAt(_ x: Double, _ y: Double) { app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)).tap() }

    private func menu(_ name: String) {
        tap("Quick Actions & Tools")
        tap(name)
    }

    func testStructureAndLabels() {
        picture("01-start", after: 2)
        // Around the middle of the free part there is always an atom.
        tapAt(0.5, 0.36)
        XCTAssertTrue(app.buttons["Exit Focus"].waitForExistence(timeout: 3))
        picture("02-focus", after: 1.5)
        tap("+ Pin")
        picture("03-pinned")
        tap("Exit Focus")
        tap("Quick Actions & Tools")
        picture("04-menu")
        tap("Annotations & 3D Labels")
        choose("All Residues")
        picture("05-annotations")
        tap("Done")
        picture("06-labels")
        choose("Ribbon (Cartoon)")
        choose("Secondary Structure")
        menu("Annotations & 3D Labels")
        choose("Key Sites (S-S)")
        tap("Done")
        picture("07-ribbon")
        tapAt(0.5, 0.36)
        XCTAssertTrue(app.buttons["Exit Focus"].waitForExistence(timeout: 3))
        picture("08-ribbon-focus", after: 1.5)
        tap("Exit Focus")
        XCTAssertFalse(app.buttons["Exit Focus"].waitForExistence(timeout: 1))

        XCUIDevice.shared.orientation = .landscapeLeft
        picture("09-landscape", after: 2)
        tapAt(0.66, 0.5)
        XCTAssertTrue(app.buttons["Exit Focus"].waitForExistence(timeout: 3))
        picture("10-landscape-focus", after: 2)
        tap("Quick Actions & Tools")
        picture("11-landscape-menu")
        XCTAssertGreaterThanOrEqual(app.buttons["Exit Focus"].frame.minY, app.buttons["Inspector"].frame.maxY, "The menu covers the card")
    }

    func testLooks() {
        tap("More Display & Curation Settings")
        picture("20-more")
        app.switches["Global Polar Contacts (H-Bonds), Hydrogen bonds of the backbone and the side chains"].firstMatch.tap()
        choose("Publication Light")
        tap("More Display & Curation Settings")
        choose("Wireframe")
        picture("21-contacts-light")
        choose("Backbone Trace")
        choose("Rainbow (N→C)")
        picture("22-backbone")
        choose("Spacefill (vdW)")
        choose("Element (CPK)")
        tap("Waters")
        picture("23-spacefill")

        let structure = app.otherElements.matching(NSPredicate(format: "label BEGINSWITH '3D view of'")).firstMatch
        XCTAssertTrue(structure.exists)
        let before = XCUIScreen.main.screenshot().pngRepresentation
        menu("Auto-Spin")
        picture("24-spinning")
        XCTAssertNotEqual(before, XCUIScreen.main.screenshot().pngRepresentation)
        tap("Auto-Spin")
        tap("Reset Camera")
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'WATER STRUCTURE'")).firstMatch.tap()
        picture("25-closed-panel", after: 1.5)
    }

    func testSamplesAndSheets() {
        menu("Fetch PDB")
        tap("1UBQ, •  Ubiquitin (Signaling)")
        picture("30-fetch")
        tap("Cancel")
        menu("Inspector")
        picture("31-inspector")
        app.swipeUp(velocity: .fast)
        picture("32-inspector-end")
        tap("Done")
        choose("Ribbon (Cartoon)")
        menu("Sample Molecules")
        picture("33-samples")
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Caffeine'")).firstMatch.tap()
        picture("34-caffeine", after: 1.5)
        menu("Sample Molecules")
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Water'")).allElementsBoundByIndex.last?.tap()
        picture("35-water", after: 1.5)
    }
}
