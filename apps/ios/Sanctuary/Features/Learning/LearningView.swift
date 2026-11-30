import SwiftUI

struct LearningView: View {
  let environment: AppEnvironment
  @ObservedObject var accounts: AccountSessionStore
  @StateObject private var store: LearningStore
  @Environment(\.dismiss) private var dismiss
  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var chosen: String?
  @State private var assessing = false
  init(environment: AppEnvironment, accounts: AccountSessionStore) {
    self.environment = environment
    self.accounts = accounts
    _store = StateObject(
      wrappedValue: LearningStore(api: environment.apiClient, accounts: accounts))
  }
  private let paths = [
    (
      "family", "Children & family", "Discover the faith together, one small adventure at a time.",
      "LearningFamily"
    ),
    (
      "explore", "Exploring Catholicism", "A welcoming place to ask, discover, and begin.",
      "LearningExplore"
    ),
    (
      "deepen", "Growing in my faith", "Find fresh meaning in Scripture and Catholic teaching.",
      "LearningDeepen"
    ),
  ]
  private var asset: String {
    paths.first { $0.0 == (store.profile.audience ?? chosen) }?.3 ?? "LearningHero"
  }
  private var active: Bool { store.lesson != nil || store.run != nil || store.cards != nil }
  private var pageKey: String {
    if let run = store.run { return "run:\(run.id):\(store.questionsIndex)" }
    if let lesson = store.lesson { return "lesson:\(lesson.id):\(store.readingStep)" }
    if store.cards != nil { return "cards:\(store.cardIndex)" }
    return store.profile.audience == nil ? "onboarding:\(chosen ?? "choose")" : "library"
  }
  private func animate(_ action: () -> Void) {
    withAnimation(reduceMotion ? nil : .spring(response: 0.35, dampingFraction: 0.85), action)
  }
  private func back() {
    if active {
      store.leaveActivity()
    } else if store.profile.audience == nil && chosen != nil {
      animate {
        chosen = nil
        assessing = false
      }
    } else {
      dismiss()
    }
  }
  var body: some View {
    ZStack {
      AppBackdrop()
      ScrollViewReader { proxy in
        ScrollView {
          VStack(alignment: .leading, spacing: 24) {
            if !store.signedIn {
              memberIntroduction
            } else if store.owner != accounts.profile?.userID {
              ProgressView("Opening your library…")
            } else {
              if let error = store.error {
                VStack(alignment: .leading, spacing: 12) {
                  Label("Let’s try that again", systemImage: "wifi.exclamationmark").font(.headline)
                  Text(error).font(.subheadline)
                  primary("Try again") { store.retry() }
                }.padding(20).appGlassCard(cornerRadius: 20)
              }
              if store.busy { ProgressView("Saving your place…").font(.caption) }
              Group {
                if store.profile.audience == nil {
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
              }.transition(.opacity)
            }
          }.frame(maxWidth: 760, alignment: .leading).padding(20).padding(.bottom, 36).id(
            "learning-top")
        }.scrollDismissesKeyboard(.interactively)
          .accessibilityIdentifier("sanctuary.learn.scroll")
          .onChange(of: pageKey) { _ in proxy.scrollTo("learning-top", anchor: .top) }
      }.safeAreaInset(edge: .top, spacing: 0) {
        HStack {
          Button(action: back) {
            Label(active ? "Learning library" : "Back", systemImage: "arrow.left")
              .font(.body.weight(.semibold)).padding(.horizontal, 16).frame(minHeight: 44)
              .background(AppTheme.cardBackground, in: Capsule())
          }.buttonStyle(.plain)
          Spacer(minLength: 0)
        }.padding(.horizontal, 20).padding(.vertical, 10).background(AppTheme.homeSurface)
      }
    }.animation(
      reduceMotion ? nil : .spring(response: 0.35, dampingFraction: 0.85),
      value: store.feedback != nil
    )
    .foregroundStyle(AppTheme.cardText).tint(AppTheme.tabActive)
    .leftEdgeSwipeBack(back)
    .task(id: accounts.profile?.userID) {
      chosen = nil
      assessing = false
      store.resetOwner()
    }
    .onDisappear { store.cancel() }
    .accountRequiredPrompt(isPresented: $store.showSignIn, onAuthenticated: { store.resetOwner() })
  }
  private func illustration(_ name: String, height: CGFloat = 180) -> some View {
    GeometryReader { proxy in
      Image(name).resizable().scaledToFill().frame(width: proxy.size.width, height: height)
        .clipped().contentShape(Rectangle()).allowsHitTesting(false).accessibilityHidden(true)
    }.frame(height: height).contentShape(Rectangle()).accessibilityHidden(true)
  }
  private func cover(_ title: String, subtitle: String, image: String) -> some View {
    VStack(alignment: .leading, spacing: 0) {
      illustration(image, height: 200)
      VStack(alignment: .leading, spacing: 10) {
        Text("SANCTUARY · ENGLISH").font(.caption.weight(.semibold)).tracking(1.3).foregroundStyle(
          AppTheme.subtitleText)
        Text(title).font(.system(.largeTitle, design: .serif).weight(.bold)).fixedSize(
          horizontal: false, vertical: true)
        Text(subtitle).font(.body).lineSpacing(4).foregroundStyle(AppTheme.subtitleText).fixedSize(
          horizontal: false, vertical: true)
      }.padding(22)
    }.background(AppTheme.cardBackground).clipShape(RoundedRectangle(cornerRadius: 24))
      .overlay(RoundedRectangle(cornerRadius: 24).strokeBorder(AppTheme.border, lineWidth: 1))
  }
  private var memberIntroduction: some View {
    VStack(alignment: .leading, spacing: 24) {
      cover(
        "Learn Your Faith",
        subtitle: "A little discovery. A deeper faith. A journey that grows with you.",
        image: "LearningHero")
      Text("Your next discovery starts here").font(.title2.bold())
      Text(
        "Read a little, try a challenge, and remember what matters. Sign in or create your free Sanctuary account to begin."
      ).lineSpacing(5)
      HStack(alignment: .top, spacing: 14) {
        feature("book.closed", "Discover", "Short, illustrated lessons")
        feature("sparkles", "Play", "Questions that help you grow")
        feature("square.on.square", "Remember", "Flashcards made for practice")
      }
      primary("Sign in or create an account", icon: "arrow.right") { store.showSignIn = true }
      Text("Your progress stays with your Sanctuary account.").font(.caption).foregroundStyle(
        AppTheme.subtitleText)
    }
  }
  private func feature(_ icon: String, _ title: String, _ subtitle: String) -> some View {
    VStack(alignment: .leading, spacing: 10) {
      Image(systemName: icon).font(.title2).frame(height: 32).accessibilityHidden(true)
      Text(title).font(.headline)
      Text(subtitle).font(.caption).foregroundStyle(AppTheme.subtitleText).fixedSize(
        horizontal: false, vertical: true)
    }.frame(maxWidth: .infinity, alignment: .topLeading)
  }
  private var onboarding: some View {
    VStack(alignment: .leading, spacing: 20) {
      if let chosen, let path = paths.first(where: { $0.0 == chosen }) {
        cover(path.1, subtitle: path.2, image: path.3)
        Text("Where would you like to start?").font(.title2.bold())
        Text("Find a comfortable starting point. You can change it anytime.").foregroundStyle(
          AppTheme.subtitleText)
        primary("Start with the basics", icon: "leaf") { store.choose(audience: chosen, level: 1) }
        secondary("Help me find my level", icon: "sparkles") { animate { assessing = true } }
        if assessing {
          Text("Choose what feels right. This is a starting recommendation, not a test.").font(
            .subheadline)
          secondary("I’m new or learning with a child", icon: "1.circle") {
            store.choose(audience: chosen, level: 1)
          }
          secondary("I know some foundations", icon: "2.circle") {
            store.choose(audience: chosen, level: 2)
          }
          secondary("I’m ready to go deeper", icon: "3.circle") {
            store.choose(audience: chosen, level: 3)
          }
        }
        Button("Choose another path") {
          animate {
            self.chosen = nil
            assessing = false
          }
        }.frame(minHeight: 44)
      } else {
        Text("Learn Your Faith").font(.system(.largeTitle, design: .serif).bold())
        Text("Who are you learning with?").font(.title2.bold())
        Text("Choose your path. We’ll keep your place as you grow.").foregroundStyle(
          AppTheme.subtitleText)
        ForEach(paths, id: \.0) { path in
          Button {
            animate {
              chosen = path.0
              assessing = false
            }
          } label: {
            VStack(alignment: .leading, spacing: 0) {
              illustration(path.3, height: 138)
              HStack(alignment: .top, spacing: 14) {
                VStack(alignment: .leading, spacing: 8) {
                  Text(path.1).font(.title3.bold())
                  Text(path.2).font(.subheadline).lineSpacing(3).foregroundStyle(
                    AppTheme.subtitleText)
                }
                Spacer(minLength: 0)
                Image(systemName: "arrow.right").frame(width: 32, height: 44)
              }.padding(20)
            }.background(AppTheme.cardBackground).clipShape(RoundedRectangle(cornerRadius: 22))
              .contentShape(RoundedRectangle(cornerRadius: 22))
              .overlay(
                RoundedRectangle(cornerRadius: 22).strokeBorder(AppTheme.border, lineWidth: 1))
          }.buttonStyle(.plain).multilineTextAlignment(.leading).disabled(store.busy)
            .accessibilityIdentifier("sanctuary.learn.path.\(path.0)")
        }
      }
    }
  }
  private var library: some View {
    VStack(alignment: .leading, spacing: 22) {
      cover(
        "Learn Your Faith",
        subtitle: paths.first { $0.0 == store.profile.audience }?.1 ?? "Your learning journey",
        image: asset)
      HStack {
        Label("Your journey", systemImage: "leaf").font(.title2.bold())
        Spacer()
        Button("Change path") {
          animate {
            chosen = nil
            store.profile = LearningProfile()
            assessing = false
          }
        }.font(.subheadline).frame(minHeight: 44)
      }
      if store.profile.audience == "family" {
        Label(
          "A little time together can make a lasting difference. Explore with a parent or trusted adult.",
          systemImage: "person.2"
        ).font(.subheadline).lineSpacing(3).foregroundStyle(AppTheme.subtitleText)
      }
      if store.daily?.questions.count == 5 {
        Text("Daily challenges reset at 00:00 UTC.").font(.footnote).foregroundStyle(AppTheme.subtitleText)
        activityTile(
          "Daily challenge", subtitle: "Five questions. A fresh discovery.", icon: "sun.max",
          image: "LearningExplore"
        ) { store.start(daily: true) }
        .accessibilityIdentifier("sanctuary.learn.daily")
      }
      if !store.library.isEmpty {
        HStack(alignment: .top, spacing: 12) {
          secondary("Flashcards", icon: "square.on.square") {
            store.loadCards(due: false)
          }
          secondary("Review due cards", icon: "arrow.clockwise") { store.loadCards(due: true) }
        }
      }
      if store.library.isEmpty && !store.busy && store.error == nil {
        VStack(alignment: .leading, spacing: 16) {
          Label("A new chapter is on its way", systemImage: "book.closed").font(.title3.bold())
          Text(
            "We’re preparing the first lessons for this path. When they’re ready, this is where your discoveries will begin."
          ).lineSpacing(5).foregroundStyle(AppTheme.subtitleText)
          HStack(alignment: .top, spacing: 12) {
            feature("book", "Read", "One idea at a time")
            feature("sparkles", "Try", "Learn with each answer")
            feature("leaf", "Grow", "Return at your own pace")
          }
        }.padding(22).appGlassCard(cornerRadius: 22)
      }
      ForEach(Array(store.library.enumerated()), id: \.element.id) { index, lesson in
        Button {
          store.openLesson(lesson.id)
        } label: {
          HStack(alignment: .top, spacing: 16) {
            ZStack {
              Circle().fill(lesson.completed ? AppTheme.tabActive : AppTheme.homeSurfaceRaised)
              Image(systemName: lesson.completed ? "checkmark" : "book.closed").foregroundStyle(
                lesson.completed ? AppTheme.onAccent : AppTheme.cardText)
            }.frame(width: 48, height: 48).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 8) {
              Text("\(lesson.unitTitle) · Chapter \(index + 1)").font(.caption.weight(.semibold))
                .foregroundStyle(AppTheme.subtitleText)
              Text(lesson.title).font(.title3.bold()).fixedSize(horizontal: false, vertical: true)
              Text(lesson.summary).font(.subheadline).foregroundStyle(AppTheme.subtitleText)
                .fixedSize(horizontal: false, vertical: true)
              Text(
                lesson.completed
                  ? "Explore again"
                  : lesson.level == store.profile.level
                    ? "A good place to start" : "Discover this lesson"
              ).font(.caption.bold())
            }
            Spacer(minLength: 0)
            Image(systemName: "chevron.right").padding(.top, 12)
          }.padding(20).frame(maxWidth: .infinity, alignment: .leading).appGlassCard(
            cornerRadius: 22)
        }.buttonStyle(.plain).multilineTextAlignment(.leading).disabled(store.busy)
          .accessibilityIdentifier("sanctuary.learn.lesson.\(lesson.id)")
      }
      if store.nextCursor != nil {
        secondary("More lessons", icon: "arrow.down") { store.loadLibrary(append: true) }
      }
    }
  }
  private func activityTile(
    _ title: String, subtitle: String, icon: String, image: String, action: @escaping () -> Void
  ) -> some View {
    Button(action: action) {
      HStack(spacing: 16) {
        VStack(alignment: .leading, spacing: 10) {
          Label(title, systemImage: icon).font(.headline)
          Text(subtitle).font(.subheadline).foregroundStyle(AppTheme.subtitleText)
          Label("Let’s begin", systemImage: "arrow.right").font(.caption.bold())
        }.frame(minWidth: 0, maxWidth: .infinity, alignment: .leading).fixedSize(
          horizontal: false, vertical: true)
        illustration(image, height: 112).frame(width: 88).clipShape(
          RoundedRectangle(cornerRadius: 14)
        ).accessibilityHidden(true)
      }.frame(maxWidth: .infinity).padding(18).appGlassCard(cornerRadius: 22)
    }.buttonStyle(.plain).multilineTextAlignment(.leading).disabled(store.busy)
  }
  private func lessonReading(_ lesson: LearningLesson) -> some View {
    VStack(alignment: .leading, spacing: 22) {
      illustration(asset, height: 190).clipShape(RoundedRectangle(cornerRadius: 22))
      Text(lesson.title).font(.system(.largeTitle, design: .serif).bold()).fixedSize(
        horizontal: false, vertical: true)
      progress(store.readingStep + 1, total: store.readingPages.count, label: "Your discovery")
      if store.readingPages.indices.contains(store.readingStep) {
        VStack(alignment: .leading, spacing: 18) {
          Label(
            store.readingStep == 0 ? "Let’s discover" : "Take a moment",
            systemImage: store.readingStep == 0 ? "sparkles" : "leaf"
          ).font(.headline)
          Text(store.readingPages[store.readingStep]).font(.system(.title3, design: .serif))
            .lineSpacing(8).fixedSize(horizontal: false, vertical: true)
        }.frame(maxWidth: .infinity, alignment: .leading).padding(24).appGlassCard(cornerRadius: 22)
      }
      if store.readingStep + 1 < store.readingPages.count {
        primary("Keep discovering", icon: "arrow.right") {
          store.goToReadingPage(store.readingStep + 1)
        }
      } else {
        primary("Practice this lesson", icon: "sparkles") {
          store.start(daily: false, lessonId: lesson.id)
        }
      }
      if store.readingStep > 0 {
        secondary("Previous page", icon: "arrow.left") {
          store.goToReadingPage(store.readingStep - 1)
        }
      }
      DisclosureGroup("Explore the sources") { sources(lesson.sources) }.font(.subheadline)
    }
  }
  private func progress(_ current: Int, total: Int, label: String) -> some View {
    VStack(alignment: .leading, spacing: 10) {
      HStack {
        Text(label).font(.subheadline.weight(.semibold))
        Spacer()
        Text("\(current) / \(max(total, 1))").font(.caption).monospacedDigit()
      }
      ProgressView(value: Double(min(current, total)), total: Double(max(1, total))).tint(
        AppTheme.tabActive)
    }.accessibilityElement(children: .combine)
  }
  private func practice(_ run: LearningRun) -> some View {
    VStack(alignment: .leading, spacing: 22) {
      progress(
        run.answers.count, total: run.questions.count,
        label: run.mode == "daily" ? "Daily discovery" : "Let’s put it into practice")
      if let q = store.current {
        illustration(asset, height: 115).clipShape(RoundedRectangle(cornerRadius: 20))
        Text(q.prompt).font(.title2.bold()).fixedSize(horizontal: false, vertical: true)
        Text("Choose the answer that feels right. Every try helps you learn.").font(.subheadline)
          .foregroundStyle(AppTheme.subtitleText)
        ForEach(q.options.indices, id: \.self) { index in
          Button {
            animate { store.answer(index) }
          } label: {
            HStack(alignment: .top, spacing: 14) {
              Text(String(UnicodeScalar(65 + index)!)).font(.headline).frame(width: 32, height: 32)
                .background(AppTheme.homeSurfaceRaised, in: RoundedRectangle(cornerRadius: 9))
              Text(q.options[index]).font(.body.weight(.medium)).frame(
                maxWidth: .infinity, alignment: .leading
              ).fixedSize(horizontal: false, vertical: true)
              if let f = store.feedback, f.correctOption == index {
                Image(systemName: "checkmark.circle.fill").font(.title2).accessibilityLabel(
                  "Correct answer")
              }
            }.padding(18).frame(maxWidth: .infinity, alignment: .leading).background(
              AppTheme.cardBackground, in: RoundedRectangle(cornerRadius: 18)
            )
            .overlay(
              RoundedRectangle(cornerRadius: 18).strokeBorder(
                AppTheme.border, lineWidth: store.feedback?.selected == index ? 2 : 1))
          }.buttonStyle(.plain).disabled(store.busy || store.feedback != nil)
            .accessibilityIdentifier("sanctuary.learn.answer.\(index)")
        }
        if let feedback = store.feedback {
          VStack(alignment: .leading, spacing: 14) {
            Label(
              feedback.correct ? "Beautifully done!" : "Here’s something to take with you",
              systemImage: feedback.correct ? "sparkles" : "lightbulb"
            ).font(.title3.bold())
            Text(feedback.explanation).lineSpacing(5).fixedSize(horizontal: false, vertical: true)
            DisclosureGroup("Why this answer?") { sources(feedback.sources) }
            primary(run.completed ? "See results" : "Continue", icon: "arrow.right") {
              animate { store.questionsIndex += 1 }
            }
          }.padding(22).appGlassCard(cornerRadius: 22).transition(
            .opacity.combined(with: .scale(scale: 0.96)))
        }
      } else {
        cover(
          "Look how far you’ve come",
          subtitle:
            "\(run.score) of \(run.questions.count) answers discovered. Keep the curiosity going—every little step counts.",
          image: asset)
        Label("A moment worth celebrating", systemImage: "sparkles").font(.title2.bold())
        Text("Your progress is saved. Come back whenever you’re ready for your next discovery.")
          .lineSpacing(5)
        primary("Return to your path", icon: "arrow.right") { store.leaveActivity() }
      }
    }
  }
  private var flashcards: some View {
    VStack(alignment: .leading, spacing: 22) {
      Text("A little practice, a lasting memory").font(.system(.largeTitle, design: .serif).bold())
      if let card = store.card {
        progress(store.cardIndex + 1, total: store.cards?.count ?? 0, label: "Flashcards")
        VStack(alignment: .leading, spacing: 0) {
          illustration(asset, height: 130)
          VStack(alignment: .leading, spacing: 20) {
            Label(
              store.revealed ? "A discovery to remember" : "What do you think?",
              systemImage: store.revealed ? "sparkles" : "questionmark.circle"
            ).font(.caption.weight(.semibold))
            Text(store.revealed ? card.answer : card.prompt).font(
              .system(.title, design: .serif).bold()
            ).fixedSize(horizontal: false, vertical: true)
            if store.revealed {
              Text(card.explanation).font(.body).lineSpacing(6).fixedSize(
                horizontal: false, vertical: true
              ).transition(.opacity)
            }
            secondary(
              store.revealed ? "Hide answer" : "Reveal answer", icon: "arrow.triangle.2.circlepath"
            ) { animate { store.revealed.toggle() } }
          }.padding(24)
        }.background(AppTheme.cardBackground).clipShape(RoundedRectangle(cornerRadius: 24))
          .overlay(RoundedRectangle(cornerRadius: 24).strokeBorder(AppTheme.border, lineWidth: 1))
          .animation(
            reduceMotion ? nil : .spring(response: 0.35, dampingFraction: 0.85),
            value: store.revealed)
        if store.revealed {
          Text("How did that feel?").font(.headline)
          HStack(alignment: .top, spacing: 12) {
            secondary("Review again", icon: "arrow.clockwise") { store.review(false) }.disabled(
              store.reviewPending)
            primary("Got it", icon: "checkmark") { store.review(true) }.disabled(
              store.reviewPending)
          }
          DisclosureGroup("Explore the source") { sources(card.sources) }
        }
      } else {
        cover(
          "You’re all caught up",
          subtitle:
            "A little rest is part of learning, too. Return to your path or come back for another discovery.",
          image: asset)
        primary("Return to your path", icon: "arrow.right") { store.leaveActivity() }
      }
    }
  }
  private func primary(_ title: String, icon: String? = nil, action: @escaping () -> Void)
    -> some View
  {
    Button(action: action) {
      HStack(spacing: 10) {
        Text(title).font(.body.weight(.semibold)).fixedSize(horizontal: false, vertical: true)
        if let icon { Image(systemName: icon).accessibilityHidden(true) }
      }.frame(maxWidth: .infinity, minHeight: 26).padding(.horizontal, 16).padding(.vertical, 14)
        .foregroundStyle(AppTheme.onAccent).background(
          AppTheme.tabActive, in: RoundedRectangle(cornerRadius: 16))
    }.buttonStyle(.plain).disabled(store.busy)
  }
  private func secondary(_ title: String, icon: String, action: @escaping () -> Void) -> some View {
    Button(action: action) {
      VStack(alignment: .leading, spacing: 10) {
        Image(systemName: icon).font(.title3).accessibilityHidden(true)
        Text(title).font(.body.weight(.semibold)).fixedSize(horizontal: false, vertical: true)
      }.frame(maxWidth: .infinity, minHeight: 44, alignment: .leading).padding(18).background(
        AppTheme.cardBackground, in: RoundedRectangle(cornerRadius: 18)
      )
      .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(AppTheme.border, lineWidth: 1))
    }.buttonStyle(.plain).multilineTextAlignment(.leading).disabled(store.busy)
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
