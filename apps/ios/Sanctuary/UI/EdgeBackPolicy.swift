import Foundation

/// A short intentional inward swipe, never a carousel swipe or vertical scroll.
func completesLeftEdgeBack(startX: Double, horizontal: Double, vertical: Double) -> Bool {
    startX >= 0 && startX <= 24 && horizontal >= 48 && abs(vertical) <= horizontal * 0.5
}
