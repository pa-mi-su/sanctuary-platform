import Foundation

@main struct FeaturedSaintCheck {
    static func saint(_ id: String, image: URL? = URL(string: "https://example.com/saint.jpg")) -> Saint {
        Saint(id: id, slug: id, name: "Saint " + id, nameByLocale: [:], feastMonth: 1, feastDay: 1,
              imageURL: image, tags: [], patronages: [], intentions: [], feastLabelByLocale: [:],
              summaryByLocale: [:], biographyByLocale: [:], prayersByLocale: [:], sources: [])
    }
    static func main() {
        if CommandLine.arguments.count > 1 {
            let data = try! Data(contentsOf: URL(fileURLWithPath: CommandLine.arguments[1]))
            let bundled = decodeFeaturedSaintCatalog(data)
            precondition(bundled.count == 40 && selectFeaturedSaint(bundled) != nil)
            precondition(bundled.allSatisfy { !$0.displayName(locale: .es).isEmpty && $0.imageURL != nil })
            print("Bundled fallback: 40 real saints with localized names and photo references decoded")
        }
        let saints = [saint("one"), saint("two")]
        precondition(selectFeaturedSaint([]) == nil)
        precondition(selectFeaturedSaint([saint("missing", image: nil)]) == nil)
        precondition(selectFeaturedSaint([saint("missing", image: nil), saint("one")])?.id == "one")
        precondition(selectDailyFeaturedSaint(saints, today: "2026-11-30", savedDay: "2026-11-30", savedID: "one")?.id == "one")
        precondition(selectDailyFeaturedSaint(saints, today: "2026-12-01", savedDay: "2026-11-30", savedID: "one")?.id == "two")
        precondition(selectDailyFeaturedSaint([saint("one")], today: "2026-12-01", savedDay: "2026-11-30", savedID: "one")?.id == "one")
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/New_York")!
        let spring = calendar.date(from: DateComponents(year: 2026, month: 3, day: 8))!
        let fall = calendar.date(from: DateComponents(year: 2026, month: 11, day: 1))!
        precondition(nextFeaturedSaintMidnight(after: spring, calendar: calendar).timeIntervalSince(spring) == 23 * 3600)
        precondition(nextFeaturedSaintMidnight(after: fall, calendar: calendar).timeIntervalSince(fall) == 25 * 3600)
        let utc = ISO8601DateFormatter().date(from: "2026-12-01T02:00:00Z")!
        precondition(featuredSaintDay(utc, calendar: calendar) == "2026-11-30")
        print("Featured saint: photo eligibility, empty catalog, persisted daily choice, rollover, local date, and 23/25-hour DST days passed")
    }
}
