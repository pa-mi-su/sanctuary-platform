/// The transport clock runs independently: readers can browse silently or rejoin at the current cue.
struct RosaryFollowMode: Equatable {
    var enabled = true

    func displayedCue(_ playhead: Int?) -> Int? { enabled ? playhead : nil }

    mutating func browse(at playhead: Int?) {
        // Looking through a prayer before pressing Play must not change the default.
        if playhead != nil { enabled = false }
    }
}
