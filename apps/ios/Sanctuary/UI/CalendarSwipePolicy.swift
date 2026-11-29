import Foundation

enum CalendarSwipeDirection {
    case previous, next, none
}

func calendarSwipeDirection(horizontal: CGFloat, vertical: CGFloat) -> CalendarSwipeDirection {
    guard abs(horizontal) > abs(vertical) else { return .none }
    if horizontal < -48 { return .next }
    if horizontal > 48 { return .previous }
    return .none
}
