import Foundation

private final class CalendarQueryProtocol: URLProtocol, @unchecked Sendable {
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func startLoading() {
        let url = request.url!
        let date = url.path.components(separatedBy: "/").last!
        let body: Any
        if url.path.hasSuffix("/range") {
            let items = URLComponents(url: url, resolvingAgainstBaseURL: false)!.queryItems!
            body = items.map { ["date": $0.value!, "season": "ORDINARY", "primaryRank": "Fixture", "observances": []] as [String: Any] }
        } else {
            body = ["date": date, "season": "ORDINARY", "primaryRank": "Fixture", "observances": []] as [String: Any]
        }
        let data = try! JSONSerialization.data(withJSONObject: body)
        client?.urlProtocol(self, didReceive: HTTPURLResponse(url: url, statusCode: 200, httpVersion: nil, headerFields: ["Content-Type": "application/json"])!, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: data)
        client?.urlProtocolDidFinishLoading(self)
    }
    override func stopLoading() {}
}

@main struct CalendarQueryDateChecks {
    static func main() async throws {
        var cases = 0
        for zone in ["Pacific/Kiritimati", "Pacific/Auckland", "America/New_York", "America/Adak", "Europe/Warsaw", "Asia/Kolkata"] {
            let configuration = URLSessionConfiguration.ephemeral
            configuration.protocolClasses = [CalendarQueryProtocol.self]
            let session = URLSession(configuration: configuration)
            let api = SanctuaryAPIClient(baseURL: URL(string: "https://calendar-fixture.invalid")!, session: session, calendarTimeZone: { TimeZone(identifier: zone)! })
            var calendar = Calendar(identifier: .gregorian)
            calendar.timeZone = TimeZone(identifier: zone)!
            for raw in ["2026-11-28", "2026-11-29", "2026-12-24", "2026-12-25", "2027-01-01", "2027-01-10", "2027-01-11", "2026-03-08", "2026-11-01"] {
                let parts = raw.split(separator: "-").map { Int($0)! }
                let date = calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2], hour: 12))!
                let day = try await api.fetchLiturgicalDay(date: date)
                precondition(day.date == raw, "Day request shifted in \(zone): \(raw) became \(day.date)")
                let range = try await api.listLiturgicalDays(startDate: date, endDate: date)
                precondition(range.count == 2 && range.allSatisfy { $0.date == raw }, "Range request shifted in \(zone)")
                cases += 1
            }
            session.invalidateAndCancel()
        }
        print("Calendar API query dates: \(cases) civil-date/time-zone cases passed for day and range requests.")
    }
}
