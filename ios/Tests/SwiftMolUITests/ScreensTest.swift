import XCTest

/// Goes through the app like a person would, and saves a picture of every screen.
final class ScreensTest: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() {
        continueAfterFailure = true
        XCUIDevice.shared.orientation = .portrait
        app.launch()
    }

    private func picture(_ name: String) {
        guard let folder = ProcessInfo.processInfo.environment["SCREENS"] else { return }
        let shot = XCUIScreen.main.screenshot().image
        let size = app.frame.size
        let file = "\(Int(min(size.width, size.height)))-\(name).jpg"
        try? FileManager.default.createDirectory(atPath: folder, withIntermediateDirectories: true)
        try? shot.jpegData(compressionQuality: 0.8)?.write(to: URL(fileURLWithPath: folder).appendingPathComponent(file))
    }

    private func tap(_ name: String) {
        let button = app.buttons[name].firstMatch
        if button.waitForExistence(timeout: 3) { button.tap() } else { XCTFail("There is no button \(name)") }
    }

    private func wait(_ seconds: Double) { Thread.sleep(forTimeInterval: seconds) }

    private func tapAt(_ x: Double, _ y: Double) { app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)).tap() }

    func offOldTour() {
        wait(2)
        picture("01-start")
        tapAt(0.5, 0.4)
        wait(1.5)
        picture("02-focus")
        tap("Exit Focus")
        wait(1)
        tap("Quick Actions & Tools")
        wait(0.6)
        picture("03-menu")
        tap("Auto-Spin")
        tap("Ribbon (Cartoon)")
        wait(1)
        picture("04-spin-a")
        wait(1)
        picture("05-spin-b")
        tap("Auto-Spin")
        tap("Annotations & 3D Labels")
        wait(1)
        picture("06-annotations")
        tap("All Residues")
        tap("Done")
        wait(1)
        picture("07-labels")
        tap("Quick Actions & Tools")
        tap("Fetch PDB")
        wait(1)
        picture("08-fetch")
        tap("Cancel")
        wait(1)
        tap("Quick Actions & Tools")
        tap("Inspector")
        wait(1)
        picture("09-inspector")
        tap("Done")
        wait(1)
        XCUIDevice.shared.orientation = .landscapeLeft
        wait(2)
        picture("10-landscape")
        XCUIDevice.shared.orientation = .portrait
        wait(1)
        tap("Quick Actions & Tools")
        tap("Sample Molecules")
        wait(1)
        picture("11-samples")
        tap("Caffeine")
        wait(1)
        picture("12-caffeine")
        tap("Quick Actions & Tools")
        tap("Sample Molecules")
        tap("Water Cluster")
        wait(1)
        picture("13-water-as-ribbon")
        tap("Ball & Stick")
        wait(1)
        picture("14-water")
    }

    /// Only here to show what is wrong today.
    func testLabelsAndCard() {
        wait(2)
        tapAt(0.5, 0.4)
        let start = Date()
        XCTAssertTrue(app.buttons["Exit Focus"].waitForExistence(timeout: 15))
        let took = Date().timeIntervalSince(start)
        XCTAssertLessThan(took, 1, "The card took \(took) seconds")
        picture("20-card")
        tap("Exit Focus")
        tap("Quick Actions & Tools")
        tap("Annotations & 3D Labels")
        wait(1)
        tap("Key Sites (S-S)")
        tap("Done")
        wait(3)
        picture("21-key-sites")
        tap("Ribbon (Cartoon)")
        wait(1)
        picture("22-key-sites-ribbon")
        tap("Strip Waters")
        wait(1)
        app.swipeLeft()
        wait(1)
        picture("23-turned")
    }
}
