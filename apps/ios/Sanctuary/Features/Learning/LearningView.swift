import SwiftUI

struct LearningView: View {
  let environment: AppEnvironment
  @ObservedObject var accounts: AccountSessionStore
  @StateObject private var store: LearningStore
  @Environment(\.dismiss) private var dismiss
  @State private var chosen: String?
  @State private var assessing = false
  init(environment: AppEnvironment, accounts: AccountSessionStore) {
    self.environment = environment
    self.accounts = accounts
    _store = StateObject(
      wrappedValue: LearningStore(api: environment.apiClient, accounts: accounts))
  }
  private let paths = [
    ("family", "Children & family", "Short lessons to explore together."),
    ("explore", "Exploring Catholicism", "A welcoming introduction for teens and adults."),
    ("deepen", "Growing in my faith", "Go deeper into Scripture and Catholic teaching."),
  ]
  private var active: Bool { store.lesson != nil || store.run != nil || store.cards != nil }
  private var pageKey: String {
    if let run = store.run { return "run:\(run.id):\(store.questionsIndex)" }
    if let lesson = store.lesson { return "lesson:\(lesson.id)" }
    if store.cards != nil { return "cards:\(store.cardIndex)" }
    return store.profile.audience == nil ? "onboarding" : "library"
  }
  private func back() { if active { store.leaveActivity() } else { dismiss() } }
  var body: some View {
    ZStack {
      AppBackdrop()
      ScrollView {
        VStack(alignment: .leading, spacing: 20) {
          Button(action: back) {
            Label(active ? "Learning library" : "Back", systemImage: "arrow.left").frame(
              minHeight: 44)
          }
          Text("SANCTUARY · ENGLISH").font(.caption).tracking(1.5).foregroundStyle(
            AppTheme.subtitleText)
          Text("Learn Your Faith").font(.largeTitle.bold())
          Text("Small lessons. Lasting understanding.")
          if let error = store.error {
            VStack(alignment: .leading) {
              Text(error).accessibilityAddTraits(.updatesFrequently)
              Button("Try again") { store.retry() }
            }.padding().appGlassCard(cornerRadius: 16)
          }
          if store.busy { ProgressView("Loading your learning…") }
          if store.owner != accounts.profile?.userID {
            ProgressView()
          } else if store.profile.audience == nil {
            onboarding
          } else if let run = store.run {
            practice(run)
          } else if let lesson = store.lesson {
            lessonReading(lesson)
          } else if store.cards != nil {
            flashcards
          } else {
            library
          }
        }.frame(maxWidth: 760, alignment: .leading).padding(20).padding(.bottom, 32)
      }.scrollDismissesKeyboard(.interactively).id(pageKey)
    }
    .foregroundStyle(AppTheme.cardText).tint(AppTheme.glowBlue)
    .buttonStyle(.bordered).disabled(store.busy)
    .leftEdgeSwipeBack(back)
    .task(id: accounts.profile?.userID) { store.resetOwner() }
    .onDisappear { store.cancel() }
    .accountRequiredPrompt(isPresented: $store.showSignIn, onAuthenticated: { store.resetOwner() })
  }
  private var onboarding: some View {
    VStack(alignment: .leading, spacing: 16) {
      Text("Who are you learning with?").font(.title2.bold())
      Text("You can change paths later without losing progress.")
      ForEach(paths, id: \.0) { path in
        Button {
          chosen = path.0
          assessing = false
        } label: {
          VStack(alignment: .leading, spacing: 8) {
            Text(path.1).font(.headline)
            Text(path.2)
          }.frame(maxWidth: .infinity, alignment: .leading).padding().appGlassCard(cornerRadius: 18)
        }.buttonStyle(.plain).accessibilityIdentifier("sanctuary.learn.path.\(path.0)")
      }
      if let chosen {
        Text("Where would you like to start?").font(.title2.bold())
        Button("Start with the basics") { store.choose(audience: chosen, level: 1) }
        Button("Help me find my level") { assessing = true }
        if assessing {
          Text("Which feels closest? This is a starting recommendation, not a test.")
          Button("I’m new or learning with a child") { store.choose(audience: chosen, level: 1) }
          Button("I know some foundations") { store.choose(audience: chosen, level: 2) }
          Button("I’m ready to go deeper") { store.choose(audience: chosen, level: 3) }
        }
      }
    }
  }
  private var library: some View {
    VStack(alignment: .leading, spacing: 16) {
      Text(paths.first { $0.0 == store.profile.audience }?.1 ?? "Your learning path").font(
        .title2.bold())
      Button("Change path or level") {
        chosen = store.profile.audience
        store.profile = LearningProfile()
        assessing = false
      }
      if store.profile.audience == "family" {
        Text(
          "Learn together with a parent or trusted adult. Progress belongs to this account; no child profile is needed."
        ).font(.subheadline)
      }
      Button {
        store.start(daily: true)
      } label: {
        VStack(alignment: .leading, spacing: 8) {
          Text("Daily challenge").font(.headline)
          Text(
            store.daily?.questions.count == 5
              ? "Five questions to learn together" : "Today’s challenge hasn’t been published yet.")
          Text("Resets at midnight UTC").font(.caption)
        }.frame(maxWidth: .infinity, alignment: .leading)
      }.disabled(store.daily?.questions.count != 5)
      Button("Flashcards — explore and remember") { store.loadCards(due: false) }
      Button("Review due cards") { store.loadCards(due: true) }.disabled(!store.signedIn)
      Text("Your learning path").font(.title2.bold())
      Text("Your selected level highlights a starting point. All lessons remain available.").font(
        .subheadline)
      if store.library.isEmpty && !store.busy && store.error == nil {
        Text("Reviewed lessons are being prepared for this path. Please check back soon.")
      }
      ForEach(store.library) { lesson in
        Button {
          store.openLesson(lesson.id)
        } label: {
          VStack(alignment: .leading, spacing: 8) {
            Text(
              "\(lesson.unitTitle) · Level \(lesson.level)"
                + (lesson.level == store.profile.level ? " · Recommended" : "")
            ).font(.caption)
            Text((lesson.completed ? "✓ " : "") + lesson.title).font(.headline)
            Text(lesson.summary)
          }.frame(maxWidth: .infinity, alignment: .leading).padding().appGlassCard(cornerRadius: 18)
        }.buttonStyle(.plain).accessibilityIdentifier("sanctuary.learn.lesson.\(lesson.id)")
      }
      if store.nextCursor != nil { Button("More lessons") { store.loadLibrary(append: true) } }
      if !store.signedIn { Button("Sign in to save progress") { store.showSignIn = true } }
    }
  }
  private func lessonReading(_ lesson: LearningLesson) -> some View {
    VStack(alignment: .leading, spacing: 20) {
      Text(lesson.title).font(.title2.bold())
      Text(lesson.reading).fixedSize(horizontal: false, vertical: true)
      sources(lesson.sources)
      Button("Practice this lesson") { store.start(daily: false, lessonId: lesson.id) }
    }
  }
  private func practice(_ run: LearningRun) -> some View {
    VStack(alignment: .leading, spacing: 20) {
      Text(
        "\(run.mode=="daily" ? "Daily challenge":"Lesson practice") · \(run.answers.count) / \(run.questions.count)"
      )
      ProgressView(value: Double(run.answers.count), total: Double(max(1, run.questions.count)))
      if let q = store.current {
        Text(q.prompt).font(.title2.bold())
        ForEach(q.options.indices, id: \.self) { index in
          Button(q.options[index]) { store.answer(index) }.disabled(store.feedback != nil)
        }
        if let feedback = store.feedback {
          VStack(alignment: .leading, spacing: 12) {
            Text(feedback.correct ? "That’s right" : "Let’s learn this together").font(.headline)
            if q.options.indices.contains(feedback.correctOption) {
              Text(q.options[feedback.correctOption]).bold()
            }
            Text(feedback.explanation)
            sources(feedback.sources)
            Button(run.completed ? "See results" : "Continue") { store.questionsIndex += 1 }
          }.padding().appGlassCard(cornerRadius: 18)
        }
      } else {
        Text("Well done—you finished!").font(.title2.bold())
        Text(
          "\(run.score) of \(run.questions.count) correct. Every answer is an opportunity to learn."
        )
        Button("Return to your path") { store.leaveActivity() }
      }
    }
  }
  private var flashcards: some View {
    VStack(alignment: .leading, spacing: 20) {
      Text("Flashcards").font(.title2.bold())
      if let card = store.card {
        Text("\(store.cardIndex+1) / \(store.cards?.count ?? 0)").font(.caption)
        Text(card.prompt).font(.title3.bold())
        Button(store.revealed ? "Hide answer" : "Reveal answer") { store.revealed.toggle() }
        if store.revealed {
          Text(card.answer).font(.headline)
          Text(card.explanation)
          sources(card.sources)
          Button("Review again") { store.review(false) }.disabled(store.reviewPending)
          Button("Got it") { store.review(true) }.disabled(store.reviewPending)
        }
      } else {
        Text("No cards are ready here yet.")
      }
      if !store.signedIn {
        Text("Practice freely. Sign in to save review progress across devices.")
        Button("Sign in") { store.showSignIn = true }
      }
    }.frame(maxWidth: .infinity, alignment: .leading).padding().appGlassCard(cornerRadius: 18)
  }
  private func sources(_ sources: [LearningSource]) -> some View {
    VStack(alignment: .leading, spacing: 8) {
      ForEach(sources, id: \.self) { source in
        if let url = URL(string: source.url), url.scheme == "https" {
          Link(source.title + " ↗", destination: url).frame(minHeight: 44, alignment: .leading)
        }
      }
    }
  }
}
