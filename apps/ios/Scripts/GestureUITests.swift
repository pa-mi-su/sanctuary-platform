import XCTest

final class EdgeBackUITests: XCTestCase {
    @MainActor private func launch() -> XCUIApplication {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US", "-sanctuary.announcements", "NO", "-sanctuary.announcements.invitation-version", "__APP_VERSION__"]
        app.launch()
        if app.buttons["Not now"].waitForExistence(timeout: 4) { app.buttons["Not now"].tap() }
        return app
    }
    @MainActor private func back(_ app: XCUIApplication) {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.005, dy: 0.5))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.42, dy: 0.5))
        start.press(forDuration: 0.05, thenDragTo: end)
    }
    @MainActor func testLeftEdgeBackReturnsOneScreenAcrossFormsSettingsAndDocuments() {
        let app = launch()
        XCTAssertTrue(app.buttons["sanctuary.tab.me"].waitForExistence(timeout: 10))
        app.buttons["sanctuary.tab.me"].tap()
        let login = app.buttons["sanctuary.auth.login-choice"]
        XCTAssertTrue(login.waitForExistence(timeout: 10))
        for _ in 0..<3 { if !login.isHittable { app.swipeUp() } }
        login.tap()
        XCTAssertTrue(app.textFields["Email"].waitForExistence(timeout: 5))
        app.textFields["Email"].tap()
        XCTAssertTrue(app.keyboards.firstMatch.waitForExistence(timeout: 5))
        back(app)
        XCTAssertTrue(app.textFields["Email"].exists)
        XCTAssertFalse(app.keyboards.firstMatch.exists)
        back(app)
        XCTAssertTrue(login.waitForExistence(timeout: 5))
        XCTAssertFalse(app.textFields["Email"].exists)
        app.swipeDown(); app.swipeDown()
        app.buttons["Settings"].firstMatch.tap()
        XCTAssertTrue(app.buttons["General"].firstMatch.waitForExistence(timeout: 5))
        app.buttons["General"].firstMatch.tap()
        back(app)
        XCTAssertTrue(app.buttons["General"].firstMatch.waitForExistence(timeout: 5))
        app.buttons["Support & Legal"].firstMatch.tap()
        app.buttons["Privacy Policy"].firstMatch.tap()
        back(app)
        XCTAssertTrue(app.buttons["Privacy Policy"].firstMatch.waitForExistence(timeout: 5))
        back(app)
        XCTAssertTrue(app.buttons["Support & Legal"].firstMatch.waitForExistence(timeout: 5))
        back(app)
        XCTAssertFalse(app.buttons["Support & Legal"].firstMatch.exists)
        XCTAssertTrue(app.buttons["Settings"].firstMatch.exists)
    }
    @MainActor private func calendarSnapshot(_ app: XCUIApplication) -> String {
        let query = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH %@", "sanctuary.calendar.day."))
        // One accessibility snapshot avoids a separate remote call per calendar cell.
        let text = query.debugDescription as NSString
        let pattern = try! NSRegularExpression(pattern: "identifier: '(sanctuary\\.calendar\\.day\\.[^']+)'")
        var seen = Set<String>()
        let days = pattern.matches(in: text as String, range: NSRange(location: 0, length: text.length))
            .map { text.substring(with: $0.range(at: 1)) }.filter { seen.insert($0).inserted }
        return app.buttons["sanctuary.calendar.date-picker"].label + "|" + days.joined(separator: ",")
    }
    @MainActor private func settledCalendar(_ app: XCUIApplication, equalTo expected: String? = nil,
                                           differentFrom original: String? = nil) -> String {
        var previous: String?
        var current = ""
        let ready = XCTNSPredicateExpectation(predicate: NSPredicate { _, _ in
            current = self.calendarSnapshot(app)
            let matches = (expected == nil || current == expected) && (original == nil || current != original)
            defer { previous = current }
            return matches && current == previous
        }, object: nil)
        XCTAssertEqual(XCTWaiter.wait(for: [ready], timeout: 15), .completed,
                       "Calendar did not settle to the arrow/swipe equivalent: \(current)")
        return current
    }
    @MainActor func testSaintAndNovenaCalendarSwipesMatchArrowNavigationInEveryMode() {
        let app = launch()
        for family in ["Saints", "Novenas"] {
            app.buttons["sanctuary.tab." + family.lowercased()].tap()
            let header = app.buttons["sanctuary.calendar.date-picker"]
            XCTAssertTrue(header.waitForExistence(timeout: 10))
            for mode in ["Day", "Week", "Month"] {
                app.buttons[mode].firstMatch.tap()
                let original = settledCalendar(app)
                let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5))
                let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.5))
                app.buttons["sanctuary.calendar.next"].tap()
                let next = settledCalendar(app, differentFrom: original)
                app.buttons["sanctuary.calendar.previous"].tap()
                _ = settledCalendar(app, equalTo: original)
                start.press(forDuration: 0.05, thenDragTo: end)
                _ = settledCalendar(app, equalTo: next)
                end.press(forDuration: 0.05, thenDragTo: start)
                _ = settledCalendar(app, equalTo: original)
                app.buttons["sanctuary.calendar.previous"].tap()
                let previous = settledCalendar(app, differentFrom: original)
                app.buttons["sanctuary.calendar.next"].tap()
                _ = settledCalendar(app, equalTo: original)
                end.press(forDuration: 0.05, thenDragTo: start)
                _ = settledCalendar(app, equalTo: previous)
                start.press(forDuration: 0.05, thenDragTo: end)
                _ = settledCalendar(app, equalTo: original)
            }
            let original = header.label
            app.swipeUp()
            XCTAssertEqual(header.label, original)
            let search = app.buttons.containing(.staticText, identifier: "Search " + family).firstMatch
            XCTAssertTrue(search.waitForExistence(timeout: 5))
            search.tap()
            XCTAssertTrue(app.textFields.firstMatch.waitForExistence(timeout: 5))
            back(app)
            XCTAssertTrue(header.waitForExistence(timeout: 5))
        }
    }
}
