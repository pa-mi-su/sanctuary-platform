// Simulator harness: compile with MediaPlaybackSession.swift and NarrationNowPlaying.swift.
// Background the app while it plays the silent fixture, then foreground it. The result
// in Documents reports the actual AVPlayer position change, not timer ticks.
import AVFoundation
import UIKit

@main
final class BackgroundAudioAudit: UIResponder, UIApplicationDelegate {
    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession,
                     options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let config = UISceneConfiguration(name: nil, sessionRole: session.role)
        config.delegateClass = NarrationAuditScene.self
        return config
    }
}

final class NarrationAuditScene: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    private var player: AVPlayer?
    private var nowPlaying: NarrationNowPlaying?
    private var audio = MediaPlaybackSession()
    private var backgroundPosition: Double?
    private var speedChecksPassed = false

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.rootViewController = UIViewController()
        window.makeKeyAndVisible()
        self.window = window
        do {
            let url = FileManager.default.temporaryDirectory.appendingPathComponent("silence.caf")
            let format = AVAudioFormat(standardFormatWithSampleRate: 8000, channels: 1)!
            let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: 8000)!
            buffer.frameLength = 8000
            buffer.floatChannelData![0].update(repeating: 0, count: 8000)
            do {
                let file = try AVAudioFile(forWriting: url, settings: format.settings)
                for _ in 0..<120 { try file.write(from: buffer) }
            }
            try audio.activate()
            let p = AVPlayer(url: url)
            player = p
            nowPlaying = NarrationNowPlaying(player: p, title: "Silent narration audit", play: { p.play() }, pause: { p.pause() })
            p.setStorySpeed(0.75, playing: false)
            let stayedPaused = p.rate == 0
            p.play()
            let startedSlow = p.rate == 0.75
            p.setStorySpeed(1.5, playing: true)
            let changedWhilePlaying = p.rate == 1.5
            p.pause()
            let pausedAt = p.currentTime().seconds
            p.setStorySpeed(2, playing: false)
            let noSeekOrAutoplay = p.rate == 0 && abs(p.currentTime().seconds - pausedAt) < 0.1
            p.play()
            speedChecksPassed = stayedPaused && startedSlow && changedWhilePlaying && noSeekOrAutoplay && p.rate == 2
        } catch { report(["error": error.localizedDescription]) }
    }
    func sceneDidEnterBackground(_ scene: UIScene) {
        backgroundPosition = player?.currentTime().seconds
    }
    func sceneDidBecomeActive(_ scene: UIScene) {
        guard let start = backgroundPosition, let player else { return }
        let elapsed = player.currentTime().seconds - start
        report(["passed": speedChecksPassed && elapsed > 2 && player.rate == 2,
                "advanceSeconds": elapsed, "speed": player.rate, "speedChecksPassed": speedChecksPassed])
        player.pause()
        nowPlaying?.close()
        audio.deactivate()
    }
    private func report(_ result: [String: Any]) {
        let url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("background-test.json")
        try? JSONSerialization.data(withJSONObject: result).write(to: url)
    }
}
