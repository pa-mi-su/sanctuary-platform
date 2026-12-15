@main struct RosaryFollowCheck {
    static func main() {
        var mode = RosaryFollowMode()
        precondition(mode.enabled, "Browsing before playback must preserve the default")
        precondition(mode.displayedCue(nil) == nil, "Idle playback has no highlighted phrase")
        precondition(mode.displayedCue(0) == 0, "The first cue is valid")
        precondition(mode.displayedCue(19) == 19 && mode.enabled, "Following a seek must not change the mode")
        mode.enabled = false
        precondition(!mode.enabled && mode.displayedCue(1) == nil, "Manual mode must not move or highlight the reader")
        mode.enabled = true
        precondition(mode.displayedCue(19) == 19, "Rejoining uses the current cue, not the cue where browsing began")
        mode.enabled = false
        precondition(mode.displayedCue(3) == nil, "Seeking must not turn Follow back on")
        precondition(RosaryFollowMode().enabled, "A new recording must default to Follow on")
        print("Rosary follow-mode checks passed")
    }
}
