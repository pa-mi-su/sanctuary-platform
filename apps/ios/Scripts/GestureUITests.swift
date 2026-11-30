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
    @MainActor func testPasswordRevealKeepsKeyboardAndDraft() {
        let app = launch()
        app.buttons["sanctuary.tab.me"].tap()
        let login = app.buttons["sanctuary.auth.login-choice"]
        XCTAssertTrue(login.waitForExistence(timeout: 8))
        for _ in 0..<3 { if !login.isHittable { app.swipeUp() } }
        login.tap()
        let password = app.secureTextFields["Password"]
        XCTAssertTrue(password.waitForExistence(timeout: 5))
        for _ in 0..<5 {
            if password.isHittable && password.frame.maxY < app.windows.firstMatch.frame.maxY * 0.8 { break }
            app.swipeUp()
        }
        password.tap()
        password.typeText("LocalOnly123!")
        var expected = "LocalOnly123!"
        for _ in 0..<3 {
            app.buttons["Show password"].tap()
            let revealed = app.textFields["Password"]
            XCTAssertTrue(revealed.waitForExistence(timeout: 5))
            XCTAssertEqual(revealed.value as? String, expected)
            XCTAssertTrue(app.keyboards.firstMatch.waitForExistence(timeout: 5))
            revealed.typeText("x")
            expected += "x"
            app.buttons["Hide password"].tap()
            XCTAssertTrue(password.waitForExistence(timeout: 5))
            XCTAssertTrue(app.keyboards.firstMatch.waitForExistence(timeout: 5))
        }
    }
    @MainActor func testSaintAndNovenaCalendarSwipesMatchArrowNavigationInEveryMode() {
        let app = launch()
        for family in ["Saints", "Novenas"] {
            app.buttons["sanctuary.tab." + family.lowercased()].tap()
            let header = app.buttons["sanctuary.calendar.date-picker"]
            XCTAssertTrue(header.waitForExistence(timeout: 10))
            for mode in ["Day", "Week", "Month"] {
                app.buttons[mode].firstMatch.tap()
                let original = header.label
                let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5))
                let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.5))
                start.press(forDuration: 0.05, thenDragTo: end)
                XCTAssertNotEqual(header.label, original)
                app.buttons["sanctuary.calendar.previous"].tap()
                XCTAssertEqual(header.label, original)
                app.buttons["sanctuary.calendar.previous"].tap()
                let previousHeader = header.label
                let dayQuery = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH %@", "sanctuary.calendar.day."))
                let previousDays = dayQuery.allElementsBoundByIndex.map(\.identifier)
                app.buttons["sanctuary.calendar.next"].tap()
                end.press(forDuration: 0.05, thenDragTo: start)
                XCTAssertEqual(header.label, previousHeader)
                XCTAssertEqual(dayQuery.allElementsBoundByIndex.map(\.identifier), previousDays)
                app.buttons["sanctuary.calendar.next"].tap()
                XCTAssertEqual(header.label, original)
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
