import Combine
import Foundation

// Stand-ins expose only the account and transport boundaries. The store and its
// production learning DTOs are compiled unchanged by verify-learning-recovery.sh.
struct RecoveryAccountProfile { let userID: String }
@MainActor final class AccountSessionStore {
  var profile: RecoveryAccountProfile? = RecoveryAccountProfile(userID: "owner")
  var isAuthenticated: Bool { profile != nil }
  func authorizationToken() async -> String? { "fixture-token" }
  func refreshAuthorizationTokenAfterRejection() async -> String? { nil }
}
enum SanctuaryAPIError: Error {
  case missingAccessToken
  case serverStatus(Int, String)
}
actor SanctuaryAPIClient {
  var failPage = false
  var failAnswer = false
  var failDeck = false
  var reviewWrites = 0
  var selectedAnswers: [Int] = []
  func failures(page: Bool = false, answer: Bool = false, deck: Bool = false) {
    failPage = page; failAnswer = answer; failDeck = deck
  }
  private func decode<T: Decodable>(_ text: String) throws -> T {
    try JSONDecoder().decode(T.self, from: Data(text.utf8))
  }
  private var runJSON: String {
    #"{"id":"run","mode":"lesson","lessonId":"lesson","day":null,"questions":[{"id":"q","prompt":"Question","options":["A","B"]}],"answers":[],"score":0,"completed":false}"#
  }
  func learningGet<Response: Decodable>(path: String, token: String?) async throws -> Response {
    if path == "me/learn/profile" { return try decode(#"{"audience":"family","level":1}"#) }
    if path.hasPrefix("me/learn/library") { return try decode(#"{"items":[],"nextCursor":null}"#) }
    if path.hasPrefix("content/learn/daily") {
      return try decode(#"{"day":"2026-11-29","resetsAt":"2026-11-30T00:00:00Z","questions":[]}"#)
    }
    if path.hasPrefix("content/learn/cards") {
      if failDeck { failDeck = false; throw SanctuaryAPIError.serverStatus(503, "Offline") }
      if path.contains("after=") {
        if failPage { failPage = false; throw SanctuaryAPIError.serverStatus(503, "Offline") }
        return try decode(#"{"items":[],"nextCursor":null}"#)
      }
      return try decode(#"{"items":[{"id":"q","prompt":"Question","answer":"A","explanation":"Explanation","sources":[]}],"nextCursor":"next"}"#)
    }
    throw SanctuaryAPIError.serverStatus(404, path)
  }
  func learningSend<Response: Decodable, Body: Encodable>(path: String, method: String = "POST", body: Body, token: String) async throws -> Response {
    if path == "me/learn/runs" { return try decode(runJSON) }
    if path.contains("/answers/") {
      let object = try JSONSerialization.jsonObject(with: JSONEncoder().encode(body)) as! [String: Int]
      selectedAnswers.append(object["selected"]!)
      if failAnswer { failAnswer = false; throw SanctuaryAPIError.serverStatus(503, "Offline") }
      return try decode(runJSON)
    }
    if path == "me/learn/review" {
      reviewWrites += 1
      return try decode(#"{"questionId":"q","stage":0,"dueAt":"2026-11-30T12:00:00Z"}"#)
    }
    throw SanctuaryAPIError.serverStatus(404, path)
  }
}
@main struct LearningRecoveryVerification {
  @MainActor static func idle(_ store: LearningStore) async {
    while store.busy { await Task.yield() }
  }
  @MainActor static func main() async {
    let api = SanctuaryAPIClient(), accounts = AccountSessionStore()
    let store = LearningStore(api: api, accounts: accounts)
    store.resetOwner(); await idle(store)
    store.loadCards(due: false); await idle(store)
    await api.failures(page: true)
    store.review(true); await idle(store)
    precondition(store.error != nil && store.reviewPending)
    store.retry(); await idle(store)
    let writes = await api.reviewWrites
    precondition(writes == 1 && store.error == nil && store.cards?.isEmpty == true && !store.reviewPending)
    store.leaveActivity(); await idle(store)
    store.start(daily: false, lessonId: "lesson"); await idle(store)
    await api.failures(answer: true)
    store.answer(1); await idle(store)
    precondition(store.error != nil)
    store.retry(); await idle(store)
    let answers = await api.selectedAnswers
    precondition(answers == [1, 1] && store.error == nil)
    store.leaveActivity(); await idle(store)
    await api.failures(deck: true)
    store.loadCards(due: false); await idle(store)
    store.retry(); await idle(store)
    precondition(store.card?.id == "q" && store.error == nil)
    store.leaveActivity(); await idle(store)
    precondition(store.cards == nil && store.run == nil && !store.reviewPending)
    print("Learning recovery: next-page retry without duplicate grading, original-answer retry, deck retry and activity cleanup passed.")
  }
}
