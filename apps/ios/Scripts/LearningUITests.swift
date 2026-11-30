import Network
import XCTest

/// Fixture transport lives only in XCTest. The app runs its real learning store,
/// decoder, SwiftUI screens and native Back coordinator against these HTTP DTOs.
private final class LearningFixtureServer: @unchecked Sendable {
  let listener: NWListener
  let fixtures: [String: Any]
  private var profile: [String: Any] = [:]
  private var loggedIn = false
  private let queue = DispatchQueue(label: "sanctuary.learning.ui-fixture")
  init() throws {
    fixtures =
      try JSONSerialization.jsonObject(
        with: Data(
          #"""
          __LEARNING_FIXTURES__
          """#.utf8)) as! [String: Any]
    listener = try NWListener(using: .tcp, on: .any)
  }
  func start() throws -> UInt16 {
    let ready = DispatchSemaphore(value: 0)
    listener.stateUpdateHandler = { state in if case .ready = state { ready.signal() } }
    listener.newConnectionHandler = { [weak self] connection in
      guard let self else { return }
      connection.start(queue: self.queue)
      self.receive(connection, buffer: Data())
    }
    listener.start(queue: queue)
    guard ready.wait(timeout: .now() + 5) == .success, let port = listener.port else {
      throw NSError(domain: "LearningFixture", code: 1)
    }
    return port.rawValue
  }
  private func receive(_ connection: NWConnection, buffer: Data) {
    connection.receive(minimumIncompleteLength: 1, maximumLength: 65536) {
      [weak self] data, _, complete, error in
      guard let self else { return }
      var bytes = buffer
      if let data { bytes.append(data) }
      if let text = String(data: bytes, encoding: .utf8), text.contains("\r\n\r\n") {
        let parts = text.components(separatedBy: "\r\n\r\n")
        let headers = parts[0].components(separatedBy: "\r\n")
        let length =
          headers.first { $0.lowercased().hasPrefix("content-length:") }.flatMap {
            Int($0.split(separator: ":").last?.trimmingCharacters(in: .whitespaces) ?? "")
          } ?? 0
        if parts.dropFirst().joined(separator: "\r\n\r\n").utf8.count < length {
          self.receive(connection, buffer: bytes)
          return
        }
        let target =
          text.components(separatedBy: "\r\n").first?.components(separatedBy: " ").dropFirst().first
          ?? "/"
        let url = URLComponents(string: "http://fixture" + target)!
        let audience = url.queryItems?.first { $0.name == "audience" }?.value ?? "family"
        let method = text.components(separatedBy: " ").first ?? "GET"
        var payload: Any = [:]
        var status = 200
        let posted = text.components(separatedBy: "\r\n\r\n").dropFirst().joined(
          separator: "\r\n\r\n")
        let request =
          (try? JSONSerialization.jsonObject(with: Data(posted.utf8))) as? [String: Any] ?? [:]
        switch url.path {
        case "/auth/login":
          self.loggedIn = true
          payload = [
            "accessToken": "ui-fixture-only", "idToken": "ui-fixture-only",
            "refreshToken": "ui-fixture-only", "tokenType": "Bearer", "expiresIn": 3600,
            "email": "learning@example.invalid", "displayName": "Learning QA",
          ]
        case "/me":
          if !self.loggedIn { status = 401 }
          payload = [
            "userId": "00000000-0000-4000-8000-000000000001", "email": "learning@example.invalid",
            "displayName": "Learning QA", "preferredLanguage": "en",
            "novenaRemindersEnabled": false, "feastRemindersEnabled": false,
            "emailUpdatesEnabled": false, "onboardingCompleted": true, "favoriteSaintCount": 0,
            "favoriteNovenaCount": 0, "favoritePrayerCount": 0, "activeNovenaCount": 0,
            "completedNovenaCount": 0,
          ]
        case "/me/learn/profile":
          if method == "PUT" { self.profile = request }
          payload = self.profile
        case "/me/learn/reading":
          let lessonId = request["lessonId"] as? String ?? ""
          let lesson = self.fixtures["lesson-" + lessonId] as? [String: Any] ?? [:]
          let reading = lesson["reading"] as? String ?? ""
          payload = [
            "lessonId": lessonId, "highestStep": request["step"] as? Int ?? 0,
            "totalSteps": reading.components(separatedBy: "\n\n").count,
            "lastViewedAt": "2026-11-29T12:00:00Z",
          ]
        case "/me/learn/library", "/content/learn/library":
          payload = self.fixtures["library-" + audience] ?? [:]
        case "/content/learn/cards": payload = self.fixtures["cards-" + audience] ?? [:]
        case "/content/learn/daily": payload = self.fixtures["daily-" + audience] ?? [:]
        case "/me/favorites", "/me/novenas", "/me/novena-commitments": payload = []
        default:
          payload =
            self.fixtures["lesson-" + (url.path.components(separatedBy: "/").last ?? "")] ?? [:]
        }
        let body = (try? JSONSerialization.data(withJSONObject: payload)) ?? Data("{}".utf8)
        var response = Data(
          "HTTP/1.1 \(status) \(status == 200 ? "OK" : "Unauthorized")\r\nContent-Type: application/json\r\nContent-Length: \(body.count)\r\nConnection: close\r\n\r\n"
            .utf8)
        response.append(body)
        connection.send(
          content: response, completion: .contentProcessed { _ in connection.cancel() })
      } else if !complete && error == nil {
        self.receive(connection, buffer: bytes)
      } else {
        connection.cancel()
      }
    }
  }
  func stop() { listener.cancel() }
}

final class LearningUITests: XCTestCase {
  @MainActor private func dismissFixturePasswordPrompt(_ app: XCUIApplication) {
    let sheet = app.sheets["Save Password?"]
    if sheet.exists { sheet.buttons["Not Now"].tap() }
  }
  @MainActor private func tap(_ element: XCUIElement, in app: XCUIApplication) {
    XCTAssertTrue(element.waitForExistence(timeout: 8), app.debugDescription)
    // A partially visible Home card can be hittable while its center is
    // covered by the bottom navigation. Scroll the whole target into view.
    let window = app.windows.firstMatch.frame
    for _ in 0..<6 {
      // This system sheet can arrive after sign-in has already rendered onboarding.
      dismissFixturePasswordPrompt(app)
      let frame = element.frame
      if element.isHittable && frame.minY > window.minY
        && frame.maxY < window.maxY - window.height * 0.15
      {
        break
      }
      // Resolve the container at use time: indexed snapshots become stale during navigation animations.
      let identifier = element.identifier.isEmpty ? element.label : element.identifier
      let scroll = app.scrollViews.containing(.any, identifier: identifier).firstMatch
      let surface = scroll.exists ? scroll : app
      // Start below Home's horizontal carousel, whose pan recognizer owns its center.
      let lower = surface.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.84))
      let upper = surface.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.35))
      if frame.midY < window.midY {
        upper.press(forDuration: 0.05, thenDragTo: lower)
      } else {
        lower.press(forDuration: 0.05, thenDragTo: upper)
      }
    }
    // Hittability may change while the system presents its asynchronous save sheet.
    // Keep resolving/dismissing that sheet until the intended control is ready;
    // the interruption monitor also handles presentation during the actual tap.
    let ready = XCTNSPredicateExpectation(predicate: NSPredicate { _, _ in
      self.dismissFixturePasswordPrompt(app)
      return element.isHittable
    }, object: nil)
    XCTAssertEqual(XCTWaiter.wait(for: [ready], timeout: 15), .completed, app.debugDescription)
    element.tap()
  }
  @MainActor private func back(_ app: XCUIApplication) {
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.005, dy: 0.5))
      .press(
        forDuration: 0.05,
        thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.42, dy: 0.5)))
  }
  @MainActor private func capture(_ app: XCUIApplication, _ name: String) {
    let image = XCTAttachment(screenshot: app.screenshot())
    image.name = name
    image.lifetime = .keepAlways
    add(image)
  }
  @MainActor func testEveryAudienceCanReadLearnAndRevealCardsWithOneScreenBack() throws {
    continueAfterFailure = false
    let server = try LearningFixtureServer()
    let port = try server.start()
    defer { server.stop() }
    let app = XCUIApplication()
    let passwordInterruption = addUIInterruptionMonitor(withDescription: "Fixture password save sheet") { sheet in
      guard sheet.label == "Save Password?" || sheet.staticTexts["Save Password?"].exists else { return false }
      guard sheet.buttons["Not Now"].exists else { return false }
      sheet.buttons["Not Now"].tap()
      return true
    }
    defer { removeUIInterruptionMonitor(passwordInterruption) }
    app.launchEnvironment["SANCTUARY_API_BASE_URL"] = "http://127.0.0.1:\(port)"
    app.launchArguments = [
      "-AppleLanguages", "(en)", "-AppleLocale", "en_US", "-sanctuary.announcements", "NO",
      "-sanctuary.announcements.invitation-version", "__APP_VERSION__",
    ]
    app.launch()
    XCTAssertTrue(app.buttons["sanctuary.tab.home"].waitForExistence(timeout: 8))
    app.buttons["sanctuary.tab.home"].tap()
    tap(app.buttons["sanctuary.home.learn"], in: app)
    capture(app, "learning-member-gate")
    if app.buttons["Sign in or create an account"].exists {
      tap(app.buttons["Sign in or create an account"], in: app)
      app.alerts.buttons["Sign In"].tap()
      tap(app.textFields["Email"], in: app)
      app.textFields["Email"].typeText("learning@example.invalid")
      tap(app.secureTextFields["Password"], in: app)
      app.secureTextFields["Password"].typeText("FixtureOnly123!")
      if app.buttons["Done"].exists { app.buttons["Done"].tap() }
      tap(app.buttons["Login"], in: app)
      // iOS may offer to save the fixture password over the onboarding screen.
      let passwordPrompt = app.buttons["Not Now"]
      if passwordPrompt.waitForExistence(timeout: 3) { passwordPrompt.tap() }
      XCTAssertTrue(
        app.buttons["sanctuary.learn.path.family"].waitForExistence(timeout: 10),
        app.debugDescription)
    }
    capture(app, "learning-onboarding")
    for audience in ["family", "explore", "deepen"] {
      tap(app.buttons["sanctuary.learn.path." + audience], in: app)
      if audience == "family" {
        tap(app.buttons["Start with the basics"], in: app)
      } else {
        tap(app.buttons["Help me find my level"], in: app)
        tap(
          app.buttons[audience == "explore" ? "I know some foundations" : "I’m ready to go deeper"],
          in: app)
      }
      let library = server.fixtures["library-" + audience] as! [String: Any]
      let item = (library["items"] as! [[String: Any]])[0]
      let id = item["id"] as! String
      tap(app.buttons["sanctuary.learn.lesson." + id], in: app)
      for _ in 0..<12 {
        if app.buttons["Practice this lesson"].exists { break }
        tap(app.buttons["Keep discovering"], in: app)
      }
      XCTAssertTrue(app.buttons["Practice this lesson"].waitForExistence(timeout: 8))
      capture(app, "learning-reading-" + audience)
      back(app)
      tap(app.buttons["Flashcards"], in: app)
      tap(app.buttons["Reveal answer"], in: app)
      let cards = server.fixtures["cards-" + audience] as! [String: Any]
      let card = (cards["items"] as! [[String: Any]])[0]
      XCTAssertTrue(app.staticTexts[card["explanation"] as! String].waitForExistence(timeout: 5))
      capture(app, "learning-flashcard-" + audience)
      back(app)
      tap(app.buttons["Change path"], in: app)
    }
    back(app)
    XCTAssertTrue(app.buttons["sanctuary.home.learn"].waitForExistence(timeout: 5))
  }
}
