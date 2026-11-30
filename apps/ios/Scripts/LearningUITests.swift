import Network
import XCTest

/// Fixture transport lives only in XCTest. The app runs its real learning store,
/// decoder, SwiftUI screens and native Back coordinator against these HTTP DTOs.
private final class LearningFixtureServer: @unchecked Sendable {
  let listener: NWListener
  let fixtures: [String: Any]
  private var profile: [String: Any] = [:]
  private var loggedIn = false
  private var runs: [String: [String: Any]] = [:]
  private var runAudiences: [String: String] = [:]
  private var startRequests: [String: String] = [:]
  private var completedLessons = Set<String>()
  private var retiredPaths = Set<String>()
  private var failAnswerAfterSave = false
  private var failCardsOnce = false
  private var paginatedCards = false
  private var reviewRequests: [String] = []
  private var answerRequests: [Int] = []
  func makeNextAnswerUncertain() { queue.sync { failAnswerAfterSave = true } }
  func failNextCardsPage() { queue.sync { failCardsOnce = true } }
  func usePaginatedCards() { queue.sync { paginatedCards = true } }
  func retire(_ audience: String) { queue.sync { _ = retiredPaths.insert(audience) } }
  var recordedReviews: [String] { queue.sync { reviewRequests } }
  var recordedAnswers: [Int] { queue.sync { answerRequests } }
  private func runStart(_ body: [String: Any], audience: String) -> (Int, Any) {
    let request = body["requestId"] as! String
    if let id = startRequests[request], let existing = runs[id] { return (200, existing) }
    if retiredPaths.contains(audience) { return (404, ["detail": "Lesson retired."]) }
    let mode = body["daily"] as? Bool == true ? "daily" : "lesson"
    if let existing = runs.values.first(where: {
      runAudiences[$0["id"] as! String] == audience && $0["mode"] as? String == mode
        && (mode == "daily" || $0["completed"] as? Bool != true)
    }) {
      startRequests[request] = existing["id"] as? String
      return (200, existing)
    }
    var run = fixtures["run-" + audience] as! [String: Any]
    run["id"] = request
    run["mode"] = mode
    if mode == "daily" { run["lessonId"] = NSNull(); run["day"] = "2026-11-29" }
    runs[request] = run; runAudiences[request] = audience; startRequests[request] = request
    return (200, run)
  }
  private func runAnswer(_ id: String, question: String, body: [String: Any]) -> (Int, Any) {
    guard var run = runs[id], let audience = runAudiences[id] else { return (404, [:]) }
    let selected = body["selected"] as! Int
    answerRequests.append(selected)
    var answers = run["answers"] as! [[String: Any]]
    if !answers.contains(where: { $0["questionId"] as? String == question }) {
      let prompts = run["questions"] as! [[String: Any]]
      guard let prompt = prompts.first(where: { $0["id"] as? String == question }) else { return (400, [:]) }
      let deck = fixtures["cards-" + audience] as! [String: Any]
      let card = (deck["items"] as! [[String: Any]]).first { $0["id"] as? String == question }!
      let options = prompt["options"] as! [String]
      let correct = options.firstIndex(of: card["answer"] as! String)!
      answers.append(["questionId": question, "selected": selected, "correctOption": correct,
        "correct": selected == correct, "explanation": card["explanation"]!, "sources": card["sources"]!])
      run["answers"] = answers
      run["score"] = answers.filter { $0["correct"] as? Bool == true }.count
      run["completed"] = answers.count == prompts.count
      if run["completed"] as? Bool == true, let lesson = run["lessonId"] as? String { completedLessons.insert(lesson) }
      runs[id] = run
    }
    if failAnswerAfterSave { failAnswerAfterSave = false; return (503, ["detail": "Uncertain response fixture"]) }
    return (200, run)
  }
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
        var audience = url.queryItems?.first { $0.name == "audience" }?.value ?? "family"
        let method = text.components(separatedBy: " ").first ?? "GET"
        var payload: Any = [:]
        var status = 200
        let posted = text.components(separatedBy: "\r\n\r\n").dropFirst().joined(
          separator: "\r\n\r\n")
        let request =
          (try? JSONSerialization.jsonObject(with: Data(posted.utf8))) as? [String: Any] ?? [:]
        if let chosen = request["audience"] as? String { audience = chosen }
        switch url.path {
        case "/auth/refresh": status = 401
        case "/me/learn/runs":
          (status, payload) = self.runStart(request, audience: audience)
        case "/me/learn/review":
          if method == "POST" {
            self.reviewRequests.append(request["eventId"] as! String)
            var result = self.fixtures["review-result"] as! [String: Any]
            result["questionId"] = request["questionId"]
            payload = result
          } else {
            payload = (self.fixtures["cards-" + audience] as! [String: Any])["items"]!
          }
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
          var library = self.fixtures["library-" + audience] as! [String: Any]
          var items = library["items"] as! [[String: Any]]
          for i in items.indices { items[i]["completed"] = self.completedLessons.contains(items[i]["id"] as! String) }
          library["items"] = self.retiredPaths.contains(audience) ? [] : items
          payload = library
        case "/content/learn/cards":
          if self.failCardsOnce { self.failCardsOnce = false; status = 503 }
          var deck = self.fixtures["cards-" + audience] as! [String: Any]
          if self.paginatedCards {
            let items = deck["items"] as! [[String: Any]]
            if url.queryItems?.contains(where: { $0.name == "after" }) == true {
              deck["items"] = Array(items.dropFirst()); deck["nextCursor"] = NSNull()
            } else {
              deck["items"] = Array(items.prefix(1)); deck["nextCursor"] = "next-page"
            }
          }
          payload = deck
        case "/content/learn/daily": payload = self.fixtures["daily-" + audience] ?? [:]
        case "/me/favorites", "/me/novenas", "/me/novena-commitments": payload = []
        default:
          let pieces = url.path.split(separator: "/").map(String.init)
          if pieces.count == 6 && Array(pieces.prefix(3)) == ["me", "learn", "runs"] && pieces[4] == "answers" {
            (status, payload) = self.runAnswer(pieces[3], question: pieces[5], body: request)
          } else if pieces.count == 4 && Array(pieces.prefix(3)) == ["me", "learn", "runs"] {
            payload = self.runs[pieces[3]] ?? [:]
          } else {
            payload = self.fixtures["lesson-" + (pieces.last ?? "")] ?? [:]
          }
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
  @MainActor private func appeared(_ element: XCUIElement, timeout: TimeInterval = 8) -> Bool {
    element.exists || element.waitForExistence(timeout: timeout)
  }
  @MainActor private func tap(_ element: XCUIElement, in app: XCUIApplication, home: Bool = false, auth: Bool = false) {
    // iOS can present password saving after login has already revealed learning.
    // Handle that system sheet before the fast path as well as scroll targeting.
    if app.sheets["Save Password?"].exists { app.sheets["Save Password?"].buttons["Not Now"].tap() }
    // Learning is a full-screen cover, so its already-hittable controls need
    // neither another polling interval nor Home/navigation geometry queries.
    if !home && !auth && element.exists && element.isHittable {
      element.tap()
      return
    }
    XCTAssertTrue(appeared(element), app.debugDescription)
    let window = app.windows.firstMatch.frame
    for _ in 0..<6 {
      let frame = element.frame
      let learning = app.scrollViews["sanctuary.learn.scroll"]
      let home = app.scrollViews["sanctuary.home.scroll"]
      let authenticating = app.textFields["Email"].exists
      let inLearning = learning.exists && !authenticating
      let inHome = home.exists && !learning.exists && !authenticating
      let viewport = (inLearning ? learning.frame : inHome ? home.frame : window).intersection(window)
      let navigation = app.otherElements["sanctuary.bottom-navigation"]
      let bottom = inHome && navigation.exists ? navigation.frame.minY - 12 : viewport.maxY - 8
      // Decorative clipped artwork can enlarge an accessibility rectangle.
      // The actual tap point must be visible and clear of the navigation bar.
      if element.isHittable && frame.midY > viewport.minY + 8 && frame.midY < bottom { break }
      if inHome {
        // Begin below the nested horizontal carousel, in the owning vertical
        // scroll view. Application-wide swipes can be consumed by the carousel.
        let x = viewport.minX + viewport.width * 0.9
        let lower = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: x, dy: bottom - 12))
        let upper = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: x, dy: viewport.minY + viewport.height * 0.3))
        if frame.midY < viewport.midY { upper.press(forDuration: 0.05, thenDragTo: lower) }
        else { lower.press(forDuration: 0.05, thenDragTo: upper) }
      } else {
        let scroll = inLearning ? learning : app
        if frame.midY < viewport.midY { scroll.swipeDown() } else { scroll.swipeUp() }
      }
    }
    XCTAssertTrue(element.isHittable, app.debugDescription)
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
    app.launchEnvironment["SANCTUARY_API_BASE_URL"] = "http://127.0.0.1:\(port)"
    app.launchArguments = [
      "-AppleLanguages", "(en)", "-AppleLocale", "en_US", "-sanctuary.announcements", "NO",
      "-sanctuary.announcements.invitation-version", "__APP_VERSION__",
    ]
    addUIInterruptionMonitor(withDescription: "Password saving") { alert in
      if alert.buttons["Not Now"].exists { alert.buttons["Not Now"].tap(); return true }
      return false
    }
    app.launch()
    XCTAssertTrue(appeared(app.buttons["sanctuary.tab.home"], timeout: 8))
    app.buttons["sanctuary.tab.home"].tap()
    tap(app.buttons["sanctuary.home.learn"], in: app, home: true)
    capture(app, "learning-member-gate")
    if app.buttons["Sign in or create an account"].exists {
      tap(app.buttons["Sign in or create an account"], in: app)
      app.alerts.buttons["Sign In"].tap()
      tap(app.textFields["Email"], in: app, auth: true)
      app.textFields["Email"].typeText("learning@example.invalid")
      tap(app.secureTextFields["Password"], in: app, auth: true)
      app.secureTextFields["Password"].typeText("FixtureOnly123!")
      if app.buttons["Done"].exists { app.buttons["Done"].tap() }
      tap(app.buttons["Login"], in: app, auth: true)
      if appeared(app.sheets["Save Password?"], timeout: 8) {
        app.sheets["Save Password?"].buttons["Not Now"].tap()
      }
      XCTAssertTrue(
        appeared(app.buttons["sanctuary.learn.path.family"], timeout: 10),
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
      XCTAssertTrue(appeared(app.buttons["Practice this lesson"], timeout: 8))
      capture(app, "learning-reading-" + audience)
      back(app)
      tap(app.buttons["Flashcards"], in: app)
      tap(app.buttons["Reveal answer"], in: app)
      let cards = server.fixtures["cards-" + audience] as! [String: Any]
      let card = (cards["items"] as! [[String: Any]])[0]
      XCTAssertTrue(appeared(app.staticTexts[card["explanation"] as! String], timeout: 5))
      capture(app, "learning-flashcard-" + audience)
      back(app)
      tap(app.buttons["Change path"], in: app)
    }
    back(app)
    XCTAssertTrue(appeared(app.buttons["sanctuary.home.learn"], timeout: 5))
  }
  @MainActor func testPracticeResumeDailyAndUncertainWrites() throws {
    continueAfterFailure = false
    let server = try LearningFixtureServer()
    let port = try server.start()
    defer { server.stop() }
    let app = XCUIApplication()
    app.launchEnvironment["SANCTUARY_API_BASE_URL"] = "http://127.0.0.1:\(port)"
    app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US", "-sanctuary.announcements", "NO",
      "-sanctuary.announcements.invitation-version", "__APP_VERSION__"]
    addUIInterruptionMonitor(withDescription: "Password saving") { alert in
      if alert.buttons["Not Now"].exists { alert.buttons["Not Now"].tap(); return true }
      return false
    }
    app.launch()
    tap(app.buttons["sanctuary.home.learn"], in: app, home: true)
    if app.buttons["Sign in or create an account"].exists {
      tap(app.buttons["Sign in or create an account"], in: app)
      app.alerts.buttons["Sign In"].tap()
      tap(app.textFields["Email"], in: app, auth: true)
      app.textFields["Email"].typeText("learning@example.invalid")
      tap(app.secureTextFields["Password"], in: app, auth: true)
      app.secureTextFields["Password"].typeText("FixtureOnly123!")
      if app.buttons["Done"].exists { app.buttons["Done"].tap() }
      tap(app.buttons["Login"], in: app, auth: true)
      if appeared(app.sheets["Save Password?"], timeout: 8) {
        app.sheets["Save Password?"].buttons["Not Now"].tap()
      }
    }
    for audience in ["family", "explore", "deepen"] {
      tap(app.buttons["sanctuary.learn.path." + audience], in: app)
      tap(app.buttons["Start with the basics"], in: app)
      let fixture = server.fixtures["run-" + audience] as! [String: Any]
      let prompts = fixture["questions"] as! [[String: Any]]
      let deck = (server.fixtures["cards-" + audience] as! [String: Any])["items"] as! [[String: Any]]
      let lesson = fixture["lessonId"] as! String
      func openPractice() {
        tap(app.buttons["sanctuary.learn.lesson." + lesson], in: app)
        for _ in 0..<12 {
          if app.buttons["Practice this lesson"].exists { break }
          tap(app.buttons["Keep discovering"], in: app)
        }
        tap(app.buttons["Practice this lesson"], in: app)
      }
      func finishQuestions(from start: Int) {
        for i in start..<prompts.count {
          let prompt = prompts[i]
          let card = deck.first { $0["id"] as? String == prompt["id"] as? String }!
          let options = prompt["options"] as! [String]
          let correct = options.firstIndex(of: card["answer"] as! String)!
          tap(app.buttons["sanctuary.learn.answer.\(correct)"], in: app)
          XCTAssertTrue(appeared(app.staticTexts[card["explanation"] as! String], timeout: 8))
          tap(app.buttons[i == prompts.count - 1 ? "See results" : "Continue"], in: app)
        }
      }
      openPractice()
      if audience == "family" {
        server.makeNextAnswerUncertain()
        tap(app.buttons["sanctuary.learn.answer.1"], in: app)
        tap(app.buttons["Try again"], in: app)
        XCTAssertTrue(appeared(app.staticTexts[deck[0]["explanation"] as! String], timeout: 8))
        XCTAssertEqual(Array(server.recordedAnswers.prefix(2)), [1, 1])
        back(app)
        openPractice() // The server returns the saved first answer, so practice resumes at question two.
        XCTAssertTrue(appeared(app.staticTexts[prompts[1]["prompt"] as! String], timeout: 8))
        finishQuestions(from: 1)
      } else { finishQuestions(from: 0) }
      XCTAssertTrue(appeared(app.staticTexts["Look how far you’ve come"], timeout: 8))
      capture(app, "learning-practice-complete-" + audience)
      tap(app.buttons["Return to your path"], in: app)
      if audience == "family" {
        openPractice() // A completed lesson can be started again with no inherited answers.
        XCTAssertTrue(appeared(app.staticTexts[prompts[0]["prompt"] as! String], timeout: 8))
        back(app)
        server.usePaginatedCards()
        tap(app.buttons["Flashcards"], in: app)
        tap(app.buttons["Reveal answer"], in: app)
        server.failNextCardsPage()
        tap(app.buttons["Got it"], in: app)
        tap(app.buttons["Try again"], in: app)
        XCTAssertTrue(appeared(app.staticTexts[deck[1]["prompt"] as! String], timeout: 8))
        XCTAssertEqual(server.recordedReviews.count, 1, "Page retry must not submit a second review")
        capture(app, "learning-card-page-recovery")
        back(app)
      }
      tap(app.buttons["sanctuary.learn.daily"], in: app)
      finishQuestions(from: 0)
      XCTAssertTrue(appeared(app.staticTexts["Look how far you’ve come"], timeout: 8))
      capture(app, "learning-daily-complete-" + audience)
      server.retire(audience)
      tap(app.buttons["Return to your path"], in: app)
      XCTAssertTrue(appeared(app.staticTexts["A new chapter is on its way"], timeout: 8))
      tap(app.buttons["Change path"], in: app)
    }
  }

}
