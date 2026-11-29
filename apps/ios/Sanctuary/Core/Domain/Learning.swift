import Foundation

struct LearningProfile: Codable {
  var audience: String?
  var level: Int?
}
struct LearningSource: Codable, Hashable {
  let title: String
  let url: String
}
struct LearningSummary: Decodable, Identifiable {
  let id: String
  let slug: String
  let title: String
  let summary: String
  let audience: String
  let unitKey: String
  let unitTitle: String
  let position: Int
  let level: Int
  let completed: Bool
}
struct LearningPrompt: Decodable, Identifiable {
  let id: String
  let prompt: String
  let options: [String]
}
struct LearningFeedback: Decodable {
  let questionId: String
  let selected: Int
  let correctOption: Int
  let correct: Bool
  let explanation: String
  let sources: [LearningSource]
}
struct LearningLesson: Decodable {
  let id: String
  let title: String
  let reading: String
  let sources: [LearningSource]
  let questions: [LearningPrompt]
}
struct LearningRun: Decodable {
  let id: String
  let mode: String
  let lessonId: String?
  let day: String?
  let questions: [LearningPrompt]
  let answers: [LearningFeedback]
  let score: Int
  let completed: Bool
}
struct LearningCard: Decodable, Identifiable {
  let id: String
  let prompt: String
  let answer: String
  let explanation: String
  let sources: [LearningSource]
}
struct LearningPage<T: Decodable>: Decodable {
  let items: [T]
  let nextCursor: String?
}
struct LearningDaily: Decodable {
  let day: String
  let resetsAt: String
  let questions: [LearningPrompt]
}
struct LearningStart: Encodable {
  let requestId: String
  let lessonId: String?
  let daily: Bool
  let audience: String
}
struct LearningReview: Encodable {
  let eventId: String
  let questionId: String
  let remembered: Bool
}
struct LearningAnswer: Encodable { let selected: Int }
struct LearningReviewState: Decodable {
  let questionId: String
  let stage: Int
  let dueAt: String
}

struct LearningReadingUpdate: Encodable {
  let lessonId: String
  let step: Int
}
struct LearningReadingProgress: Decodable {
  let lessonId: String
  let highestStep: Int
  let totalSteps: Int
  let lastViewedAt: String
}
