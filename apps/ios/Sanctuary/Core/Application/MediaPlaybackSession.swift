import AVFAudio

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
