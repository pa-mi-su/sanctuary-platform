import SwiftUI
import UIKit

struct FloatingBackButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: "arrow.left")
                .font(.system(size: 20, weight: .bold))
                .foregroundStyle(AppTheme.cardText)
                .frame(width: 52, height: 52)
                .background(AppTheme.cardBackgroundSoft)
                .overlay(Circle().stroke(AppTheme.cardText.opacity(0.12), lineWidth: 1))
                .clipShape(Circle())
                .shadow(color: .black.opacity(0.08), radius: 8, x: 0, y: 4)
        }
        .buttonStyle(.plain)
        .contentShape(Circle())
    }
}

extension View {
    func leftEdgeSwipeBack(enabled: Bool = true, _ action: @escaping () -> Void) -> some View {
        modifier(LeftEdgeBackModifier(enabled: enabled, action: action))
    }
}

private struct BackDepthKey: EnvironmentKey { static let defaultValue = 0 }
private extension EnvironmentValues {
    var backDepth: Int {
        get { self[BackDepthKey.self] }
        set { self[BackDepthKey.self] = newValue }
    }
}

private struct LeftEdgeBackModifier: ViewModifier {
    @Environment(\.backDepth) private var depth
    let enabled: Bool
    let action: () -> Void
    func body(content: Content) -> some View {
        content
            .environment(\.backDepth, depth + 1)
            .background(EdgeBackRegistration(depth: depth, enabled: enabled, action: action))
    }
}

private struct EdgeBackRegistration: UIViewRepresentable {
    let depth: Int
    let enabled: Bool
    let action: () -> Void
    func makeUIView(context: Context) -> EdgeBackHost { EdgeBackHost() }
    func updateUIView(_ view: EdgeBackHost, context: Context) {
        view.depth = depth
        view.enabled = enabled
        view.action = action
    }
}

/// Hosts register actions, never a touch-catching overlay. One native edge
/// recognizer per window prevents a child and its parent both navigating back.
private final class EdgeBackHost: UIView {
    var depth = 0
    var enabled = true
    var action: (() -> Void)?
    var order = 0
    private weak var owner: EdgeBackWindow?
    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        accessibilityElementsHidden = true
    }
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }
    override func didMoveToWindow() {
        super.didMoveToWindow()
        owner?.remove(self)
        owner = nil
        if let window {
            let coordinator = EdgeBackWindow.forWindow(window)
            owner = coordinator
            coordinator.add(self)
        }
    }
}

private final class EdgeBackWindow: NSObject, UIGestureRecognizerDelegate {
    private static let windows = NSMapTable<UIWindow, EdgeBackWindow>.weakToStrongObjects()
    static func forWindow(_ window: UIWindow) -> EdgeBackWindow {
        if let existing = windows.object(forKey: window) { return existing }
        let owner = EdgeBackWindow(window: window)
        windows.setObject(owner, forKey: window)
        return owner
    }
    private weak var window: UIWindow?
    private let hosts = NSHashTable<EdgeBackHost>.weakObjects()
    private weak var pending: EdgeBackHost?
    private var order = 0
    private var keyboardVisible = false
    private var startedWithKeyboard = false
    private lazy var pan: UIScreenEdgePanGestureRecognizer = {
        let pan = UIScreenEdgePanGestureRecognizer(target: self, action: #selector(handle(_:)))
        pan.edges = .left
        pan.cancelsTouchesInView = false
        pan.delegate = self
        return pan
    }()
    init(window: UIWindow) {
        self.window = window
        super.init()
        window.addGestureRecognizer(pan)
        NotificationCenter.default.addObserver(self, selector: #selector(keyboardFrameChanged(_:)),
            name: UIResponder.keyboardWillChangeFrameNotification, object: nil)
        NotificationCenter.default.addObserver(self, selector: #selector(keyboardHidden),
            name: UIResponder.keyboardWillHideNotification, object: nil)
    }
    deinit { NotificationCenter.default.removeObserver(self) }
    @objc private func keyboardFrameChanged(_ notification: Notification) {
        guard let window,
              notification.userInfo?[UIResponder.keyboardIsLocalUserInfoKey] as? Bool != false,
              let frame = notification.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? CGRect else { return }
        keyboardVisible = KeyboardNavigationPolicy.coversBottom(windowBounds: window.bounds,
            safeAreaBottom: window.safeAreaInsets.bottom,
            keyboardFrame: window.screen.coordinateSpace.convert(frame, to: window))
    }
    @objc private func keyboardHidden() { keyboardVisible = false }
    func add(_ host: EdgeBackHost) { order += 1; host.order = order; hosts.add(host) }
    func remove(_ host: EdgeBackHost) { hosts.remove(host); if pending === host { pending = nil } }
    private func foreground(_ controller: UIViewController?) -> UIViewController? {
        guard let controller else { return nil }
        if let presented = controller.presentedViewController, !presented.isBeingDismissed { return foreground(presented) }
        if let nav = controller as? UINavigationController { return foreground(nav.visibleViewController) }
        if let tabs = controller as? UITabBarController { return foreground(tabs.selectedViewController) }
        return controller
    }
    private func activeHost() -> EdgeBackHost? {
        guard let window, let top = foreground(window.rootViewController) else { return nil }
        return hosts.allObjects.filter { host in
            guard host.enabled, host.window === window, host.isDescendant(of: top.view),
                  !host.bounds.isEmpty, host.convert(host.bounds, to: window).intersects(window.bounds) else { return false }
            var ancestor: UIView? = host
            while let view = ancestor {
                if view.isHidden || view.alpha < 0.01 { return false }
                ancestor = view.superview
            }
            return true
        }.max { lhs, rhs in lhs.depth == rhs.depth ? lhs.order < rhs.order : lhs.depth < rhs.depth }
    }
    func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard let host = activeHost(), let window else { return false }
        let velocity = pan.velocity(in: window)
        guard velocity.x >= 0, abs(velocity.x) >= abs(velocity.y) else { return false }
        pending = host
        startedWithKeyboard = keyboardVisible
        return true
    }
    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                           shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool {
        // Native navigation's own edge-pop must not also pop a second screen.
        !(other is UIScreenEdgePanGestureRecognizer)
    }
    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                           shouldBeRequiredToFailBy other: UIGestureRecognizer) -> Bool {
        other is UIScreenEdgePanGestureRecognizer
    }
    @objc private func handle(_ recognizer: UIScreenEdgePanGestureRecognizer) {
        guard let window else { return }
        switch recognizer.state {
        case .ended:
            let host = pending
            pending = nil
            let translation = recognizer.translation(in: window)
            let velocity = recognizer.velocity(in: window)
            guard let host, host.enabled, host.window === window,
                  shouldCompleteEdgeBack(horizontal: translation.x, vertical: translation.y, velocity: velocity.x) else { return }
            // Scrolling may dismiss the keyboard during the pan; capture its
            // initial state so the same swipe cannot also leave the form.
            if startedWithKeyboard || keyboardVisible {
                window.endEditing(true)
            } else {
                host.action?()
            }
        case .cancelled, .failed: pending = nil
        default: break
        }
    }
}
