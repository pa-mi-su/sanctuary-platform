import Foundation

struct SleepStory: Codable, Identifiable {
    let id: String
    let slug: String
    let title: String
    let imageUrl: String
    let audioUrl: String
}
