import SwiftUI
import UIKit

/// A directional native pan cancels button taps only after a horizontal swipe
/// begins. Vertical pans remain owned by the calendar's scroll view.
struct CalendarSwipeGesture: UIViewRepresentable {
    let onPrevious: () -> Void
    let onNext: () -> Void

    func makeUIView(context: Context) -> CalendarSwipeHost { CalendarSwipeHost() }
    static func dismantleUIView(_ view: CalendarSwipeHost, coordinator: ()) { view.detach() }
    func updateUIView(_ view: CalendarSwipeHost, context: Context) {
        view.onPrevious = onPrevious
        view.onNext = onNext
    }
}

final class CalendarSwipeHost: UIView, UIGestureRecognizerDelegate {
    var onPrevious: (() -> Void)?
    var onNext: (() -> Void)?
    private weak var attachedWindow: UIWindow?
    private lazy var pan = UIPanGestureRecognizer(target: self, action: #selector(handle(_:)))

    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        accessibilityElementsHidden = true
        pan.delegate = self
        pan.cancelsTouchesInView = true
        pan.maximumNumberOfTouches = 1
    }
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }
    override func didMoveToWindow() {
        super.didMoveToWindow()
        attachedWindow?.removeGestureRecognizer(pan)
        attachedWindow = window
        window?.addGestureRecognizer(pan)
    }
    func detach() {
        attachedWindow?.removeGestureRecognizer(pan)
        attachedWindow = nil
    }
    private func foreground(_ controller: UIViewController?) -> UIViewController? {
        guard let controller else { return nil }
        if let presented = controller.presentedViewController { return foreground(presented) }
        if let nav = controller as? UINavigationController { return foreground(nav.visibleViewController) }
        if let tabs = controller as? UITabBarController { return foreground(tabs.selectedViewController) }
        return controller
    }
    override func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard let window, let top = foreground(window.rootViewController),
              isDescendant(of: top.view), !bounds.isEmpty,
              convert(bounds, to: window).contains(pan.location(in: window)) else { return false }
        var ancestor: UIView? = self
        while let view = ancestor {
            if view.isHidden || view.alpha < 0.01 { return false }
            ancestor = view.superview
        }
        let velocity = pan.velocity(in: window)
        return abs(velocity.x) > abs(velocity.y) * 1.25
    }
    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                           shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool {
        other is UIPanGestureRecognizer && !(other is UIScreenEdgePanGestureRecognizer)
    }
    @objc private func handle(_ recognizer: UIPanGestureRecognizer) {
        guard recognizer.state == .ended, let window else { return }
        let translation = recognizer.translation(in: window)
        switch calendarSwipeDirection(horizontal: translation.x, vertical: translation.y) {
        case .previous: onPrevious?()
        case .next: onNext?()
        case .none: break
        }
    }
}
