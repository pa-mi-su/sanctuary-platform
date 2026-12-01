import Foundation

func selectFeaturedSaint(_ saints: [Saint], currentID: String? = nil, excludingID: String? = nil) -> Saint? {
    var seen = Set<String>()
    let eligible = saints.filter {
        !$0.id.isEmpty && !$0.slug.isEmpty && !$0.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && ["https", "http"].contains($0.imageURL?.scheme ?? "") && seen.insert($0.id).inserted
    }
    if let current = eligible.first(where: { $0.id == currentID }) { return current }
    let fresh = eligible.filter { $0.id != excludingID }
    return (fresh.isEmpty ? eligible : fresh).randomElement()
}

func featuredSaintDay(_ date: Date, calendar: Calendar = .autoupdatingCurrent) -> String {
    let parts = calendar.dateComponents([.year, .month, .day], from: date)
    return String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
}

func selectDailyFeaturedSaint(_ saints: [Saint], today: String, savedDay: String?, savedID: String?) -> Saint? {
    selectFeaturedSaint(saints, currentID: savedDay == today ? savedID : nil,
                        excludingID: savedDay == today ? nil : savedID)
}

func nextFeaturedSaintMidnight(after date: Date, calendar: Calendar = .autoupdatingCurrent) -> Date {
    calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: date))
        ?? date.addingTimeInterval(86_400)
}
