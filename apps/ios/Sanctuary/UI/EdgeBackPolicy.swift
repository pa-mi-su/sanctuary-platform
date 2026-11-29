import Foundation

func shouldCompleteEdgeBack(horizontal: CGFloat, vertical: CGFloat, velocity: CGFloat) -> Bool {
    guard horizontal > 0, horizontal > abs(vertical) * 1.25 else { return false }
    return horizontal >= 48 || (horizontal >= 12 && velocity >= 500)
}
