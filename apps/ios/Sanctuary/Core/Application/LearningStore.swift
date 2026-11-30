import Combine
import Foundation

@MainActor final class LearningStore: ObservableObject {
  @Published private(set) var owner: String?
  @Published var profile = LearningProfile()
  @Published var library: [LearningSummary] = []
  @Published var nextCursor: String?
  @Published var daily: LearningDaily?
  @Published var lesson: LearningLesson?
  @Published var run: LearningRun?
  @Published var readingStep = 0
  private var pendingReadingStep: Int?
  @Published var questionsIndex = 0
  @Published var cards: [LearningCard]?
  @Published var cardsCursor: String?
  @Published var cardIndex = 0
  @Published var revealed = false
  @Published var busy = false
  @Published var error: String?
  @Published var showSignIn = false
  private let api: SanctuaryAPIClient
  private let accounts: AccountSessionStore
  private var generation = UUID()
  private var operation: Task<Void, Never>?
  private var pendingStart: LearningStart?
  private var pendingReview: LearningReview?
  private var retryWork: (() async throws -> Void)?
  private var pendingCardsPage: (audience: String, cursor: String)?
  init(api: SanctuaryAPIClient, accounts: AccountSessionStore) {
    self.api = api
    self.accounts = accounts
  }
  var reviewPending: Bool { pendingReview != nil || pendingCardsPage != nil }
  func retry() {
    if pendingCardsPage != nil {
      perform { [self] in try await fetchCardsPage() }
      return
    }
    if let retryWork {
      perform(retryWork)
      return
    }
    if let pendingReadingStep {
      goToReadingPage(pendingReadingStep)
      return
    }
    if let pendingReview {
      review(pendingReview.remembered)
    } else if let pendingStart {
      start(daily: pendingStart.daily, lessonId: pendingStart.lessonId)
    } else if profile.audience == nil {
      resetOwner()
    } else if lesson == nil && run == nil && cards == nil {
      loadLibrary()
    }
  }
  var signedIn: Bool { accounts.isAuthenticated }
  var current: LearningPrompt? {
    guard let run, run.questions.indices.contains(questionsIndex) else { return nil }
    return run.questions[questionsIndex]
  }
  var feedback: LearningFeedback? { run?.answers.first { $0.questionId == current?.id } }
  var card: LearningCard? {
    guard let cards, cards.indices.contains(cardIndex) else { return nil }
    return cards[cardIndex]
  }
  private func perform(_ work: @escaping () async throws -> Void) {
    guard signedIn else {
      showSignIn = true
      return
    }
    guard !busy else { return }
    busy = true
    retryWork = work
    error = nil
    let captured = generation
    operation = Task { [weak self] in
      do {
        try await work()
        if self?.generation == captured { self?.retryWork = nil }
      } catch is CancellationError {} catch {
        if self?.generation == captured {
          self?.error =
            "We couldn’t finish that request. Your saved progress is safe. Please retry."
        }
      }
      if self?.generation == captured { self?.busy = false }
    }
  }
  private func authorized<T>(_ work: (String) async throws -> T) async throws -> T {
    let owner = accounts.profile?.userID
    guard let token = await accounts.authorizationToken() else {
      throw SanctuaryAPIError.missingAccessToken
    }
    try Task.checkCancellation()
    guard accounts.profile?.userID == owner else { throw CancellationError() }
    do { return try await work(token) } catch {
      guard case SanctuaryAPIError.serverStatus(let status, _) = error, status == 401,
        accounts.profile?.userID == owner,
        let refreshed = await accounts.refreshAuthorizationTokenAfterRejection()
      else { throw error }
      return try await work(refreshed)
    }
  }
  func resetOwner() {
    generation = UUID()
    operation?.cancel()
    owner = accounts.profile?.userID
    busy = false
    error = nil
    profile = LearningProfile()
    library = []
    nextCursor = nil
    daily = nil
    lesson = nil
    readingStep = 0
    pendingReadingStep = nil
    run = nil
    cards = nil
    pendingStart = nil
    pendingReview = nil
    pendingCardsPage = nil
    retryWork = nil
    if signedIn {
      perform { [self] in
        let g = generation
        let p: LearningProfile = try await authorized {
          try await api.learningGet(path: "me/learn/profile", token: $0)
        }
        guard g == generation else { return }
        profile = p
        if p.audience != nil { try await fetchLibrary() }
      }
    }
  }
  func choose(audience: String, level: Int) {
    perform { [self] in
      let g = generation
      let p = LearningProfile(audience: audience, level: level)
      if signedIn {
        let _: LearningProfile = try await authorized {
          try await api.learningSend(path: "me/learn/profile", method: "PUT", body: p, token: $0)
        }
      }
      guard g == generation else { return }
      profile = p
      try await fetchLibrary()
    }
  }
  private func fetchLibrary(append: Bool = false) async throws {
    guard let audience = profile.audience else { return }
    let g = generation
    let query = "?audience=\(audience)" + (append ? nextCursor.map { "&after=\($0)" } ?? "" : "")
    let page: LearningPage<LearningSummary> = try await authorized {
      try await api.learningGet(path: "me/learn/library" + query, token: $0)
    }
    let challenge: LearningDaily = try await authorized {
      try await api.learningGet(path: "content/learn/daily?audience=\(audience)", token: $0)
    }
    guard g == generation else { return }
    library = (append ? library : []) + page.items
    library.sort { $0.position == $1.position ? $0.id < $1.id : $0.position < $1.position }
    nextCursor = page.nextCursor
    daily = challenge
  }
  func loadLibrary(append: Bool = false) {
    perform { [self] in try await fetchLibrary(append: append) }
  }
  func openLesson(_ id: String) {
    perform { [self] in
      let g = generation
      let result: LearningLesson = try await authorized {
        try await api.learningGet(path: "content/learn/lessons/\(id)", token: $0)
      }
      let _: LearningReadingProgress = try await authorized {
        try await api.learningSend(
          path: "me/learn/reading", body: LearningReadingUpdate(lessonId: id, step: 0), token: $0)
      }
      if g == generation {
        readingStep = 0
        lesson = result
      }

    }
  }

  var readingPages: [String] {
    (lesson?.reading ?? "").replacingOccurrences(of: "\r\n", with: "\n")
      .replacingOccurrences(of: "\\n\\s*\\n", with: "\u{001e}", options: .regularExpression)
      .components(separatedBy: "\u{001e}").map {
        $0.trimmingCharacters(in: .whitespacesAndNewlines)
      }.filter { !$0.isEmpty }
  }
  func goToReadingPage(_ page: Int) {
    guard let lesson, readingPages.indices.contains(page), !busy else { return }
    pendingReadingStep = page
    perform { [self] in
      let g = generation
      let _: LearningReadingProgress = try await authorized {
        try await api.learningSend(
          path: "me/learn/reading", body: LearningReadingUpdate(lessonId: lesson.id, step: page),
          token: $0)
      }
      if g == generation {
        readingStep = page
        pendingReadingStep = nil
      }
    }
  }
  func start(daily: Bool, lessonId: String? = nil) {
    guard signedIn else {
      showSignIn = true
      return
    }
    perform { [self] in
      let g = generation
      if pendingStart?.daily != daily || pendingStart?.lessonId != lessonId { pendingStart = nil }
      let body =
        pendingStart
        ?? LearningStart(
          requestId: UUID().uuidString, lessonId: lessonId, daily: daily,
          audience: profile.audience ?? "explore")
      pendingStart = body
      let result: LearningRun = try await authorized {
        try await api.learningSend(path: "me/learn/runs", body: body, token: $0)
      }
      guard g == generation else { return }
      run = result
      questionsIndex =
        result.completed
        ? result.questions.count
        : (result.questions.firstIndex { q in !result.answers.contains { $0.questionId == q.id } }
          ?? 0)
      pendingStart = nil
    }
  }
  func answer(_ selected: Int) {
    guard let run, let q = current, feedback == nil else { return }
    perform { [self] in
      let g = generation
      let result: LearningRun = try await authorized {
        try await api.learningSend(
          path: "me/learn/runs/\(run.id)/answers/\(q.id)", body: LearningAnswer(selected: selected),
          token: $0)
      }
      if g == generation { self.run = result }
    }
  }
  func loadCards(due: Bool) {
    perform { [self] in
      let g = generation
      let result: LearningPage<LearningCard>
      if due {
        let items: [LearningCard] = try await authorized {
          try await api.learningGet(
            path: "me/learn/review?audience=\(profile.audience ?? "explore")", token: $0)
        }
        result = LearningPage(items: items, nextCursor: nil)
      } else {
        result = try await authorized {
          try await api.learningGet(
            path: "content/learn/cards?audience=\(profile.audience ?? "explore")", token: $0)
        }
      }
      guard g == generation else { return }
      cards = result.items
      cardsCursor = result.nextCursor
      cardIndex = 0
      revealed = false
    }
  }
  func review(_ remembered: Bool) {
    if pendingCardsPage != nil {
      perform { [self] in try await fetchCardsPage() }
      return
    }
    guard let card else { return }
    perform { [self] in
      let g = generation
      if signedIn {
        let body =
          pendingReview
          ?? LearningReview(eventId: UUID().uuidString, questionId: card.id, remembered: remembered)
        pendingReview = body
        let _: LearningReviewState = try await authorized {
          try await api.learningSend(path: "me/learn/review", body: body, token: $0)
        }
      }
      guard g == generation else { return }
      pendingReview = nil
      if cardIndex + 1 < (cards?.count ?? 0) {
        cardIndex += 1
      } else if let cursor = cardsCursor {
        pendingCardsPage = (profile.audience ?? "explore", cursor)
        try await fetchCardsPage()
        guard g == generation else { return }
      } else {
        cards = []
        cardIndex = 0
      }
      revealed = false
    }
  }
  private func fetchCardsPage() async throws {
    guard let pending = pendingCardsPage else { return }
    let g = generation
    let page: LearningPage<LearningCard> = try await authorized {
      try await api.learningGet(
        path: "content/learn/cards?audience=\(pending.audience)&after=\(pending.cursor)", token: $0)
    }
    guard g == generation else { return }
    cards = page.items
    cardsCursor = page.nextCursor
    cardIndex = 0
    revealed = false
    pendingCardsPage = nil
  }
  func cancel() {
    generation = UUID()
    operation?.cancel()
    retryWork = nil
    busy = false
  }
  func leaveActivity() {
    cancel()
    lesson = nil
    readingStep = 0
    pendingReadingStep = nil
    run = nil
    cards = nil
    pendingStart = nil
    pendingReview = nil
    pendingCardsPage = nil
    error = nil
    loadLibrary()
  }
}
