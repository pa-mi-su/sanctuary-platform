import XCTest
import Network

/// Fixture transport lives only in XCTest. The app runs its real learning store,
/// decoder, SwiftUI screens and native Back coordinator against these HTTP DTOs.
private final class LearningFixtureServer: @unchecked Sendable {
    let listener: NWListener
    let fixtures: [String: Any]
    private let queue = DispatchQueue(label: "sanctuary.learning.ui-fixture")
    init() throws {
        fixtures = try JSONSerialization.jsonObject(with: Data(#"""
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
        guard ready.wait(timeout: .now()+5) == .success, let port = listener.port else {
            throw NSError(domain:"LearningFixture",code:1)
        }
        return port.rawValue
    }
    private func receive(_ connection: NWConnection, buffer: Data) {
        connection.receive(minimumIncompleteLength:1,maximumLength:65536) { [weak self] data,_,complete,error in
            guard let self else { return }
            var bytes=buffer; if let data {bytes.append(data)}
            if let text=String(data:bytes,encoding:.utf8),text.contains("\r\n\r\n") {
                let target=text.components(separatedBy:"\r\n").first?.components(separatedBy:" ").dropFirst().first ?? "/"
                let url=URLComponents(string:"http://fixture"+target)!
                let audience=url.queryItems?.first{$0.name=="audience"}?.value ?? "family"
                let key:String
                switch url.path {
                case "/content/learn/library":key="library-"+audience
                case "/content/learn/cards":key="cards-"+audience
                case "/content/learn/daily":key="daily-"+audience
                default:key="lesson-"+(url.path.components(separatedBy:"/").last ?? "")
                }
                let body=(try? JSONSerialization.data(withJSONObject:self.fixtures[key] ?? [:])) ?? Data("{}".utf8)
                var response=Data("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: \(body.count)\r\nConnection: close\r\n\r\n".utf8);response.append(body)
                connection.send(content:response,completion:.contentProcessed{_ in connection.cancel()})
            } else if !complete && error==nil {self.receive(connection,buffer:bytes)}
            else {connection.cancel()}
        }
    }
    func stop() {listener.cancel()}
}

final class LearningUITests: XCTestCase {
    @MainActor private func tap(_ element: XCUIElement, in app:XCUIApplication) {
        XCTAssertTrue(element.waitForExistence(timeout:8), app.debugDescription)
        // A partially visible Home card can be hittable while its center is
        // covered by the bottom navigation. Scroll the whole target into view.
        let window = app.windows.firstMatch.frame
        for _ in 0..<6 {
            let frame = element.frame
            if element.isHittable && frame.minY > window.minY && frame.maxY < window.maxY - window.height * 0.15 { break }
            if frame.midY < window.midY { app.swipeDown() } else { app.swipeUp() }
        }
        XCTAssertTrue(element.isHittable, app.debugDescription)
        element.tap()
    }
    @MainActor private func back(_ app:XCUIApplication) {
        app.coordinate(withNormalizedOffset:CGVector(dx:0.005,dy:0.5))
            .press(forDuration:0.05,thenDragTo:app.coordinate(withNormalizedOffset:CGVector(dx:0.42,dy:0.5)))
    }
    @MainActor private func capture(_ app:XCUIApplication,_ name:String) {
        let image=XCTAttachment(screenshot:app.screenshot());image.name=name;image.lifetime = .keepAlways;add(image)
    }
    @MainActor func testEveryAudienceCanReadLearnAndRevealCardsWithOneScreenBack() throws {
        continueAfterFailure=false
        let server=try LearningFixtureServer();let port=try server.start();defer{server.stop()}
        let app=XCUIApplication()
        app.launchEnvironment["SANCTUARY_API_BASE_URL"]="http://127.0.0.1:\(port)"
        app.launchArguments=["-AppleLanguages","(en)","-AppleLocale","en_US","-sanctuary.announcements","NO","-sanctuary.announcements.invitation-version","__APP_VERSION__"]
        app.launch()
        XCTAssertTrue(app.buttons["sanctuary.tab.home"].waitForExistence(timeout:8))
        app.buttons["sanctuary.tab.home"].tap()
        tap(app.buttons["sanctuary.home.learn"],in:app)
        capture(app,"learning-onboarding")
        for audience in ["family","explore","deepen"] {
            tap(app.buttons["sanctuary.learn.path."+audience],in:app)
            if audience=="family" {tap(app.buttons["Start with the basics"],in:app)}
            else {tap(app.buttons["Help me find my level"],in:app);tap(app.buttons[audience=="explore" ? "I know some foundations":"I’m ready to go deeper"],in:app)}
            let library=server.fixtures["library-"+audience] as! [String:Any]
            let item=(library["items"] as! [[String:Any]])[0]
            let id=item["id"] as! String
            tap(app.buttons["sanctuary.learn.lesson."+id],in:app)
            XCTAssertTrue(app.buttons["Practice this lesson"].waitForExistence(timeout:8))
            capture(app,"learning-reading-"+audience)
            back(app)
            tap(app.buttons["Flashcards — explore and remember"],in:app)
            tap(app.buttons["Reveal answer"],in:app)
            let cards=server.fixtures["cards-"+audience] as! [String:Any]
            let card=(cards["items"] as! [[String:Any]])[0]
            XCTAssertTrue(app.staticTexts[card["explanation"] as! String].waitForExistence(timeout:5))
            capture(app,"learning-flashcard-"+audience)
            back(app)
            tap(app.buttons["Change path or level"],in:app)
        }
        back(app)
        XCTAssertTrue(app.buttons["sanctuary.home.learn"].waitForExistence(timeout:5))
    }
}
