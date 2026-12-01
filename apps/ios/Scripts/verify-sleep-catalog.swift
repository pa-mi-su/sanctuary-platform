import Foundation

@main struct VerifySleepCatalog {
    static func main() throws {
        let decoder = JSONDecoder()
        let old = try decoder.decode(SleepStory.self, from: Data(#"{"id":"one","slug":"one","title":"One","imageUrl":"https://example.org/cover.jpg","audioUrl":"https://example.org/audio.mp3"}"#.utf8))
        precondition(old.kind == nil && old.isPlayable, "Existing story responses remain compatible")
        var scripture = old
        scripture.kind = "scripture"
        precondition(!scripture.isPlayable)
        scripture.scriptureReference = "Psalm 23"
        precondition(!scripture.isPlayable)
        scripture.bibleTranslation = "Approved test translation"
        precondition(scripture.isPlayable)
        let decoded = try decoder.decode(SleepStory.self, from: JSONEncoder().encode(scripture))
        precondition(decoded.kind == "scripture" && decoded.bibleTranslation == scripture.bibleTranslation)
        let placeholder = SleepStory(id: "placeholder", slug: "", title: "Coming soon", imageUrl: "", audioUrl: "")
        precondition(!placeholder.isPlayable)
        print("Sleep catalog: old responses, Scripture metadata round trip, publication readiness, and non-playable placeholders passed")
    }
}
