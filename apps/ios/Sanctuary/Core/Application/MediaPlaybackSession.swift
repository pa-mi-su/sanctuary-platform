import AVFoundation

/// Acquire media audio only after Play, and return it when playback stops.
struct MediaPlaybackSession {
    private(set) var isActive = false

    mutating func activate() throws {
        let session = AVAudioSession.sharedInstance()
        try session.setCategory(.playback, mode: .spokenAudio)
        try session.setActive(true)
        isActive = true
    }

    mutating func deactivate() {
        guard isActive else { return }
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        isActive = false
    }
}

extension AVPlayer {
    /// Keep the current media position and never start a paused narration just to change speed.
    func setStorySpeed(_ speed: Float, playing: Bool) {
        defaultRate = speed
        if playing { play() }
    }
}
