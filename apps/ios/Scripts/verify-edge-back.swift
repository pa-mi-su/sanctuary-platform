import Foundation

@main struct EdgeBackChecks {
    static func main() {
        precondition(completesLeftEdgeBack(startX: 0, horizontal: 50, vertical: 4))
        precondition(completesLeftEdgeBack(startX: 24, horizontal: 48, vertical: -20))
        precondition(!completesLeftEdgeBack(startX: 80, horizontal: 150, vertical: 0))
        precondition(!completesLeftEdgeBack(startX: 0, horizontal: 20, vertical: 0))
        precondition(!completesLeftEdgeBack(startX: 0, horizontal: 60, vertical: 100))
        precondition(!completesLeftEdgeBack(startX: 0, horizontal: -70, vertical: 0))
        print("Edge back: short inward swipes accepted; interior, vertical, tiny and reverse gestures rejected")
    }
}
