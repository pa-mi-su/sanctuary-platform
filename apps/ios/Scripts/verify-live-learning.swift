// Opt-in DEV check using only a caller-created disposable learner.
import Foundation

@main struct LiveLearningCheck {
  struct Credentials: Decodable { let email: String; let password: String }
  static func main() async throws {
    let credentials = try JSONDecoder().decode(Credentials.self, from: Data(contentsOf: URL(fileURLWithPath: CommandLine.arguments[1])))
    precondition(credentials.email.hasPrefix("learning-browser-") && credentials.email.hasSuffix("@example.invalid"))
    let api = SanctuaryAPIClient(baseURL: URL(string: "https://dev-api.mydailysanctuary.com")!)
    let auth = try await api.login(APIAuthLoginRequest(email: credentials.email, password: credentials.password))
    _ = try await api.me(token: auth.idToken)
    for audience in ["family", "explore", "deepen"] {
      let library: LearningPage<LearningSummary> = try await api.learningGet(path: "me/learn/library?audience=\(audience)", token: auth.idToken)
      precondition(library.items.contains { $0.completed }, "Web practice completion missing from native client")
      let lesson: LearningLesson = try await api.learningGet(path: "content/learn/lessons/\(library.items[0].id)", token: auth.idToken)
      precondition(lesson.questions.count == 5)
      let daily: LearningDaily = try await api.learningGet(path: "content/learn/daily?audience=\(audience)", token: auth.idToken)
      precondition(daily.questions.count == 5)
      let run: LearningRun = try await api.learningSend(path: "me/learn/runs", body: LearningStart(requestId: UUID().uuidString, lessonId: nil, daily: true, audience: audience), token: auth.idToken)
      precondition(run.completed && run.answers.count == 5, "Web daily completion missing from native client")
      let cards: LearningPage<LearningCard> = try await api.learningGet(path: "content/learn/cards?audience=\(audience)", token: auth.idToken)
      precondition(!cards.items.isEmpty)
      let review: LearningReviewState = try await api.learningSend(path: "me/learn/review", body: LearningReview(eventId: UUID().uuidString, questionId: cards.items[0].id, remembered: true), token: auth.idToken)
      precondition(review.questionId == cards.items[0].id)
    }
    print("Live iOS production API client: three web-completed lessons/dailies, native card decoding and review writes passed.")
  }
}
