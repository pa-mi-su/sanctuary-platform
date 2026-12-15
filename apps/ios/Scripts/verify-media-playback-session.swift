// Simulator app entry point: compile with MediaPlaybackSession.swift and a
// scene-enabled Info.plist. The result is written to Documents for inspection.
import UIKit
import AVFAudio

@main
final class MediaSessionAuditApp: UIResponder, UIApplicationDelegate {
    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession,
                     options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(name: "Audio audit", sessionRole: session.role)
        configuration.delegateClass = MediaSessionAuditScene.self
        return configuration
    }
}

final class MediaSessionAuditScene: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.rootViewController = UIViewController()
        window.rootViewController?.view.backgroundColor = .black
        window.makeKeyAndVisible()
        self.window = window
        var playback = MediaPlaybackSession()
        var result: [String: Any]
        do {
            precondition(!playback.isActive)
            try playback.activate()
            precondition(playback.isActive)
            let audio = AVAudioSession.sharedInstance()
            precondition(audio.category == .playback, "Must play independently of the ringer's Silent Mode")
            precondition(audio.mode == .spokenAudio)
            result = ["passed": true, "category": audio.category.rawValue, "mode": audio.mode.rawValue]
            playback.deactivate()
            precondition(!playback.isActive)
            playback.deactivate()
        } catch {
            playback.deactivate()
            result = ["passed": false, "error": error.localizedDescription]
        }
        let path = URL(fileURLWithPath: NSHomeDirectory()).appendingPathComponent("Documents/media-session-result.json")
        try! JSONSerialization.data(withJSONObject: result, options: .prettyPrinted).write(to: path)
    }
}
