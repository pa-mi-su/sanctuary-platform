/// The transport clock runs independently: readers can browse silently or rejoin at the current cue.
struct RosaryFollowMode: Equatable {
    var enabled = true

    func displayedCue(_ playhead: Int?) -> Int? { enabled ? playhead : nil }
}
