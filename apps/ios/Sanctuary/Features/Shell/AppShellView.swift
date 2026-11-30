import SwiftUI
import UIKit

enum AppTab: Hashable {
    case home
    case novenas
    case liturgical
    case saints
    case me
}

struct AppShellView: View {
    let environment: AppEnvironment
    @Environment(\.scenePhase) private var scenePhase
    @ObservedObject private var push = PushNotifications.shared
    @State private var selectedTab: AppTab = .home
    @State private var bottomBarHidden = false
    @State private var keyboardVisible = false
    @State private var showAnnouncement = false
    @State private var announcementID: String?
    @State private var announcementDestination: URL?
    @StateObject private var inbox = AnnouncementInboxStore()
    @State private var sharedContentLink: SharedContentLink?
    @StateObject private var localization: LocalizationManager
    @StateObject private var accountStore: AccountSessionStore
    @StateObject private var progressStore: UserProgressStore

    init(environment: AppEnvironment) {
        self.environment = environment
        let accountStore = AccountSessionStore(
            apiClient: environment.apiClient,
            platformConfiguration: environment.platformConfiguration
        )
        _localization = StateObject(wrappedValue: LocalizationManager())
        _accountStore = StateObject(wrappedValue: accountStore)
        _progressStore = StateObject(
            wrappedValue: UserProgressStore(
                userProgressRepository: environment.makeUserProgressRepository(sessionStore: accountStore)
            )
        )
    }

    var body: some View {
        TabView(selection: $selectedTab) {
            HomeView(environment: environment)
                .tag(AppTab.home)
                .tabItem {
                    Label(localization.t("tab.home"), systemImage: "house.fill")
                }

            LazyTabContent(activeTab: $selectedTab, tab: .novenas) {
                NovenasCalendarView(environment: environment)
            }
                .tag(AppTab.novenas)
                .tabItem {
                    Label(localization.t("tab.novenas"), systemImage: "calendar.badge.clock")
                }

            LazyTabContent(activeTab: $selectedTab, tab: .liturgical) {
                LiturgicalCalendarView(environment: environment)
            }
                .tag(AppTab.liturgical)
                .tabItem {
                    Label(localization.t("tab.liturgical"), systemImage: "calendar.badge.clock")
                }

            LazyTabContent(activeTab: $selectedTab, tab: .saints) {
                SaintsCalendarView(environment: environment)
            }
                .tag(AppTab.saints)
                .tabItem {
                    Label(localization.t("tab.saints"), systemImage: "calendar.badge.clock")
                }

            LazyTabContent(activeTab: $selectedTab, tab: .me) {
                MeView(environment: environment)
            }
                .tag(AppTab.me)
                .tabItem {
                    Label(localization.t("tab.me"), systemImage: "person.circle.fill")
                }
        }
        .toolbar(.hidden, for: .tabBar)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if !keyboardVisible && (selectedTab != .me || !bottomBarHidden) {
                SanctuaryBottomNavigation(selection: $selectedTab, localization: localization)
            }
        }
        .onPreferenceChange(SanctuaryBottomBarHiddenKey.self) { bottomBarHidden = $0 }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in keyboardVisible = true }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in keyboardVisible = false }
        .tint(AppTheme.tabActive)
        .environmentObject(localization)
        .environmentObject(accountStore)
        .environmentObject(progressStore)
        .task {
            // Let first frame and taps land before background state refresh.
            try? await Task.sleep(nanoseconds: 700_000_000)
            await PushNotifications.shared.clearStaleIconBadge()
            await accountStore.bootstrap()
            await accountStore.syncPushDevice()
        }
        .task(id: accountStore.profile?.userID) {
            await progressStore.setAuthenticatedUser(id: accountStore.profile?.userID)
        }
        .task(id: reminderPreferenceSyncKey) {
            await progressStore.setReminderPreferences(
                novenaEnabled: accountStore.profile?.novenaRemindersEnabled ?? false,
                generalDailyEnabled: accountStore.profile?.feastRemindersEnabled ?? false
            )
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                Task {
                    await PushNotifications.shared.clearStaleIconBadge()
                    if push.needsInvitation && push.invitationNeedsSettings { await push.enableFromInvitation() }
                    await accountStore.syncPushDevice()
                }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: PushNotifications.tokenChanged)) { _ in
            Task { await accountStore.syncPushDevice() }
        }
        .onReceive(push.$destination) { url in
            guard let url else { return }
            if url.path == "/" { sharedContentLink = nil; selectedTab = .home } else { openSharedContent(url) }
            push.destination = nil
        }
        .onOpenURL { url in
            openSharedContent(url)
        }
        .onContinueUserActivity(NSUserActivityTypeBrowsingWeb) { activity in
            if let url = activity.webpageURL {
                openSharedContent(url)
            }
        }
        .sheet(isPresented: Binding(get: { push.needsInvitation && !showAnnouncement && sharedContentLink == nil }, set: { _ in })) {
            ScrollView {
            VStack(spacing: 24) {
                Image(systemName: "bell.badge.fill").font(.system(size: 44)).foregroundStyle(AppTheme.tabActive)
                Text(localization.t("alerts.invitation.title")).font(AppTheme.rounded(28, weight: .bold)).multilineTextAlignment(.center)
                Text(localization.t("alerts.invitation.body")).font(AppTheme.rounded(17, weight: .medium)).multilineTextAlignment(.center)
                Button(localization.t(push.invitationNeedsSettings ? "notifications.settings" : "alerts.invitation.enable")) {
                    if push.invitationNeedsSettings {
                        Task { await push.openPhoneNotificationSettings() }
                    } else { Task { await push.enableFromInvitation(); await accountStore.syncPushDevice() } }
                }.buttonStyle(PrimaryPillButtonStyle())
                Button(localization.t("alerts.invitation.later")) { push.declineInvitation(); Task { await accountStore.syncPushDevice() } }.buttonStyle(SecondaryPillButtonStyle())
                if let problem = push.registrationProblem { Text(problem).font(.footnote) }
            }.padding(28).frame(maxWidth: .infinity)
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
                .foregroundStyle(.white).background(AppTheme.cardBackground)
                .interactiveDismissDisabled().presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showAnnouncement, onDismiss: {
            if let url=announcementDestination { announcementDestination=nil;openSharedContent(url) }
        }) {
            AnnouncementInboxView(environment:environment,store:inbox,initialID:announcementID) { url in announcementDestination=url;showAnnouncement=false }
                .environmentObject(localization).environmentObject(accountStore)
        }
        .fullScreenCover(item: $sharedContentLink) { link in
            sharedContentDestination(for: link)
                .environmentObject(localization)
                .environmentObject(accountStore)
                .environmentObject(progressStore)
        }
    }

    private var reminderPreferenceSyncKey: String {
        let novena = accountStore.profile?.novenaRemindersEnabled == true ? "1" : "0"
        let general = accountStore.profile?.feastRemindersEnabled == true ? "1" : "0"
        return "\(novena)-\(general)-\(accountStore.profile?.userID ?? "signed-out")"
    }

    private func openSharedContent(_ url: URL) {
        if url.scheme == "https", (url.host == "mydailysanctuary.com" || (PlatformEnvironment.current() == .dev && url.host == "dev.mydailysanctuary.com")), url.pathComponents.dropFirst().first == "announcements" {
            announcementID = url.pathComponents.count > 2 ? url.pathComponents[2].lowercased() : nil
            showAnnouncement=true;return
        }
        guard let link = SharedContentLink.parse(url) else {
            return
        }

        switch link.kind {
        case .saint:
            selectedTab = .saints
        case .novena:
            selectedTab = .novenas
        case .prayer:
            selectedTab = .home
        }
        sharedContentLink = link
    }

    @ViewBuilder
    private func sharedContentDestination(for link: SharedContentLink) -> some View {
        SharedContentDestinationView(
            environment: environment,
            link: link,
            locale: localization.language.contentLocale,
            loadingTitle: localization.t("common.loading"),
            loadingDetail: localization.t("common.loadingDetail"),
            onClose: { sharedContentLink = nil }
        )
    }
}

struct SanctuaryBottomBarHiddenKey: PreferenceKey {
    static var defaultValue = false
    static func reduce(value: inout Bool, nextValue: () -> Bool) { value = value || nextValue() }
}

struct SanctuaryBottomNavigation: View {
    @Binding var selection: AppTab
    let localization: LocalizationManager
    private let tabs: [(AppTab, String, String, String)] = [
        (.home, "tab.home", "house", "house.fill"),
        (.novenas, "tab.novenas", "book.closed", "book.closed.fill"),
        (.liturgical, "tab.liturgical", "calendar", "calendar"),
        (.saints, "tab.saints", "person.2", "person.2.fill"),
        (.me, "tab.me", "person.crop.circle", "person.crop.circle.fill")
    ]

    var body: some View {
        VStack(spacing: 0) {
            Rectangle().fill(AppTheme.tabBorder.opacity(0.45)).frame(height: 0.5)
            HStack(spacing: 0) {
                ForEach(tabs, id: \.0) { tab in
                    let selected = selection == tab.0
                    Button { selection = tab.0 } label: {
                        VStack(spacing: 5) {
                            Image(systemName: selected ? tab.3 : tab.2)
                                .font(.system(size: 24, weight: selected ? .semibold : .regular))
                                .frame(height: 28)
                            Text(localization.t(tab.1))
                                .font(.caption2.weight(selected ? .semibold : .regular))
                                .lineLimit(1).minimumScaleFactor(0.75)
                        }
                        .foregroundStyle(selected ? AppTheme.tabActive : AppTheme.tabInactive)
                        .frame(maxWidth: .infinity, minHeight: 64)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(selected ? .isSelected : [])
                    .accessibilityIdentifier("sanctuary." + tab.1)
                }
            }
            .padding(.horizontal, 8)
            .padding(.bottom, 4)
        }
        .background(AppTheme.tabBarSurface.ignoresSafeArea(edges: .bottom))
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("sanctuary.bottom-navigation")
    }
}

private struct LazyTabContent<Content: View>: View {
    @Binding var activeTab: AppTab
    let tab: AppTab
    let content: () -> Content
    @State private var loaded = false

    var body: some View {
        Group {
            if loaded || activeTab == tab {
                content()
                    .onAppear { loaded = true }
            } else {
                Color.clear
            }
        }
    }
}

private struct SharedContentDestinationView: View {
    let environment: AppEnvironment
    let link: SharedContentLink
    let locale: ContentLocale
    let loadingTitle: String
    let loadingDetail: String
    let onClose: () -> Void

    @State private var saint: Saint?
    @State private var novena: Novena?
    @State private var prayer: Prayer?
    @State private var isLoading = true
    @State private var didFail = false

    var body: some View {
        Group {
            if let saint {
                SaintDetailView(
                    contentRepository: environment.contentRepository,
                    saint: saint,
                    onClose: onClose
                )
            } else if let novena {
                NovenaDetailView(
                    contentRepository: environment.contentRepository,
                    novena: novena,
                    onClose: onClose
                )
            } else if let prayer {
                PrayerDetailView(
                    contentRepository: environment.contentRepository,
                    prayer: prayer,
                    onClose: onClose
                )
            } else {
                sharedContentLoadingView
            }
        }
        .task(id: link.id) {
            await loadSharedContent()
        }
    }

    private var sharedContentLoadingView: some View {
        ZStack(alignment: .topLeading) {
            AppBackdrop()

            VStack {
                Spacer()

                if didFail {
                    VStack(spacing: 12) {
                        Text("Unable to open this shared link.")
                            .font(AppTheme.rounded(20, weight: .bold))
                            .foregroundStyle(.white)
                            .multilineTextAlignment(.center)

                        Text("Please try the link again in a moment.")
                            .font(AppTheme.rounded(15, weight: .medium))
                            .foregroundStyle(AppTheme.subtitleText)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 22)
                    .appGlassCard(cornerRadius: 24)
                    .padding(.horizontal, 24)
                } else {
                    SanctuaryLoadingCard(
                        title: loadingTitle,
                        detail: isLoading ? loadingDetail : nil
                    )
                    .padding(.horizontal, 24)
                }

                Spacer()
            }

            FloatingBackButton(action: onClose)
                .padding(.leading, 22)
                .padding(.top, 18)
        }
        .leftEdgeSwipeBack(onClose)
    }

    @MainActor
    private func loadSharedContent() async {
        isLoading = true
        didFail = false
        saint = nil
        novena = nil
        prayer = nil

        do {
            switch link.kind {
            case .saint:
                saint = try await environment.contentRepository.fetchSaint(
                    slug: link.slug,
                    locale: locale
                )
                didFail = saint == nil
            case .novena:
                novena = try await environment.contentRepository.fetchNovena(
                    slug: link.slug,
                    locale: locale
                )
                didFail = novena == nil
            case .prayer:
                prayer = try await environment.contentRepository.fetchPrayer(
                    slug: link.slug,
                    locale: locale
                )
                didFail = prayer == nil
            }
        } catch {
            didFail = true
        }

        isLoading = false
    }
}

struct AppShellView_Previews: PreviewProvider {
    static var previews: some View {
        AppShellView(environment: .local())
    }
}
