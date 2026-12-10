import Foundation

struct SleepStory: Codable, Identifiable {
    let id: String
    let slug: String
    let title: String
    let imageUrl: String
    let audioUrl: String
    var description: String? = nil
    var transcript: String? = nil
    var availability: String? = nil
    var kind: String? = nil
    var scriptureReference: String? = nil
    var bibleTranslation: String? = nil
    var transcriptLanguage: String? = nil

    var isPlayable: Bool {
        let validMedia = [imageUrl, audioUrl].allSatisfy {
            guard let url = URL(string: $0) else { return false }
            return url.scheme == "https" && !(url.host ?? "").isEmpty
        }
        guard validMedia, kind == nil || kind == "story" || kind == "scripture" else { return false }
        return kind != "scripture" || (!(scriptureReference ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !(bibleTranslation ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
    }
}
