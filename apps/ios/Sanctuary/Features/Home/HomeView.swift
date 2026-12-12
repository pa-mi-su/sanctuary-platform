import SwiftUI
import AVKit
import Combine
import UIKit

struct HomeView: View {
    let environment: AppEnvironment
    var isActive = true
    var onOpenSleepAccount: (AccountAccessRequest.Destination) -> Void = { _ in }
    @EnvironmentObject private var accountStore: AccountSessionStore
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var inbox = AnnouncementInboxStore()
    @State private var showInbox = false
    @State private var inboxDestination: URL?
    @EnvironmentObject private var localization: LocalizationManager

    @State private var sleepCatalogScope: String?
    @State private var sleepStories: [SleepStory] = []
    @State private var sleepScripture: [SleepStory] = []
    @State private var selectedSleepStory: SleepStory?
    @State private var pendingSleepAccountAccess: AccountAccessRequest.Destination?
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
    @State private var homeDay = featuredSaintDay(Date())
    @State private var recommendedPrayer: Prayer?
    @State private var recommendationDay: String?
    @State private var selectedRosary: Prayer?

    private func completeSleepAccountHandoff() {
        guard let destination = pendingSleepAccountAccess else { return }
        pendingSleepAccountAccess = nil
        onOpenSleepAccount(destination)
    }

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
                illustrationAssetName: "HomeCardDailyReadings", openLabelKey: "home.readReadings"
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

    private var carouselActions: [HomeAction] {
        var actions = primaryActions
        guard recommendationDay == homeDay, let prayer = recommendedPrayer else { return actions }
        let rosary = actions[4]
        actions[4] = HomeAction(title: localization.t("home.todayRosary"), subtitle: localization.t(prayer.slug),
            icon: rosary.icon, tint: rosary.tint, illustrationAssetName: rosary.illustrationAssetName, openLabelKey: "home.prayRosary") {
            if recommendationDay == featuredSaintDay(Date()) { selectedRosary = prayer }
            else { showRosarySearch = true }
        }
        return actions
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
                                actions: carouselActions,
                                featuredSaint: featuredSaint,
                                onOpenSaint: { selectedFeaturedSaint = $0 },
                                isObscured: selectedSleepStory != nil || !isActive || selectedFeaturedSaint != nil || showInbox || !heroVisible || showPrayersSearch || showRosarySearch || showIntentionsSearch
                                    || showPatronageSearch || showDailyReadings || selectedRosary != nil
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
                            featureShelf(localization.t("home.routines"), actions: [primaryActions[4], primaryActions[1]], width: contentWidth)
                        }
                        .frame(maxWidth: contentWidth)
                        .padding(.bottom, 16)
                    }
                    .coordinateSpace(name: "homeScroll")
                    .onPreferenceChange(HomeCarouselVisibilityKey.self) { heroVisible = $0 }
                }
            }
            .task(id: "\(homeDay)-\(localization.language)-\(featuredClockRevision)") {
                await loadDailyHomeContent()
            }
            .fullScreenCover(item: $selectedRosary) { prayer in
                NavigationStack { PrayerDetailView(contentRepository: environment.contentRepository, prayer: prayer, onClose: { selectedRosary = nil }) }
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
                    homeDay = featuredSaintDay(Date())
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
            .task(id: "\(localization.language.rawValue)-\(accountStore.isAuthenticated)-\(accountStore.profile?.userID ?? "")-\(isActive)") {
                let scope = "\(localization.language.rawValue)-\(accountStore.isAuthenticated)-\(accountStore.profile?.userID ?? "")"
                if sleepCatalogScope != scope {
                    sleepStories = []; sleepScripture = []; selectedSleepStory = nil
                    sleepCatalogScope = scope
                }
                guard isActive else { selectedSleepStory = nil; return }
                let token = accountStore.isAuthenticated ? await accountStore.authorizationToken() : nil
                async let stories = try? environment.apiClient.listSleepStories(locale: localization.language.contentLocale, token: token)
                async let scripture = try? environment.apiClient.listSleepStories(locale: localization.language.contentLocale, kind: "scripture", token: token)
                let loadedStories = await stories
                let loadedScripture = await scripture
                guard !Task.isCancelled, sleepCatalogScope == scope else { return }
                if let loadedStories { sleepStories = loadedStories.filter { $0.kind != "scripture" } }
                if let loadedScripture { sleepScripture = loadedScripture.filter { $0.kind == "scripture" } }
            }
            .task(id: (sleepStories + sleepScripture).map(\.imageUrl)) {
                await SleepCoverCache.shared.prefetch((sleepStories + sleepScripture).compactMap { URL(string: $0.imageUrl) })
            }
            .fullScreenCover(item: $selectedSleepStory, onDismiss: completeSleepAccountHandoff) { story in
                SleepStoryPlayer(story: story, environment: environment) { destination in
                    pendingSleepAccountAccess = destination
                    selectedSleepStory = nil
                }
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
                                if action.illustrationAssetName == "HomeCardDailyReadings" {
                                    Text(action.subtitle).font(.caption).foregroundStyle(AppTheme.tabInactive)
                                        .fixedSize(horizontal: false, vertical: true).multilineTextAlignment(.leading)
                                }
                            }
                            .frame(width: min(240, max(156, width * 0.56)), alignment: .leading)
                            .contentShape(Rectangle())
                        }.buttonStyle(.plain)
                    }
                }.padding(.horizontal, 20)
            }
        }.padding(.top, 24).padding(.bottom, 8)
    }

    private func sleepShelf(width: CGFloat) -> some View {
        let stories = sleepStories + sleepScripture
        return VStack(alignment: .leading, spacing: 14) {
            Text(localization.t("home.sleepStories")).font(.title2.bold()).foregroundStyle(.white).padding(.horizontal, 20)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 14) {
                    ForEach(Array(stories.enumerated()), id: \.element.id) { index, story in
                        Button { selectedSleepStory = story } label: {
                            VStack(alignment: .leading, spacing: 10) {
                                Group {
                                    if let url = URL(string: story.imageUrl), url.scheme == "https" {
                                        SleepCoverImage(url: url, contentMode: .fill)
                                    } else {
                                        AppTheme.cardBackgroundSoft.overlay { Image(systemName: "moon.stars").foregroundStyle(AppTheme.glowGold) }
                                    }
                                }
                                .frame(width: min(240, max(156, width * 0.56)), height: min(156, max(104, width * 0.36)))
                                .clipped().clipShape(RoundedRectangle(cornerRadius: 16))
                                Text(story.title).font(.subheadline.weight(.bold)).foregroundStyle(.white)
                                    .multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true)
                                Text(localization.t("sleep.originalStory"))
                                    .font(.caption).foregroundStyle(AppTheme.tabInactive)
                                if let reference = story.scriptureReference, !reference.isEmpty {
                                    Text(reference)
                                        .font(.caption).foregroundStyle(AppTheme.tabInactive)
                                }
                                if story.availability == "coming_soon" {
                                    Text(localization.t("home.comingSoon"))
                                        .font(.caption).foregroundStyle(AppTheme.tabInactive)
                                }
                            }.frame(width: min(240, max(156, width * 0.56)), alignment: .leading)
                        }.buttonStyle(.plain)
                    }
                    if stories.isEmpty { Text(localization.t("sleep.empty")).foregroundStyle(AppTheme.tabInactive).padding(.vertical, 12) }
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

    private func loadDailyHomeContent() async {
        let date = Date()
        let day = featuredSaintDay(date)
        do {
            let result = try await environment.contentRepository.fetchLiturgicalDay(for: date)
            guard !Task.isCancelled, day == featuredSaintDay(Date()) else { return }
            if let liturgicalDay = result,
               let localized = localization.language.localizedDailyReadingsURL(
                   from: liturgicalDay.readingURL?.absoluteString
               ) {
                dailyReadingsURLOverride = localized
            } else {
                dailyReadingsURLOverride = localization.language.dailyReadingsLandingURL
            }
            let prayer: Prayer?
            if let result, featuredSaintDay(result.date) == day, let slug = result.rosaryPrayerSlug {
                prayer = try? await environment.contentRepository.fetchPrayer(slug: slug, locale: localization.language.contentLocale)
            } else { prayer = nil }
            guard !Task.isCancelled, day == featuredSaintDay(Date()) else { return }
            recommendedPrayer = prayer
            recommendationDay = day
        } catch {
            guard !Task.isCancelled else { return }
            if recommendationDay != day { recommendedPrayer = nil }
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
    var openLabelKey = "home.browse"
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
    @State private var isDragging = false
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
            HomeDirectionalPager(position: $position, isDragging: $isDragging, count: pageCount + 2) { width in
                AnyView(HStack(spacing: 0) {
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
                            let action = actions[logicalPage(index) - 1 - (featuredSaint == nil ? 0 : 1)]
                            HomeHeroSlide(action: action, openLabel: localization.t(action.openLabelKey))
                        }
                    }
                    .frame(width: width, height: heroHeight)
                    .accessibilityHidden(logicalPage(index) != selectedPage)
                }
                }.environmentObject(localization).environment(\.colorScheme, .dark))
            }
            .frame(height: heroHeight)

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

/// The pager declines vertical pans before recognition so its enclosing Home scroll
/// view can handle a swipe beginning anywhere on a slide (including its buttons).
private final class HomePagingScrollView: UIScrollView {
    override func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        if gestureRecognizer === panGestureRecognizer {
            let velocity = panGestureRecognizer.velocity(in: self)
            return abs(velocity.x) > abs(velocity.y)
        }
        return super.gestureRecognizerShouldBegin(gestureRecognizer)
    }
}

private struct HomeDirectionalPager: UIViewControllerRepresentable {
    @Binding var position: Int
    @Binding var isDragging: Bool
    let count: Int
    let content: (CGFloat) -> AnyView

    func makeUIViewController(context: Context) -> HomePagerController { HomePagerController() }
    func updateUIViewController(_ controller: HomePagerController, context: Context) {
        controller.selectionChanged = { position = $0 }
        controller.dragChanged = { isDragging = $0 }
        controller.update(count: count, position: position, animated: context.transaction.animation != nil, content: content)
    }
}

private final class HomePagerController: UIViewController, UIScrollViewDelegate {
    private let scroll = HomePagingScrollView()
    private let host = UIHostingController(rootView: AnyView(EmptyView()))
    private var render: ((CGFloat) -> AnyView)?
    private var pages = 1
    private var selection = 1
    private var lastWidth: CGFloat = 0
    private var contentWidth: NSLayoutConstraint?
    var selectionChanged: ((Int) -> Void)?
    var dragChanged: ((Bool) -> Void)?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
        scroll.backgroundColor = .clear
        scroll.isPagingEnabled = true
        scroll.isDirectionalLockEnabled = true
        scroll.alwaysBounceVertical = false
        scroll.showsHorizontalScrollIndicator = false
        scroll.contentInsetAdjustmentBehavior = .never
        scroll.delegate = self
        scroll.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(scroll)
        addChild(host)
        host.view.backgroundColor = .clear
        host.view.translatesAutoresizingMaskIntoConstraints = false
        scroll.addSubview(host.view)
        host.didMove(toParent: self)
        NSLayoutConstraint.activate([
            scroll.leadingAnchor.constraint(equalTo: view.leadingAnchor), scroll.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            scroll.topAnchor.constraint(equalTo: view.topAnchor), scroll.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            host.view.leadingAnchor.constraint(equalTo: scroll.contentLayoutGuide.leadingAnchor), host.view.trailingAnchor.constraint(equalTo: scroll.contentLayoutGuide.trailingAnchor),
            host.view.topAnchor.constraint(equalTo: scroll.contentLayoutGuide.topAnchor), host.view.bottomAnchor.constraint(equalTo: scroll.contentLayoutGuide.bottomAnchor),
            host.view.heightAnchor.constraint(equalTo: scroll.frameLayoutGuide.heightAnchor)
        ])
    }
    func update(count: Int, position: Int, animated: Bool, content: @escaping (CGFloat) -> AnyView) {
        loadViewIfNeeded()
        render = content
        selection = min(max(0, position), count - 1)
        if pages != count || contentWidth == nil {
            pages = count
            contentWidth?.isActive = false
            contentWidth = host.view.widthAnchor.constraint(equalTo: scroll.frameLayoutGuide.widthAnchor, multiplier: CGFloat(count))
            contentWidth?.isActive = true
        }
        if view.bounds.width > 0 { host.rootView = content(view.bounds.width) }
        view.layoutIfNeeded()
        if !scroll.isDragging && !scroll.isDecelerating {
            let target = CGFloat(selection) * scroll.bounds.width
            if abs(scroll.contentOffset.x - target) > 0.5 { scroll.setContentOffset(CGPoint(x: target, y: 0), animated: animated) }
        }
    }
    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        let width = scroll.bounds.width
        guard width > 0, width != lastWidth else { return }
        lastWidth = width
        if let render { host.rootView = render(width) }
        scroll.setContentOffset(CGPoint(x: CGFloat(selection) * width, y: 0), animated: false)
    }
    func scrollViewWillBeginDragging(_ scrollView: UIScrollView) { dragChanged?(true) }
    func scrollViewDidEndDragging(_ scrollView: UIScrollView, willDecelerate decelerate: Bool) { if !decelerate { finish() } }
    func scrollViewDidEndDecelerating(_ scrollView: UIScrollView) { finish() }
    func scrollViewDidEndScrollingAnimation(_ scrollView: UIScrollView) { finish() }
    private func finish() {
        guard scroll.bounds.width > 0 else { return }
        let page = min(pages - 1, max(0, Int((scroll.contentOffset.x / scroll.bounds.width).rounded())))
        selection = page
        selectionChanged?(page)
        dragChanged?(false)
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
    let environment: AppEnvironment
    let onUnlock: (AccountAccessRequest.Destination) -> Void
    @EnvironmentObject private var accountStore: AccountSessionStore
    @EnvironmentObject private var localization: LocalizationManager
    @Environment(\.dismiss) private var dismiss
    @State private var nowPlaying: NarrationNowPlaying?
    @State private var showUnlock = false
    @AccessibilityFocusState private var playButtonFocused: Bool
    @State private var detail: SleepStory?
    @State private var player: AVPlayer?
    @State private var speed: Float = 1
    @State private var audioSession = MediaPlaybackSession()
    @State private var playing = false
    @State private var progress = 0.0
    @State private var duration = 0.0
    @State private var seeking = false
    @State private var failed = false
    @State private var retry = 0
    private var current: SleepStory { detail ?? story }
    private func clock(_ seconds: Double) -> String { let value = Int(max(0, seconds)); return String(format: "%d:%02d", value / 60, value % 60) }
    var body: some View {
        ZStack {
            storyContent
                .blur(radius: showUnlock ? 6 : 0)
                .allowsHitTesting(!showUnlock)
                .accessibilityHidden(showUnlock)

            if showUnlock {
                AccountUnlockPrompt(
                    onSignIn: { openAccount(.login) },
                    onRegister: { openAccount(.register) },
                    onDismiss: dismissUnlock
                )
            }
        }
        .leftEdgeSwipeBack {
            if showUnlock { dismissUnlock() }
            else { dismiss() }
        }
        .task(id: "\(retry)-\(accountStore.isAuthenticated)") {
            failed = false
            guard accountStore.isAuthenticated, let token = await accountStore.authorizationToken() else { return }
            do {
                let loaded = try await environment.apiClient.sleepStoryDetail(slug: story.slug, locale: localization.language.contentLocale, token: token)
                guard !Task.isCancelled, accountStore.isAuthenticated else { return }
                detail = loaded
                if loaded.isPlayable, let url = URL(string: loaded.audioUrl) {
                    closePlayback()
                    let item = AVPlayerItem(url: url)
                    item.audioTimePitchAlgorithm = .timeDomain
                    let narration = AVPlayer(playerItem: item)
                    narration.setStorySpeed(speed, playing: false)
                    player = narration
                    progress = 0
                    duration = 0
                }
            } catch { if !Task.isCancelled { failed = true } }
        }
        .onReceive(Timer.publish(every: 1, on: .main, in: .common).autoconnect()) { _ in
            guard let player else { return }
            let length = player.currentItem?.duration.seconds ?? 0
            if length.isFinite { duration = max(0, length) }
            let position = player.currentTime().seconds
            if !seeking && position.isFinite { progress = max(0, position) }
            if player.currentItem?.status == .failed { failed = true; pausePlayback() }
            if duration > 0 && progress >= duration { pausePlayback() }
        }
        .onChange(of: accountStore.isAuthenticated) { if !$0 { closePlayback(); detail = nil } else { showUnlock = false } }
        .onChange(of: speed) { rate in
            player?.setStorySpeed(rate, playing: playing)
        }
        .onReceive(NotificationCenter.default.publisher(for: AVAudioSession.interruptionNotification).receive(on: RunLoop.main)) { notification in
            if let raw = notification.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
               AVAudioSession.InterruptionType(rawValue: raw) == .began {
                pausePlayback()
            }
        }
        .onDisappear { closePlayback() }
    }

    private var storyContent: some View {
        ZStack {
            AppBackdrop()
            GeometryReader { viewport in
                ScrollView {
                    VStack(alignment: .leading, spacing: 20) {
                        // Keep the cover clear of the pinned Back button.
                        Color.clear.frame(height: 52).accessibilityHidden(true)
                        SleepCoverImage(url: URL(string: story.imageUrl), contentMode: .fit)
                            .frame(width: max(0, min(viewport.size.width, 760) - 40), height: min(360, max(0, min(viewport.size.width, 760) - 40) / 1.5))
                        Text(localization.t("sleep.originalStory"))
                            .font(.caption.bold()).foregroundStyle(AppTheme.glowGold)
                        Text(current.title).font(.largeTitle.bold()).fixedSize(horizontal: false, vertical: true)
                        if let description = current.description, !description.isEmpty { Text(description).foregroundStyle(AppTheme.tabInactive) }
                        if let reference = current.scriptureReference, !reference.isEmpty {
                            Text(reference).foregroundStyle(AppTheme.tabInactive)
                        }
                        if !accountStore.isAuthenticated {
                            Button { showUnlock = true } label: {
                                Label(localization.t("sleep.playSession"), systemImage: "play.fill").font(.headline)
                                    .frame(maxWidth: .infinity, minHeight: 52)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(.white)
                            .foregroundStyle(AppTheme.gradientTop)
                            .accessibilityFocused($playButtonFocused)
                            .accessibilityIdentifier("sleep.playSession")
                            Text(localization.t("sleep.unlockBody")).font(.subheadline).foregroundStyle(AppTheme.tabInactive)
                        } else if current.isPlayable {
                            VStack(spacing: 16) {
                                HStack(spacing: 28) {
                                    Button { player?.seek(to: CMTime(seconds: max(0, progress - 15), preferredTimescale: 600)) } label: { Image(systemName: "gobackward.15").font(.title) }.accessibilityLabel(localization.t("sleep.back15"))
                                    Button { if playing { pausePlayback() } else { startPlayback() } } label: {
                                        Image(systemName: playing ? "pause.fill" : "play.fill").font(.title).foregroundStyle(AppTheme.gradientTop).frame(width: 68, height: 68).background(.white, in: Circle())
                                    }.accessibilityLabel(localization.t(playing ? "home.pauseAudio" : "home.playAudio"))
                                    Button { player?.seek(to: CMTime(seconds: min(duration, progress + 15), preferredTimescale: 600)) } label: { Image(systemName: "goforward.15").font(.title) }.accessibilityLabel(localization.t("sleep.forward15"))
                                }.frame(maxWidth: .infinity)
                                Slider(value: $progress, in: 0...max(1, duration), onEditingChanged: { editing in
                                    seeking = editing; if !editing { player?.seek(to: CMTime(seconds: progress, preferredTimescale: 600)) }
                                }).accessibilityLabel(localization.t("sleep.progress"))
                                HStack { Text(clock(progress)); Spacer(); Text(clock(duration)) }.font(.caption.monospacedDigit()).foregroundStyle(AppTheme.tabInactive)
                            }.padding(20).background(AppTheme.cardBackgroundSoft, in: RoundedRectangle(cornerRadius: 20))
                        } else {
                            Label(localization.t("home.comingSoon"), systemImage: "headphones").font(.headline).foregroundStyle(AppTheme.glowGold)
                            Text(localization.t("sleep.audioPending")).foregroundStyle(AppTheme.tabInactive)
                        }
                        if failed { Button(localization.t("sleep.retry")) { retry += 1 }.buttonStyle(.bordered) }
                        if accountStore.isAuthenticated, let transcript = detail?.transcript, !transcript.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            let title = localization.t(current.kind == "scripture" ? "sleep.scriptureText" : "sleep.storyText")
                            let suffix = current.transcriptLanguage == "en" && localization.language != .en ? " · " + localization.t("sleep.englishLabel") : ""
                            VStack(alignment: .leading, spacing: 12) {
                                Text(title + suffix).font(.title2.bold()).accessibilityAddTraits(.isHeader)
                                Text(transcript).font(.body).lineSpacing(7).textSelection(.enabled)
                            }.frame(maxWidth: .infinity, alignment: .leading)
                        } else if accountStore.isAuthenticated && detail == nil && !failed { ProgressView().tint(.white) }
                    }.padding(20).frame(width: min(viewport.size.width, 760), alignment: .leading)
                        .frame(maxWidth: .infinity)
                }
                .overlay(alignment: .topLeading) {
                    FloatingBackButton { dismiss() }
                        .accessibilityLabel(localization.t("common.back"))
                        .accessibilityIdentifier("sleep.back")
                        .padding(.leading, max(16, (viewport.size.width - 760) / 2 + 16))
                        .padding(.top, 8)
                }
                .overlay(alignment: .topTrailing) {
                    if accountStore.isAuthenticated && current.isPlayable {
                        NarrationSpeedMenu(language: localization.language.rawValue, speed: $speed)
                            .accessibilityIdentifier("sleep.speed")
                            .padding(.trailing, max(16, (viewport.size.width - 760) / 2 + 16))
                            .padding(.top, 8)
                    }
                }
            }
        }.foregroundStyle(.white).tint(AppTheme.glowBlue)
    }

    private func dismissUnlock() {
        showUnlock = false
        playButtonFocused = true
    }

    private func openAccount(_ destination: AccountAccessRequest.Destination) {
        showUnlock = false
        onUnlock(destination)
    }

    private func startPlayback() {
        guard accountStore.isAuthenticated, let player, player.currentItem?.status != .failed else { failed = true; return }
        do {
            try audioSession.activate()
            if nowPlaying == nil {
                nowPlaying = NarrationNowPlaying(player: player, title: current.title, play: startPlayback, pause: pausePlayback)
            }
            if duration > 0 && player.currentTime().seconds >= duration { player.seek(to: .zero) }
            player.play()
            playing = true
        } catch {
            failed = true
            playing = false
            audioSession.deactivate()
        }
    }

    private func pausePlayback() {
        player?.pause()
        playing = false
        audioSession.deactivate()
    }

    private func closePlayback() {
        pausePlayback()
        nowPlaying?.close()
        nowPlaying = nil
        player = nil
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
