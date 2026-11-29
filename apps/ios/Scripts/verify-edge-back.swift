import Foundation

@main struct EdgeBackChecks {
    static func main() {
        let cases: [(CGFloat, CGFloat, CGFloat, Bool)] = [
            (48, 0, 0, true), (20, 2, 650, true), (11, 0, 900, false),
            (47, 0, 0, false), (-100, 0, 900, false), (0, 100, 0, false),
            (50, 100, 0, false), (60, 60, 0, false), (100, -20, 0, true)
        ]
        for (horizontal, vertical, velocity, expected) in cases {
            precondition(shouldCompleteEdgeBack(horizontal: horizontal, vertical: vertical, velocity: velocity) == expected)
        }
        print("Left-edge back: 9 distance/velocity/direction checks passed.")
    }
}
