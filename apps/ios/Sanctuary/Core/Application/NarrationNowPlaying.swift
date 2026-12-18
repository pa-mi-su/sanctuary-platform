import AVFoundation
import MediaPlayer

/// Let iOS derive elapsed time and rate from the actual player, including while the UI sleeps.
@MainActor
final class NarrationNowPlaying {
    private let session: MPNowPlayingSession
    private var handlers: [(MPRemoteCommand, Any)] = []
    private var closed = false

    init(player: AVPlayer, title: String, play: @escaping @MainActor () -> Void,
         pause: @escaping @MainActor () -> Void) {
        player.currentItem?.nowPlayingInfo = [MPMediaItemPropertyTitle: title]
        session = MPNowPlayingSession(players: [player])
        session.automaticallyPublishesNowPlayingInfo = true
        let commands = session.remoteCommandCenter
        func install(_ command: MPRemoteCommand, _ action: @escaping @MainActor () -> Void) {
            let target = command.addTarget { [weak self] _ in
                Task { @MainActor [weak self] in
                    guard self?.closed == false else { return }
                    action()
                }
                return .success
            }
            handlers.append((command, target))
        }
        install(commands.playCommand, play)
        install(commands.pauseCommand, pause)
        install(commands.togglePlayPauseCommand) { player.timeControlStatus == .paused ? play() : pause() }
        session.becomeActiveIfPossible(completion: nil)
    }

    func close() {
        closed = true
        for (command, target) in handlers { command.removeTarget(target) }
        handlers.removeAll()
        session.automaticallyPublishesNowPlayingInfo = false
        session.nowPlayingInfoCenter.nowPlayingInfo = nil
    }
}
