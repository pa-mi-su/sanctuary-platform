import Foundation

@main struct CalendarSwipeChecks {
    static func main() {
        let cases: [(CGFloat, CGFloat, CalendarSwipeDirection)] = [
            (-100, 0, .next), (100, 0, .previous),
            (-49, 20, .next), (49, -20, .previous),
            (-48, 0, .none), (48, 0, .none), (10, 0, .none),
            (0, 200, .none), (50, 200, .none), (100, 100, .none)
        ]
        for (horizontal, vertical, expected) in cases {
            precondition(calendarSwipeDirection(horizontal: horizontal, vertical: vertical) == expected)
        }
        print("Calendar swipe direction: 10 horizontal/vertical/threshold checks passed.")
    }
}
