import Foundation

enum ContentLocale: String, Codable, CaseIterable, Sendable {
    case en
    case es
    case pl
}

struct LocalizedText: Codable, Hashable, Sendable {
    let locale: ContentLocale
    let value: String
}

struct Saint: Codable, Identifiable, Hashable, Sendable {
    let id: String
    let slug: String
    let name: String
    let nameByLocale: [ContentLocale: String]
    let feastMonth: Int
    let feastDay: Int
    let imageURL: URL?
    let tags: [String]
    let patronages: [String]
    let intentions: [String]
    let feastLabelByLocale: [ContentLocale: String]
    let summaryByLocale: [ContentLocale: String]
    let biographyByLocale: [ContentLocale: String]
    let prayersByLocale: [ContentLocale: [String]]
    let sources: [String]
    var observanceNoteByLocale: [ContentLocale: String]? = nil

    func displayName(locale: ContentLocale) -> String {
        let localized = nameByLocale[locale] ?? nameByLocale[.en] ?? name
        return localized.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

struct NovenaDay: Codable, Hashable, Sendable {
    let dayNumber: Int
    let titleByLocale: [ContentLocale: String]
    let scriptureByLocale: [ContentLocale: String]
    let prayerByLocale: [ContentLocale: String]
    let reflectionByLocale: [ContentLocale: String]
    let bodyByLocale: [ContentLocale: String]
}

struct Novena: Codable, Identifiable, Hashable, Sendable {
    let id: String
    let slug: String
    let titleByLocale: [ContentLocale: String]
    let descriptionByLocale: [ContentLocale: String]
    let durationDays: Int
    let tags: [String]
    let intentions: [String]
    let imageURL: URL?
    let days: [NovenaDay]
}

struct NovenaCalendarDay: Hashable, Sendable {
    let date: Date
    let novenas: [Novena]
    let startingNovena: Novena?
}

struct SearchTerm: Identifiable, Codable, Hashable, Sendable {
    let key: String
    let label: String
    let resultCount: Int
    let resultLabels: [String]?
    let imageURLs: [URL]

    var id: String { key }
}

struct NovenaServingWindowInfo: Hashable, Sendable {
    let novenaID: String
    let startDate: Date
    let endDate: Date
    let feastDate: Date
}

struct RosarySection: Codable, Hashable, Sendable {
    let title: String
    let start, end: Int
    func text(in body: String) -> String {
        let raw = body as NSString
        guard start >= 0, end >= start, end <= raw.length else { return "" }
        return raw.substring(with: NSRange(location: start, length: end-start)).trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

struct RosaryNarration: Codable, Hashable, Sendable {
    struct Cue: Codable, Hashable, Sendable { let startMs: Int; let text, heading, bead: String }
    struct Line: Codable, Hashable, Sendable { let start, end: Int; let cue, section: Int?; let title: String? }
    let audioUrl: URL
    let language: String
    let cues: [Cue]
    var lines: [Line]? = nil
}

struct Prayer: Codable, Identifiable, Hashable, Sendable {
    var narration: RosaryNarration? = nil
    var readingSections: [RosarySection]? = nil
    let id: String
    let slug: String
    let category: String
    let titleByLocale: [ContentLocale: String]
    let bodyByLocale: [ContentLocale: String]
    let alternateTitleByLocale: [ContentLocale: String]
    let noteByLocale: [ContentLocale: String]
    let imageURL: URL?
    let sourceTitle: String?
    let sourceType: String?
    let tags: [String]

    init(
        id: String,
        slug: String,
        category: String,
        titleByLocale: [ContentLocale: String],
        bodyByLocale: [ContentLocale: String],
        narration: RosaryNarration? = nil,
        readingSections: [RosarySection]? = nil,
        alternateTitleByLocale: [ContentLocale: String] = [:],
        noteByLocale: [ContentLocale: String] = [:],
        imageURL: URL? = nil,
        sourceTitle: String? = nil,
        sourceType: String? = nil,
        tags: [String]
    ) {
        self.id = id
        self.slug = slug
        self.category = category
        self.titleByLocale = titleByLocale
        self.bodyByLocale = bodyByLocale
        self.narration = narration
        self.readingSections = readingSections
        self.alternateTitleByLocale = alternateTitleByLocale
        self.noteByLocale = noteByLocale
        self.imageURL = imageURL
        self.sourceTitle = sourceTitle
        self.sourceType = sourceType
        self.tags = tags
    }
}

enum LiturgicalSeason: String, Codable, CaseIterable, Sendable {
    case advent
    case christmas
    case lent
    case easter
    case ordinary
}

struct LiturgicalDay: Codable, Hashable, Sendable {
    let date: Date
    let season: LiturgicalSeason
    let rank: String
    let observances: [String]
    let readingURL: URL?
    var rosaryPrayerSlug: String? = nil
}

enum FavoriteItemType: String, Codable, CaseIterable, Sendable {
    case saint
    case novena
    case prayer
}

struct UserFavorite: Codable, Hashable, Sendable {
    let userID: String
    let itemType: FavoriteItemType
    let itemID: String
    let createdAt: Date
}

enum CommitmentStatus: String, Codable, CaseIterable, Sendable {
    case active
    case paused
    case completed
}

struct ReminderConfig: Codable, Hashable, Sendable {
    let enabled: Bool
    let morningHour: Int?
    let eveningHour: Int?
    let timeZoneID: String
}

struct UserNovenaCommitment: Codable, Hashable, Sendable {
    let userID: String
    let novenaID: String
    let startedAt: Date
    let currentDay: Int
    let completedDays: [Int]
    let reminder: ReminderConfig
    let status: CommitmentStatus
    let updatedAt: Date
}
