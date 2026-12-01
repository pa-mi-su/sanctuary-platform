import SwiftUI
import AVKit

struct HomeView: View {
    let environment: AppEnvironment
    var isActive = true
    @EnvironmentObject private var accountStore: AccountSessionStore
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var inbox = AnnouncementInboxStore()
    @State private var showInbox = false
    @State private var inboxDestination: URL?
    @EnvironmentObject private var localization: LocalizationManager

    @State private var sleepStories: [SleepStory] = []
    @State private var sleepScripture: [SleepStory] = []
    @State private var selectedSleepStory: SleepStory?
    @State private var featuredSaintCatalog: [Saint] = []
    @State private var featuredClockRevision = 0
    @State private var featuredSaint: Saint?
    @State private var selectedFeaturedSaint: Saint?
    @State private var heroVisible = true
    @State private var showPrayersSearch = false
    @State private var showRosarySearch = false
    @State private var showIntentionsSearch = false
    @State private var showPatronageSearch = false
    @State private var showDailyReadings = false
    @State private var dailyReadingsURLOverride: URL?

    private var dailyReadingsURL: URL {
        dailyReadingsURLOverride ?? localization.language.dailyReadingsLandingURL
    }

    private var primaryActions: [HomeAction] {
        [
            HomeAction(
                title: localization.t("home.daily"),
                subtitle: localization.t("home.dailySubtitle"),
                icon: "sun.max.fill",
                tint: AppTheme.todayHighlight,
                illustrationAssetName: "HomeCardDailyReadings"
            ) {
                showDailyReadings = true
            },
            HomeAction(
                title: localization.t("home.prayers"),
                subtitle: localization.t("home.prayersSubtitle"),
                icon: "hands.sparkles.fill",
                tint: AppTheme.glowRose,
                illustrationAssetName: "HomeCardPrayers"
            ) {
                showPrayersSearch = true
            },
            HomeAction(
                title: localization.t("home.patronage"),
                subtitle: localization.t("home.patronageSubtitle"),
                icon: "person.crop.circle.badge.checkmark",
                tint: AppTheme.glowGold,
                illustrationAssetName: "HomeCardSaints"
            ) {
                showPatronageSearch = true
            },
            HomeAction(
                title: localization.t("home.intentions"),
                subtitle: localization.t("home.intentionsSubtitle"),
                icon: "heart.text.square.fill",
                tint: AppTheme.glowRose,
                illustrationAssetName: "HomeCardIntentions"
            ) {
                showIntentionsSearch = true
            },
            HomeAction(
                title: localization.t("home.rosary"),
                subtitle: localization.t("home.rosarySubtitle"),
                icon: "circle",
                tint: AppTheme.glowGold,
                illustrationAssetName: "HomeCardRosary"
            ) {
                showRosarySearch = true
            }
        ]
    }

    var body: some View {
        NavigationStack {
            GeometryReader { proxy in
                let width = proxy.size.width
                let contentWidth = min(width, 760)

                ZStack {
                    AppBackdrop()

                    ScrollView(showsIndicators: false) {
                        VStack(spacing: 0) {
                            HStack {
                                Text(localization.t("tab.home"))
                                    .font(.largeTitle.bold()).foregroundStyle(.white)
                                Spacer()
                                Button { showInbox = true } label: {
                                    Image(systemName: "bell")
                                        .font(.system(size: 24, weight: .semibold))
                                        .foregroundStyle(.white).frame(width: 48, height: 48)
                                        .background(.white.opacity(0.09), in: Circle())
                                        .overlay(alignment: .topTrailing) {
                                            if inbox.unread { Circle().fill(.red).frame(width: 10, height: 10).padding(5) }
                                        }
                                }
                                .accessibilityLabel(localization.t("inbox.title"))
                                .accessibilityIdentifier("home.inbox")
                            }
                            .padding(.horizontal, 24).padding(.vertical, 12)

                            HomeFeaturedCarousel(
                                actions: primaryActions,
                                featuredSaint: featuredSaint,
                                onOpenSaint: { selectedFeaturedSaint = $0 },
                                isObscured: selectedSleepStory != nil || !isActive || selectedFeaturedSaint != nil || showInbox || !heroVisible || showPrayersSearch || showRosarySearch || showIntentionsSearch
                                    || showPatronageSearch || showDailyReadings
                            )
                            .background {
                                GeometryReader { hero in
                                    Color.clear.preference(key: HomeCarouselVisibilityKey.self,
                                        value: hero.frame(in: .named("homeScroll")).maxY > 0
                                            && hero.frame(in: .named("homeScroll")).minY < proxy.size.height)
                                }
                            }

                            featureShelf(localization.t("home.discover"), actions: [primaryActions[0], primaryActions[2], primaryActions[3]], width: contentWidth)
                            sleepShelf(width: contentWidth)
                            sleepShelf(width: contentWidth, scripture: true)
                            featureShelf(localization.t("home.routines"), actions: [primaryActions[4], primaryActions[1]], width: contentWidth)
                        }
                        .frame(maxWidth: contentWidth)
                        .padding(.bottom, 16)
                    }
                    .coordinateSpace(name: "homeScroll")
                    .onPreferenceChange(HomeCarouselVisibilityKey.self) { heroVisible = $0 }
                }
            }
            .task(id: localization.language) {
                await loadDailyReadingsURL()
            }
            .task(id: localization.language) {
                let locale = localization.language.contentLocale
                if featuredSaintCatalog.isEmpty {
                    featuredSaintCatalog = bundledFeaturedSaints()
                    if let data = UserDefaults.standard.data(forKey: "home.featuredSaint.cached"),
                       let cached = try? JSONDecoder().decode(Saint.self, from: data) {
                        featuredSaintCatalog.insert(cached, at: 0)
                    }
                    refreshDailyFeaturedSaint()
                }
                if let saints = try? await environment.contentRepository.listSaints(locale: locale, feastDate: nil, query: nil),
                   !Task.isCancelled {
                    featuredSaintCatalog = saints
                    refreshDailyFeaturedSaint()
                }
            }
            .task(id: featuredClockRevision) {
                while !Task.isCancelled {
                    refreshDailyFeaturedSaint()
                    let delay = max(0.001, nextFeaturedSaintMidnight(after: Date()).timeIntervalSinceNow)
                    do { try await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000)) }
                    catch { return }
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: UIApplication.significantTimeChangeNotification)) { _ in
                refreshDailyFeaturedSaint()
                featuredClockRevision += 1
            }
            .fullScreenCover(item: $selectedFeaturedSaint) { saint in
                SaintDetailView(contentRepository: environment.contentRepository, saint: saint)
            }
            .task(id: localization.language) {
                async let stories = try? environment.apiClient.listSleepStories(locale: localization.language.contentLocale)
                async let scripture = try? environment.apiClient.listSleepStories(locale: localization.language.contentLocale, kind: "scripture")
                sleepStories = (await stories ?? []).filter { $0.kind != "scripture" }
                sleepScripture = (await scripture ?? []).filter { $0.kind == "scripture" }
            }
            .sheet(item: $selectedSleepStory) { story in
                SleepStoryPlayer(story: story)
            }
            .task(id: accountStore.profile?.userID) { await refreshInbox() }
            .onChange(of: scenePhase) { phase in
                if phase == .active {
                    refreshDailyFeaturedSaint()
                    featuredClockRevision += 1
                    Task { await refreshInbox() }
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: .announcementInboxChanged)) { _ in
                Task { await refreshInbox() }
            }
            .fullScreenCover(isPresented: $showInbox, onDismiss: {
                if let url = inboxDestination {
                    inboxDestination = nil
                    PushNotifications.shared.destination = url
                }
            }) {
                NavigationStack {
                    AnnouncementInboxView(environment: environment, store: inbox) { url in
                        inboxDestination = url
                        showInbox = false
                    }
                }
            }
            .fullScreenCover(isPresented: $showPrayersSearch) {
                PrayersSearchView(environment: environment)
            }
            .fullScreenCover(isPresented: $showRosarySearch) {
                PrayersSearchView(environment: environment, mode: .rosary)
            }
            .fullScreenCover(isPresented: $showIntentionsSearch) {
                TermSearchView(environment: environment, mode: .intentions)
            }
            .fullScreenCover(isPresented: $showPatronageSearch) {
                TermSearchView(environment: environment, mode: .patronage)
            }
            .fullScreenCover(isPresented: $showDailyReadings) {
                DailyReadingsView(url: dailyReadingsURL)
            }
            .toolbar(.hidden)
        }
    }

    private func featureShelf(_ title: String, actions: [HomeAction], width: CGFloat) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(title).font(.title2.bold()).foregroundStyle(.white).padding(.horizontal, 20)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 14) {
                    ForEach(Array(actions.enumerated()), id: \.offset) { _, action in
                        Button(action: action.action) {
                            VStack(alignment: .leading, spacing: 10) {
                                Image(action.editorialAsset).resizable().scaledToFill()
                                    .frame(width: min(240, max(156, width * 0.56)), height: min(156, max(104, width * 0.36)))
                                    .clipped().clipShape(RoundedRectangle(cornerRadius: 16))
                                Text(action.title).font(.subheadline.weight(.bold)).foregroundStyle(.white)
                                    .fixedSize(horizontal: false, vertical: true).multilineTextAlignment(.leading)
                            }
                            .frame(width: min(240, max(156, width * 0.56)), alignment: .leading)
                            .contentShape(Rectangle())
                        }.buttonStyle(.plain)
                    }
                }.padding(.horizontal, 20)
            }
        }.padding(.top, 24).padding(.bottom, 8)
    }

    private func sleepShelf(width: CGFloat, scripture: Bool = false) -> some View {
        let keys = scripture ? ["sleep.goodShepherd", "sleep.eveningTrust", "sleep.restInChrist"] : ["sleep.garden", "sleep.lantern", "sleep.bethlehem"]
        let placeholders = keys.enumerated().map {
            SleepStory(id: "placeholder-\($0.offset)", slug: "", title: localization.t($0.element), imageUrl: "", audioUrl: "")
        }
        let catalog = scripture ? sleepScripture : sleepStories
        let stories = catalog.isEmpty ? placeholders : catalog
        return VStack(alignment: .leading, spacing: 14) {
            Text(localization.t(scripture ? "home.sleepScripture" : "home.sleepStories")).font(.title2.bold()).foregroundStyle(.white).padding(.horizontal, 20)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 14) {
                    ForEach(Array(stories.enumerated()), id: \.element.id) { index, story in
                        Button { selectedSleepStory = story } label: {
                            VStack(alignment: .leading, spacing: 10) {
                                Group {
                                    if let url = URL(string: story.imageUrl), url.scheme == "https" {
                                        AsyncImage(url: url) { image in image.resizable().scaledToFill() }
                                            placeholder: { AppTheme.cardBackgroundSoft }
                                    } else {
                                        Image((scripture ? ["HomeEditorialScripture", "HomeEditorialWelcome", "HomeEditorialPatronageV2"] : ["HomeEditorialSleepPeaceV2", "HomeEditorialSleepHopeV2", "HomeEditorialSleepQuietV2"])[index % 3]).resizable().scaledToFill()
                                    }
                                }
                                .frame(width: min(240, max(156, width * 0.56)), height: min(156, max(104, width * 0.36)))
                                .clipped().clipShape(RoundedRectangle(cornerRadius: 16))
                                Text(story.title).font(.subheadline.weight(.bold)).foregroundStyle(.white)
                                    .multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true)
                                Text(localization.t(scripture ? "sleep.scriptureReading" : "sleep.originalStory"))
                                    .font(.caption).foregroundStyle(AppTheme.tabInactive)
                                if scripture, let reference = story.scriptureReference, !reference.isEmpty {
                                    Text([reference, story.bibleTranslation ?? ""].filter { !$0.isEmpty }.joined(separator: " · "))
                                        .font(.caption).foregroundStyle(AppTheme.tabInactive)
                                }
                                Text(localization.t(!story.isPlayable ? "home.comingSoon" : "home.listen"))
                                    .font(.caption).foregroundStyle(AppTheme.tabInactive)
                            }.frame(width: min(240, max(156, width * 0.56)), alignment: .leading)
                        }.buttonStyle(.plain).disabled(!story.isPlayable)
                    }
                }.padding(.horizontal, 20)
            }
        }.padding(.top, 24).padding(.bottom, 8)
    }

    private func refreshDailyFeaturedSaint() {
        guard !featuredSaintCatalog.isEmpty else { return }
        let preferences = UserDefaults.standard
        let today = featuredSaintDay(Date())
        let selected = selectDailyFeaturedSaint(featuredSaintCatalog, today: today,
            savedDay: preferences.string(forKey: "home.featuredSaint.day"),
            savedID: preferences.string(forKey: "home.featuredSaint.id"))
        featuredSaint = selected
        if let selected {
            preferences.set(today, forKey: "home.featuredSaint.day")
            preferences.set(selected.id, forKey: "home.featuredSaint.id")
            if let data = try? JSONEncoder().encode(selected) { preferences.set(data, forKey: "home.featuredSaint.cached") }
        }
    }

    private func refreshInbox() async {
        await inbox.load(api: environment.apiClient, token: await accountStore.authorizationToken())
    }

    private func loadDailyReadingsURL() async {
        do {
            if let liturgicalDay = try await environment.contentRepository.fetchLiturgicalDay(for: Date()),
               let localized = localization.language.localizedDailyReadingsURL(
                   from: liturgicalDay.readingURL?.absoluteString
               ) {
                dailyReadingsURLOverride = localized
            } else {
                dailyReadingsURLOverride = localization.language.dailyReadingsLandingURL
            }
        } catch {
            dailyReadingsURLOverride = localization.language.dailyReadingsLandingURL
        }
    }
}

struct LanguagePickerSheet: View {
    @EnvironmentObject private var localization: LocalizationManager
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            AppBackdrop()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(localization.t("home.chooseLanguage"))
                        .font(AppTheme.rounded(24, weight: .bold)).foregroundStyle(.white)
                        .padding(.bottom, 4)
                    ForEach(AppLanguage.allCases) { language in
                        Button {
                            localization.language = language
                            dismiss()
                        } label: {
                            HStack {
                                Text(language.displayName).font(AppTheme.rounded(17, weight: .semibold))
                                Spacer()
                                if language == localization.language { Image(systemName: "checkmark").foregroundStyle(AppTheme.tabActive) }
                            }
                            .foregroundStyle(.white).padding(.horizontal, 18).padding(.vertical, 16)
                            .frame(maxWidth: .infinity, minHeight: 56)
                            .background(language == localization.language ? Color(hex: "#245C73") : AppTheme.cardBackground)
                            .clipShape(RoundedRectangle(cornerRadius: 18))
                            .overlay(RoundedRectangle(cornerRadius: 18).stroke(AppTheme.tabBorder, lineWidth: 1))
                        }.buttonStyle(.plain)
                    }
                }.padding(.horizontal, 16).padding(.top, 24).padding(.bottom, 24)
            }
        }
    }
}

private struct HomeAction {
    let title: String
    let subtitle: String
    let icon: String
    let tint: Color
    let illustrationAssetName: String
    let action: () -> Void
}

struct HomeView_Previews: PreviewProvider {
    static var previews: some View {
        HomeView(environment: .local())
    }
}

/// Sentinel pages at both ends make manual swipes and automatic advances loop forward.
private struct HomeFeaturedCarousel: View {
    let actions: [HomeAction]
    let featuredSaint: Saint?
    let onOpenSaint: (Saint) -> Void
    let isObscured: Bool
    @EnvironmentObject private var localization: LocalizationManager
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var voiceOverEnabled
    @ScaledMetric(relativeTo: .body) private var heroHeight: CGFloat = 470
    @GestureState private var isDragging = false
    @State private var position = 1
    @State private var isPaused = false
    @State private var isVisible = false

    private var pageCount: Int { actions.count + 1 + (featuredSaint == nil ? 0 : 1) }
    private var selectedPage: Int { logicalPage(position) }
    private func logicalPage(_ position: Int) -> Int { (position - 1 + pageCount) % pageCount }
    private func title(for page: Int) -> String {
        if page == 0 { return localization.t("home.welcome") }
        if page == 1, let featuredSaint {
            return featuredSaint.displayName(locale: localization.language.contentLocale)
        }
        return actions[page - 1 - (featuredSaint == nil ? 0 : 1)].title
    }
    private var playbackKey: String {
        "\(position)-\(isPaused)-\(isVisible)-\(scenePhase)-\(isObscured)-\(isDragging)-\(reduceMotion)-\(voiceOverEnabled)"
    }

    var body: some View {
        VStack(spacing: 0) {
            TabView(selection: $position) {
                ForEach(0..<(pageCount + 2), id: \.self) { index in
                    Group {
                        if logicalPage(index) == 0 {
                            HomeWelcomeSlide()
                        } else if logicalPage(index) == 1, let featuredSaint {
                            FeaturedSaintSlide(
                                saint: featuredSaint,
                                name: featuredSaint.displayName(locale: localization.language.contentLocale),
                                openLabel: localization.t("calendar.openDetails")
                            ) { onOpenSaint(featuredSaint) }
                        } else {
                            HomeHeroSlide(action: actions[logicalPage(index) - 1 - (featuredSaint == nil ? 0 : 1)], openLabel: localization.t("calendar.openDetails"))
                        }
                    }
                    .tag(index)
                    .accessibilityHidden(logicalPage(index) != selectedPage)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .frame(height: heroHeight)
            .simultaneousGesture(DragGesture(minimumDistance: 10).updating($isDragging) { _, state, _ in state = true })

            GeometryReader { controls in
                ZStack {
                    HStack(spacing: 0) {
                        ForEach(0..<pageCount, id: \.self) { index in
                            Button {
                                withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.35)) { position = index + 1 }
                            } label: {
                                Capsule()
                                    .fill(Color.white.opacity(selectedPage == index ? 0.95 : 0.25))
                                    .frame(width: selectedPage == index ? 20 : 5, height: 5)
                                    .frame(maxWidth: .infinity, minHeight: 48)
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(title(for: index))
                            .accessibilityValue("\(index + 1) / \(pageCount)")
                            .accessibilityAddTraits(selectedPage == index ? .isSelected : [])
                        }
                    }
                    .frame(width: max(0, min(CGFloat(pageCount) * 44, controls.size.width - 128)))
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    Button {
                        isPaused.toggle()
                    } label: {
                        Image(systemName: isPaused ? "play.fill" : "pause.fill")
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundStyle(Color.white.opacity(0.6))
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(localization.t(isPaused ? "home.resumeCarousel" : "home.pauseCarousel"))
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .trailing)
                    .padding(.trailing, 12)
                }
            }
            .frame(height: 56)
        }
        .onAppear { isVisible = true }
        .onDisappear { isVisible = false }
        .task(id: position) {
            guard position == 0 || position == pageCount + 1 else { return }
            let boundary = position
            do { try await Task.sleep(nanoseconds: reduceMotion ? 0 : 400_000_000) } catch { return }
            guard position == boundary else { return }
            var transaction = Transaction()
            transaction.disablesAnimations = true
            withTransaction(transaction) { position = boundary == 0 ? pageCount : 1 }
        }
        .task(id: playbackKey) {
            guard isVisible, scenePhase == .active, !isPaused, !isObscured,
                  !isDragging, !reduceMotion, !voiceOverEnabled else { return }
            do { try await Task.sleep(nanoseconds: 7_000_000_000) } catch { return }
            withAnimation(.easeInOut(duration: 0.4)) { position += 1 }
        }
    }
}

private extension HomeAction {
    var editorialAsset: String {
        switch illustrationAssetName {
        case "HomeCardRosary": return "HomeEditorialRosaryV2"
        case "HomeCardIntentions": return "HomeEditorialIntentionsV2"
        case "HomeCardPrayers": return "HomeEditorialPrayersV2"
        case "HomeCardSaints": return "HomeEditorialPatronageV2"
        default: return "HomeEditorialScripture"
        }
    }
}

private struct HomeEditorialBackground: View {
    let asset: String

    var body: some View {
        GeometryReader { proxy in
            Image(asset)
                .resizable().scaledToFill()
                .frame(width: proxy.size.width, height: proxy.size.height)
                .clipped()
                .mask {
                    LinearGradient(
                        stops: [.init(color: .clear, location: 0),
                                .init(color: .white, location: 0.22),
                                .init(color: .white.opacity(0.2), location: 0.73),
                                .init(color: .clear, location: 1)],
                        startPoint: .top, endPoint: .bottom
                    )
                }
        }
        .accessibilityHidden(true)
    }
}

private struct HomeWelcomeSlide: View {
    @EnvironmentObject private var localization: LocalizationManager

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Spacer()
            Text(localization.t("home.eyebrow"))
                .font(.caption.weight(.medium))
                .padding(.horizontal, 9).padding(.vertical, 5)
                .background(.white.opacity(0.18), in: RoundedRectangle(cornerRadius: 5))
            Text(localization.t("home.welcome"))
                .font(.system(.title, weight: .bold))
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            Text(localization.t("home.connect"))
                .font(.body)
                .foregroundStyle(Color.white.opacity(0.85))
        }
        .foregroundStyle(Color.white)
        .padding(.horizontal, 24)
        .padding(.bottom, 16)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading)
        .background { HomeEditorialBackground(asset: "HomeEditorialWelcome") }
    }
}

private struct HomeHeroSlide: View {
    let action: HomeAction
    let openLabel: String

    var body: some View {
        Button(action: action.action) {
            VStack(alignment: .leading, spacing: 12) {
                Spacer()
                Image(systemName: "arrow.right")
                    .font(.system(size: 23, weight: .semibold))
                    .foregroundStyle(AppTheme.tabBarSurface)
                    .frame(width: 60, height: 60)
                    .background(.white, in: Circle())
                    .frame(maxWidth: .infinity)
                Spacer()
                Text(action.subtitle)
                    .font(.caption.weight(.medium))
                    .padding(.horizontal, 9).padding(.vertical, 5)
                    .background(.white.opacity(0.18), in: RoundedRectangle(cornerRadius: 5))
                Text(action.title)
                    .font(.system(.title, weight: .bold))
                    .fixedSize(horizontal: false, vertical: true)
                Text(openLabel)
                    .font(.body)
                    .foregroundStyle(Color.white.opacity(0.85))
            }
            .foregroundStyle(Color.white)
            .padding(.horizontal, 24)
            .padding(.top, 90)
            .padding(.bottom, 16)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading)
            .background { HomeEditorialBackground(asset: action.editorialAsset) }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(action.title). \(action.subtitle)")
        .accessibilityHint(openLabel)
    }
}


private struct HomeCarouselVisibilityKey: PreferenceKey {
    static var defaultValue = true
    static func reduce(value: inout Bool, nextValue: () -> Bool) { value = nextValue() }
}

private struct SleepStoryPlayer: View {
    let story: SleepStory
    @State private var player: AVPlayer?
    @Environment(\.scenePhase) private var scenePhase
    var body: some View {
        VStack(spacing: 20) {
            Text(story.title).font(.title2.bold()).foregroundStyle(.white)
            if story.kind == "scripture" {
                Text([story.scriptureReference ?? "", story.bibleTranslation ?? ""].filter { !$0.isEmpty }.joined(separator: " · "))
                    .foregroundStyle(AppTheme.tabInactive)
            }
            VideoPlayer(player: player).frame(minHeight: 180)
        }
        .padding(24).frame(maxWidth: .infinity, maxHeight: .infinity).background(AppTheme.tabBarSurface)
        .onAppear {
            guard let url = URL(string: story.audioUrl), url.scheme == "https" else { return }
            player = AVPlayer(url: url)
            player?.play()
        }
        .onDisappear { player?.pause(); player = nil }
        .onChange(of: scenePhase) { if $0 != .active { player?.pause() } }
    }
}

private struct FeaturedSaintSlide: View {
    let saint: Saint
    let name: String
    let openLabel: String
    let onOpen: () -> Void

    var body: some View {
        Button(action: onOpen) {
            VStack(alignment: .leading, spacing: 12) {
                Spacer()
                Image(systemName: "arrow.right")
                    .font(.system(size: 23, weight: .semibold))
                    .foregroundStyle(AppTheme.tabBarSurface)
                    .frame(width: 60, height: 60)
                    .background(.white, in: Circle())
                    .frame(maxWidth: .infinity)
                Spacer()
                FeaturedSaintBadge()
                Text(name).font(.system(.title, weight: .bold))
                    .fixedSize(horizontal: false, vertical: true)
                Text(openLabel).font(.body).foregroundStyle(.white.opacity(0.85))
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 24).padding(.top, 90).padding(.bottom, 16)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading)
            .background {
                GeometryReader { proxy in
                    let side = min(proxy.size.width - 24, proxy.size.height * 0.72)
                    AsyncImage(url: saint.imageURL) { image in
                        image.resizable().scaledToFit()
                    } placeholder: { Color.clear }
                    .frame(width: side, height: side)
                    .background {
                        RoundedRectangle(cornerRadius: 14)
                            .stroke(AppTheme.glowGold.opacity(0.65), lineWidth: 3).blur(radius: 9)
                    }
                    .overlay {
                        RoundedRectangle(cornerRadius: 14)
                            .stroke(AppTheme.glowGold.opacity(0.55), lineWidth: 1)
                    }
                    .mask {
                        RoundedRectangle(cornerRadius: 14).fill(.white).blur(radius: 5)
                    }
                    .mask(LinearGradient(stops: [
                        .init(color: .clear, location: 0), .init(color: .white, location: 0.08),
                        .init(color: .white, location: 0.8), .init(color: .clear, location: 1)
                    ], startPoint: .top, endPoint: .bottom))
                    .mask(LinearGradient(stops: [
                        .init(color: .clear, location: 0), .init(color: .white, location: 0.04),
                        .init(color: .white, location: 0.96), .init(color: .clear, location: 1)
                    ], startPoint: .leading, endPoint: .trailing))
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                }
                .accessibilityHidden(true)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(name)
        .accessibilityHint(openLabel)
    }
}

private struct FeaturedSaintBadge: View {
    @EnvironmentObject private var localization: LocalizationManager
    var body: some View {
        Label(localization.t("home.featuredSaint"), systemImage: "sparkles")
            .font(.caption.weight(.medium)).foregroundStyle(AppTheme.glowGold)
            .padding(.horizontal, 9).padding(.vertical, 5)
            .background(AppTheme.glowGold.opacity(0.08), in: RoundedRectangle(cornerRadius: 5))
            .overlay(RoundedRectangle(cornerRadius: 5).strokeBorder(AppTheme.glowGold.opacity(0.6), lineWidth: 1))
            .accessibilityIdentifier("home.featured-saint-badge")
    }
}
