import SwiftUI
import Combine
import AVFoundation

private struct RosarySeek: Equatable {
    let cue: Int
    let id = UUID()
}

private struct RosaryPlayerBar: View {
    let track: RosaryNarration
    @Binding var activeCue: Int?
    @Binding var follow: Bool
    let seekRequest: RosarySeek?
    let speed: Float
    @State private var queuedMs: Int?
    @State private var seeking: UUID?
    @Environment(\.scenePhase) private var scenePhase
    @State private var player: AVPlayer?
    @State private var session = MediaPlaybackSession()
    @State private var playing = false
    @State private var failed = false
    private func label(_ en: String, _ es: String, _ pl: String) -> String {
        track.language == "pl" ? pl : track.language == "es" ? es : en
    }
    @State private var loading = false
    private func pause() { player?.pause(); playing = false; loading = false; session.deactivate() }
    private func seekTo(_ ms: Int) {
        activeCue = track.cues.lastIndex { $0.startMs <= ms }
        guard let player else { queuedMs=ms; return }
        queuedMs=nil
        let token=UUID()
        seeking=token
        player.seek(to:CMTime(value:Int64(ms),timescale:1000), toleranceBefore:.zero,toleranceAfter:.zero) { _ in
            Task { @MainActor in if seeking == token { seeking=nil } }
        }
    }
    private func toggle() {
        if playing { pause(); return }
        do {
            try session.activate()
            if player == nil || failed {
                let item=AVPlayerItem(url: track.audioUrl)
                item.audioTimePitchAlgorithm = .timeDomain
                player = AVPlayer(playerItem:item)
                if let queuedMs { seekTo(queuedMs) } else { activeCue=nil }
            }
            failed = false; player?.playImmediately(atRate:speed); playing = true; loading = player?.currentItem?.status != .readyToPlay
        } catch { pause(); failed = true }
    }
    private var ready: Bool { player != nil && !failed && !loading }
    private var playLabel: String {
        if failed { return label("Retry","Reintentar","Ponów") }
        if loading { return label("Loading…","Cargando…","Wczytywanie…") }
        if playing { return label("Pause","Pausar","Pauza") }
        return ready ? label("Resume","Continuar","Wznów") : label("Play Rosary","Rezar","Odtwórz")
    }
    private func backFifteen() {
        guard ready, let player, player.currentTime().seconds.isFinite else { return }
        let t=max(0,player.currentTime().seconds-15)
        seekTo(Int(t*1000))
    }
    var body: some View {
        VStack(spacing: 4) {
            HStack(spacing: 0) {
                Button(action: backFifteen) {
                    VStack(spacing: 3) {
                        Image(systemName: "gobackward.15").font(.title3)
                        Text("15 s").font(.caption.weight(.medium))
                    }.frame(maxWidth:.infinity,minHeight:48).contentShape(Rectangle())
                }.disabled(!ready).foregroundStyle(ready ? AppTheme.tabInactive : AppTheme.tabBorder)
                    .accessibilityLabel(label("Back 15 seconds","Retroceder 15 segundos","Cofnij o 15 sekund"))
                Button(action: toggle) {
                    VStack(spacing:3) {
                        ZStack {
                            Circle().fill(AppTheme.tabActive)
                            if loading { ProgressView().tint(AppTheme.gradientTop) }
                            else { Image(systemName: playing ? "pause.fill" : "play.fill").font(.title3.bold()).foregroundStyle(AppTheme.gradientTop) }
                        }.frame(width:48,height:48)
                        Text(playLabel).font(.caption.weight(.semibold)).foregroundStyle(.white)
                    }.frame(maxWidth:.infinity,minHeight:48).contentShape(Rectangle())
                }.disabled(loading).accessibilityLabel(playLabel)
                Group {
                    if !track.cues.isEmpty {
                        Toggle(isOn: $follow) {
                            VStack(spacing:3) {
                                Image(systemName: follow ? "checkmark.circle.fill" : "circle").font(.title3)
                                Text(follow ? label("Follow on","Seguimiento: sí","Śledzenie: wł.") : label("Follow off","Seguimiento: no","Śledzenie: wył.")).font(.caption.weight(.medium))
                            }.frame(maxWidth:.infinity,minHeight:48).contentShape(Rectangle())
                        }.toggleStyle(.button).buttonStyle(.plain)
                            .foregroundStyle(follow ? AppTheme.tabActive : AppTheme.tabInactive)
                            .background(follow ? AppTheme.tabActive.opacity(0.14) : .clear, in: RoundedRectangle(cornerRadius:18))
                    } else { Color.clear.frame(height:1).accessibilityHidden(true) }
                }.frame(maxWidth:.infinity)
            }.buttonStyle(.plain)
            if follow,let i=activeCue,track.cues.indices.contains(i),!track.cues[i].bead.isEmpty {
                Text(track.cues[i].bead).font(.caption).foregroundStyle(AppTheme.tabInactive)
            }
            if follow,(track.lines ?? []).isEmpty,let i=activeCue,track.cues.indices.contains(i) {
                ScrollView { Text(track.cues[i].text).foregroundStyle(.white) }.frame(maxHeight:120)
            }
        }.padding(.horizontal,8).padding(.vertical,6).frame(maxWidth:440)
        .background(AppTheme.gradientTop,in: RoundedRectangle(cornerRadius:30,style:.continuous))
        .overlay(RoundedRectangle(cornerRadius:30,style:.continuous).strokeBorder(AppTheme.tabBorder,lineWidth:1))
        .shadow(color:.black.opacity(0.2),radius:4,y:2).padding(.horizontal,16).padding(.vertical,6)
        .frame(maxWidth:.infinity)
        .onChange(of: seekRequest) { request in
            if let request,track.cues.indices.contains(request.cue) { seekTo(track.cues[request.cue].startMs) }
        }
        .onChange(of: speed) { rate in if playing { player?.rate=rate } }
        .onReceive(Timer.publish(every: 0.1, on: .main, in: .common).autoconnect()) { _ in
            guard playing, let player else { return }
            if player.currentItem?.status == .failed { pause(); failed = true; return }
            loading = player.currentItem?.status != .readyToPlay
            let seconds = player.currentTime().seconds
            if !loading, seeking == nil, seconds.isFinite { activeCue = track.cues.lastIndex { $0.startMs <= Int(seconds * 1000) } }
        }
        .onReceive(NotificationCenter.default.publisher(for: .AVPlayerItemDidPlayToEndTime)) { notification in
            guard let item = notification.object as? AVPlayerItem, item === player?.currentItem else { return }
            pause(); player = nil; activeCue = nil
        }
        .onReceive(NotificationCenter.default.publisher(for: AVAudioSession.interruptionNotification)) { note in
            if note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt == AVAudioSession.InterruptionType.began.rawValue { pause() }
        }
        .onChange(of: scenePhase) { if $0 != .active { pause() } }
        .onDisappear { pause(); player = nil }
    }
}

enum PrayerSearchMode {
    case prayers
    case rosary

    var category: String? {
        switch self {
        case .prayers:
            return nil
        case .rosary:
            return "rosary"
        }
    }

    var titleKey: String {
        switch self {
        case .prayers:
            return "search.prayersTitle"
        case .rosary:
            return "search.rosaryTitle"
        }
    }

    var promptKey: String {
        switch self {
        case .prayers:
            return "search.prayersPrompt"
        case .rosary:
            return "search.rosaryPrompt"
        }
    }

    var accent: Color {
        switch self {
        case .prayers:
            return AppTheme.glowRose
        case .rosary:
            return AppTheme.glowGold
        }
    }

    var icon: String {
        switch self {
        case .prayers:
            return "hands.sparkles.fill"
        case .rosary:
            return "circle"
        }
    }
}

@MainActor
final class PrayersSearchViewModel: ObservableObject {
    private struct IndexedPrayer: Sendable {
        let prayer: Prayer
        let document: SearchMatcher.Document
    }

    @Published var query: String = ""
    @Published private(set) var prayers: [Prayer] = []
    @Published private(set) var isLoading = false

    private let environment: AppEnvironment
    private let mode: PrayerSearchMode
    private var locale: ContentLocale = .en
    private var allPrayers: [Prayer] = []
    private var indexedPrayers: [IndexedPrayer] = []
    private var filterTask: Task<Void, Never>?

    init(environment: AppEnvironment, mode: PrayerSearchMode) {
        self.environment = environment
        self.mode = mode
    }

    func setLocale(_ locale: ContentLocale) {
        self.locale = locale
        rebuildIndex()
        scheduleFilter(immediate: true)
    }

    func load() async {
        isLoading = true
        defer { isLoading = false }
        do {
            allPrayers = try await environment.contentRepository.listPrayers(locale: locale, category: mode.category, query: nil)
            rebuildIndex()
            scheduleFilter(immediate: true)
        } catch {
            allPrayers = []
            indexedPrayers = []
            prayers = []
        }
    }

    func search() async {
        scheduleFilter()
    }

    func title(for prayer: Prayer, locale: ContentLocale) -> String {
        prayer.titleByLocale[locale] ?? prayer.titleByLocale[.en] ?? prayer.slug
    }

    func subtitle(for prayer: Prayer, locale: ContentLocale) -> String {
        guard mode != .rosary else {
            return ""
        }

        let body = prayer.bodyByLocale[locale] ?? prayer.bodyByLocale[.en] ?? ""
        let firstLine = body.split(separator: "\n").first.map(String.init) ?? ""
        return firstLine.isEmpty ? "..." : firstLine
    }

    func meta(for prayer: Prayer, locale: ContentLocale) -> String? {
        guard mode == .rosary else {
            return nil
        }

        let note = prayer.noteByLocale[locale] ?? prayer.noteByLocale[.en] ?? ""
        let preview = prayer.bodyByLocale[locale] ?? prayer.bodyByLocale[.en] ?? ""
        return note.isEmpty ? preview : note
    }

    private func scheduleFilter(immediate: Bool = false) {
        filterTask?.cancel()
        let q = normalized(query)

        guard !q.isEmpty else {
            prayers = allPrayers
            return
        }

        let snapshot = indexedPrayers
        filterTask = Task {
            if !immediate {
                try? await Task.sleep(nanoseconds: 70_000_000)
            }
            guard !Task.isCancelled else { return }

            let filtered = await Task.detached(priority: .userInitiated) {
                let rankedIDs = SearchMatcher.rankedIDs(for: q, in: snapshot) { $0.document }
                let prayerByID = Dictionary(uniqueKeysWithValues: snapshot.map { ($0.prayer.id, $0.prayer) })
                return rankedIDs.compactMap { prayerByID[$0] }
            }.value

            guard !Task.isCancelled else { return }
            guard normalized(self.query) == q else { return }
            self.prayers = filtered
        }
    }

    private func rebuildIndex() {
        indexedPrayers = allPrayers.map { prayer in
            let title = prayer.titleByLocale[locale] ?? prayer.titleByLocale[.en] ?? prayer.slug
            let body = prayer.bodyByLocale[locale] ?? prayer.bodyByLocale[.en] ?? ""
            let document = SearchMatcher.Document(
                itemID: prayer.id,
                primaryText: title,
                secondaryText: "\(prayer.category) \(prayer.slug) \(prayer.tags.joined(separator: " "))",
                auxiliaryText: body
            )
            return IndexedPrayer(prayer: prayer, document: document)
        }
    }

    private func normalized(_ value: String) -> String {
        SearchMatcher.normalize(value)
    }
}

struct PrayersSearchView: View {
    let environment: AppEnvironment
    let mode: PrayerSearchMode
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var localization: LocalizationManager
    @StateObject private var viewModel: PrayersSearchViewModel
    @FocusState private var isSearchFocused: Bool

    init(environment: AppEnvironment, mode: PrayerSearchMode = .prayers) {
        self.environment = environment
        self.mode = mode
        _viewModel = StateObject(wrappedValue: PrayersSearchViewModel(environment: environment, mode: mode))
    }

    private var locale: ContentLocale { localization.language.contentLocale }

    var body: some View {
        NavigationStack {
            ZStack {
                AppBackdrop()

                VStack(spacing: 14) {
                    HStack {
                        Button {
                            dismiss()
                        } label: {
                            Image(systemName: "arrow.left")
                                .font(.system(size: 20, weight: .bold))
                                .foregroundStyle(.white)
                                .frame(width: 52, height: 52)
                                .background(AppTheme.cardBackgroundSoft)
                                .overlay(Circle().stroke(Color.white.opacity(0.12), lineWidth: 1))
                                .clipShape(Circle())
                        }
                        .buttonStyle(.plain)
                        .contentShape(Circle())
                        .highPriorityGesture(TapGesture().onEnded { dismiss() })
                        Spacer()
                        Text(localization.t(mode.titleKey))
                            .font(.system(size: 24, weight: .heavy))
                            .foregroundStyle(.white)
                        Spacer()
                        Color.clear.frame(width: 52, height: 52)
                    }
                    .padding(.top, 8)

                    HStack(spacing: 10) {
                        Image(systemName: "magnifyingglass")
                            .foregroundStyle(AppTheme.cardText.opacity(0.75))
                        TextField(
                            "",
                            text: $viewModel.query,
                            prompt: Text(localization.t(mode.promptKey))
                                .foregroundColor(AppTheme.cardText.opacity(0.58))
                        )
                            .foregroundColor(AppTheme.cardText)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .focused($isSearchFocused)
                            .submitLabel(.search)
                            .onSubmit {
                                isSearchFocused = false
                                Task { await viewModel.search() }
                            }
                    }
                    .padding(.horizontal, 18)
                    .padding(.vertical, 14)
                    .appGlassCard(cornerRadius: 28)
                    .toolbar {
                        ToolbarItemGroup(placement: .keyboard) {
                            Spacer()
                            Button(localization.t("common.done")) {
                                isSearchFocused = false
                            }
                        }
                    }

                    if viewModel.isLoading {
                        SanctuaryLoadingCard(
                            title: localization.t("common.loading"),
                            detail: localization.t("common.loadingDetail")
                        )
                    } else {
                        HStack {
                            Text("\(viewModel.prayers.count) \(localization.t("search.results"))")
                                .font(AppTheme.rounded(17, weight: .medium))
                                .foregroundStyle(.white.opacity(0.92))
                            Spacer()
                        }

                        ScrollView(showsIndicators: false) {
                            LazyVStack(spacing: 10) {
                                ForEach(viewModel.prayers) { prayer in
                                    NavigationLink {
                                        PrayerDetailView(contentRepository: environment.contentRepository, prayer: prayer)
                                    } label: {
                                        SearchResultCard(
                                            title: viewModel.title(for: prayer, locale: locale),
                                            subtitle: viewModel.subtitle(for: prayer, locale: locale),
                                            meta: viewModel.meta(for: prayer, locale: locale),
                                            accent: mode.accent,
                                            icon: mode.icon,
                                            imageURL: prayer.imageURL
                                        )
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.bottom, 24)
                        }
                        .scrollDismissesKeyboard(.interactively)
                    }
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 10)
            }
            .toolbar(.hidden, for: .navigationBar)
        }
        .leftEdgeSwipeBack(dismiss.callAsFunction)
        .task {
            viewModel.setLocale(locale)
            await viewModel.load()
        }
        .onChange(of: localization.language) { newValue in
            Task {
                viewModel.setLocale(newValue.contentLocale)
                await viewModel.search()
            }
        }
        .onChange(of: viewModel.query) { _ in
            Task { await viewModel.search() }
        }
    }
}

struct PrayerDetailView: View {
    let contentRepository: any ContentRepository
    let prayer: Prayer
    var onClose: (() -> Void)? = nil
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var localization: LocalizationManager
    @EnvironmentObject private var progressStore: UserProgressStore
    @State private var currentPrayer: Prayer
    private var isFavorite: Bool { progressStore.isFavorite(itemType: .prayer, itemID: prayer.id) }
    @State private var isShowingExpandedHeroImage = false
    @State private var activeCue: Int? = nil
    @State private var followMode = RosaryFollowMode()
    @State private var seekRequest: RosarySeek?
    @State private var speed: Float = 1
    @GestureState private var draggingTranscript = false
    @State private var browseToken: UUID?
    @Environment(\.accessibilityReduceMotion) private var reduceReaderMotion
    @State private var isShowingAccountRequired = false

    init(contentRepository: any ContentRepository, prayer: Prayer, onClose: (() -> Void)? = nil) {
        self.contentRepository = contentRepository
        self.prayer = prayer
        self.onClose = onClose
        _currentPrayer = State(initialValue: prayer)
    }

    private var locale: ContentLocale { localization.language.contentLocale }
    private var title: String {
        currentPrayer.titleByLocale[locale]
            ?? currentPrayer.titleByLocale[.en]
            ?? currentPrayer.slug
    }

    private var alternateTitle: String {
        currentPrayer.alternateTitleByLocale[locale]
            ?? currentPrayer.alternateTitleByLocale[.en]
            ?? ""
    }

    private var prayerText: String {
        let body = currentPrayer.bodyByLocale[locale]
            ?? currentPrayer.bodyByLocale[.en]
            ?? ""
        return displayPrayerBody(body)
    }

    private var noteText: String {
        currentPrayer.noteByLocale[locale]
            ?? currentPrayer.noteByLocale[.en]
            ?? ""
    }

    private var sourceTitle: String {
        currentPrayer.sourceTitle ?? ""
    }

    private var imageURL: URL? {
        currentPrayer.imageURL
    }

    private var isRosary: Bool {
        currentPrayer.category.caseInsensitiveCompare("rosary") == .orderedSame
    }

    private var canExpandHeroImage: Bool {
        currentPrayer.slug == "how_to_pray_the_rosary"
    }

    private var guided: Bool {
        ["rosary_joyful_mysteries", "rosary_sorrowful_mysteries", "rosary_glorious_mysteries", "rosary_luminous_mysteries"].contains(currentPrayer.slug)
    }

    @ViewBuilder
    private func readerMenus(_ sections: [RosarySection], contents: String, jump: @escaping (Int) -> Void) -> some View {
        if let track=currentPrayer.narration,track.language==locale.rawValue {
            let title=track.language=="pl" ? "Prędkość" : track.language=="es" ? "Velocidad" : "Playback speed"
            let numberLocale=Locale(identifier:track.language)
            Menu {
                Section(title) { Picker(title,selection:$speed) {
                    ForEach([Float(0.75),1,1.25,1.5,2],id:\.self) { rate in
                        Text(rate.formatted(.number.locale(numberLocale))+"×").tag(rate)
                    }
                } }
            } label: {
                HStack(spacing:7) { Image(systemName:"speedometer").font(.title2.weight(.semibold)).foregroundStyle(AppTheme.tabActive)
                    Text(speed.formatted(.number.locale(numberLocale))+"×").monospacedDigit()
                }.font(.title3.weight(.semibold)).frame(minWidth:60,minHeight:48)
            }.accessibilityIdentifier("rosary-speed").accessibilityLabel(title).accessibilityValue(speed.formatted(.number.locale(numberLocale))+"×")
        }
        if !sections.isEmpty {
            Menu {
                ForEach(sections.indices, id: \.self) { index in
                    Button(sections[index].title) {
                        jump(index)
                    }
                }
            } label: {
                Label { Text(contents).font(.title3.weight(.semibold)) } icon: {
                    Image(systemName:"list.bullet").font(.title2.weight(.semibold))
                }.frame(minWidth:44,minHeight:48)
            }.accessibilityLabel(contents).accessibilityIdentifier("rosary-contents")
        }
    }

    private var guidedReader: some View {
        let raw = currentPrayer.bodyByLocale[locale] ?? currentPrayer.bodyByLocale[.en] ?? ""
        let candidates = currentPrayer.readingSections ?? []
        let sections = currentPrayer.bodyByLocale[locale] != nil && candidates.allSatisfy {
            $0.start >= 0 && $0.start <= $0.end && $0.end <= raw.utf16.count
        } ? candidates : []
        let contents = localization.t("rosary.contents")
        let candidatesLines = currentPrayer.narration?.language == locale.rawValue ? currentPrayer.narration?.lines ?? [] : []
        let rows = candidatesLines.allSatisfy { $0.start >= 0 && $0.end >= $0.start && $0.end <= raw.utf16.count } ? candidatesLines : []
        let followedCue = followMode.displayedCue(activeCue)
        let scrollCue = draggingTranscript || browseToken != nil ? nil : followedCue
        return ScrollViewReader { proxy in
            let jump: (Int) -> Void = { index in
                browseToken = UUID()
                if rows.isEmpty { proxy.scrollTo(index, anchor: .top) }
                else if let i = rows.firstIndex(where: { $0.section == index }) { proxy.scrollTo(i, anchor: .top) }
            }
            return VStack(spacing: 0) {
                HStack(alignment: .top) {
                    FloatingBackButton(action: handleBack)
                    Spacer(minLength: 4)
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 12) { readerMenus(sections, contents: contents, jump: jump) }.fixedSize(horizontal: true, vertical: false)
                        VStack(alignment: .trailing, spacing: 0) { readerMenus(sections, contents: contents, jump: jump) }
                    }
                }.padding(.horizontal, 18)
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 24) {
                        HStack(alignment: .center, spacing: 18) {
                            if let imageURL {
                                AsyncImage(url: imageURL) { image in
                                    image.resizable().scaledToFit()
                                } placeholder: { Color.clear }
                                .frame(width: 76, height: 104).accessibilityHidden(true)
                            }
                            Text(title).font(.largeTitle.bold()).fixedSize(horizontal: false, vertical: true)
                                .accessibilityAddTraits(.isHeader)
                        }
                        if !noteText.isEmpty { Text(noteText).font(.body).lineSpacing(4) }
                        HStack(spacing: 12) {
                            Button {
                                if progressStore.isAuthenticated {
                                    Task { await progressStore.setFavorite(!isFavorite, itemType: .prayer, itemID: currentPrayer.id) }
                                } else { isShowingAccountRequired = true }
                            } label: {
                                Image(systemName: isFavorite ? "heart.fill" : "heart").frame(width: 44, height: 44)
                            }.accessibilityLabel(localization.t(isFavorite ? "detail.savedFavorites" : "detail.addFavorites"))
                            ContentReminderButton(kind: "prayers", slug: currentPrayer.slug, title: title, readerIcon: true)
                            ShareLink(item: SharedContentLink(kind: .prayer, slug: currentPrayer.slug).shareText(title: title)) {
                                Image(systemName: "square.and.arrow.up").frame(width: 44, height: 44)
                            }.accessibilityLabel(localization.t("rosary.share"))
                        }.font(.title3)
                        Divider()
                        if !rows.isEmpty {
                            ForEach(rows.indices,id: \.self) { i in
                                let line=rows[i]
                                let active=followedCue != nil && line.cue==followedCue
                                let phrase=Text(line.title ?? RosarySection(title:"",start:line.start,end:line.end).text(in:raw))
                                    .font(line.title == nil ? .body : .title2.bold())
                                    .fontWeight(active ? .semibold : nil).lineSpacing(5)
                                    .accessibilityAddTraits(line.title == nil ? [] : .isHeader)
                                    .accessibilityAddTraits(active ? .isSelected : [])
                                    .frame(maxWidth:.infinity,alignment:.leading).padding(6)
                                    .background(active ? Color.white.opacity(0.17) : .clear).contentShape(Rectangle())
                                Group {
                                    if let cue=line.cue, currentPrayer.narration?.cues.indices.contains(cue)==true {
                                        Button { activeCue=cue; seekRequest=RosarySeek(cue:cue); browseToken=nil } label: { phrase }
                                            .buttonStyle(.plain).accessibilityIdentifier("rosary-cue-\(cue)")
                                    } else { phrase }
                                }.id(i)
                            }
                        } else if sections.isEmpty {
                            Text(prayerText).font(.body).lineSpacing(5)
                        } else {
                            ForEach(sections.indices, id: \.self) { index in
                                VStack(alignment: .leading, spacing: 12) {
                                    Text(sections[index].title).font(.title2.bold()).accessibilityAddTraits(.isHeader)
                                    Text(sections[index].text(in: raw)).font(.body).lineSpacing(5)
                                }.frame(maxWidth: .infinity, alignment: .leading).id(index)
                            }
                        }
                        if !sourceTitle.isEmpty { Label(sourceTitle, systemImage: "book.closed").font(.footnote) }
                    }.padding(.horizontal, 24).padding(.vertical, 16).frame(maxWidth: 680)
                    .frame(maxWidth: .infinity)
                }
                .clipped() // Keep transcript glyphs out of the player and home-indicator area.
                .simultaneousGesture(DragGesture(minimumDistance: 12)
                    .updating($draggingTranscript) { drag,state,_ in state=abs(drag.translation.height)>abs(drag.translation.width) }
                    .onEnded { drag in if abs(drag.translation.height)>abs(drag.translation.width) { browseToken=UUID() } })
                .task(id:browseToken) {
                    guard browseToken != nil else { return }
                    do { try await Task.sleep(nanoseconds:3_000_000_000); browseToken=nil } catch {}
                }
                .onChange(of: scrollCue) { cue in
                    if let cue, let i=rows.firstIndex(where: { $0.cue==cue }) {
                        // Without an anchor, already-visible phrases stay still.
                        withAnimation(reduceReaderMotion ? nil : .easeOut(duration:0.22)) { proxy.scrollTo(i) }
                    }
                }
            }.foregroundStyle(.white)
        }
    }

    private func displayPrayerBody(_ body: String) -> String {
        guard isRosary, !alternateTitle.isEmpty else {
            return body
        }

        let normalized = body.replacingOccurrences(of: "\r\n", with: "\n")
        let lines = normalized.split(separator: "\n", omittingEmptySubsequences: false)
        guard lines.first?.trimmingCharacters(in: .whitespacesAndNewlines) == alternateTitle else {
            return body
        }

        return lines.dropFirst().joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private func handleBack() {
        dismiss()
        onClose?()
    }

    var body: some View {
        ZStack {
            AppBackdrop()

            if guided { guidedReader } else {
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 14) {
                    if let imageURL {
                        PrayerHeroImage(
                            url: imageURL,
                            isExpandable: canExpandHeroImage,
                            onTap: { isShowingExpandedHeroImage = true }
                        )
                    }

                    VStack(alignment: .leading, spacing: 14) {
                        Text(title)
                            .font(AppTheme.rounded(48, weight: .bold))
                            .minimumScaleFactor(0.58)
                            .foregroundStyle(.white)

                        HStack(spacing: 10) {
                            Button {
                                if progressStore.isAuthenticated {
                                    Task {

                                        await progressStore.setFavorite(!isFavorite, itemType: .prayer, itemID: currentPrayer.id)

                                    }
                                } else {
                                    isShowingAccountRequired = true
                                }
                            } label: {
                                HStack(spacing: 10) {
                                    Image(systemName: isFavorite ? "heart.fill" : "heart")
                                    Text(isFavorite ? localization.t("detail.savedFavorites") : localization.t("detail.addFavorites"))
                                }
                                .font(AppTheme.rounded(16, weight: .semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 18)
                                .padding(.vertical, 12)
                                .background(isFavorite ? AnyShapeStyle(AppTheme.primaryButtonGradient) : AnyShapeStyle(AppTheme.cardBackgroundSoft))
                                .overlay(
                                    Capsule()
                                        .stroke(Color.white.opacity(0.12), lineWidth: 1)
                                )
                                .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                            .animation(.spring(response: 0.32, dampingFraction: 0.82), value: isFavorite)

                            Spacer()
                        }

                        ContentReminderButton(kind: "prayers", slug: currentPrayer.slug, title: title)

                        ShareLink(item: SharedContentLink(kind: .prayer, slug: currentPrayer.slug).shareText(title: title)) {
                            HStack(spacing: 10) {
                                Image(systemName: "square.and.arrow.up")
                                Text("Share")
                            }
                            .font(AppTheme.rounded(16, weight: .semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 12)
                            .background(AppTheme.cardBackgroundSoft)
                            .overlay(
                                Capsule()
                                    .stroke(Color.white.opacity(0.12), lineWidth: 1)
                            )
                            .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)

                        VStack(alignment: .leading, spacing: 10) {
                            if !noteText.isEmpty {
                                Text(noteText)
                                    .font(AppTheme.rounded(18, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.95))
                                    .padding(.top, 2)
                            }
                        }
                    }
                    .padding(20)
                    .appGlassCard(cornerRadius: 28)

                    if let sections = currentPrayer.readingSections, !sections.isEmpty, let raw = currentPrayer.bodyByLocale[locale] {
                        VStack(alignment: .leading, spacing: 14) {
                            ForEach(sections, id: \.start) { section in
                                DisclosureGroup(section.title) {
                                    Text(section.text(in: raw)).frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 8)
                                }
                                Divider()
                            }
                        }.padding(16).appGlassCard(cornerRadius: 24)
                    } else {
                        PrayerSectionCard(title: localization.t("novena.prayer"), bodyText: prayerText)
                    }

                    if !sourceTitle.isEmpty {
                        detailMetaChip(icon: "book.closed", text: sourceTitle)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 24)
            }
            }
        }
        .overlay(alignment: .topLeading) {
            if !guided { FloatingBackButton(action: handleBack)
                .padding(.leading, 16)
                .padding(.top, 8) }
        }
        .leftEdgeSwipeBack(handleBack)
        .toolbar(.hidden, for: .navigationBar)
        .safeAreaInset(edge: .bottom) {
            if let track = currentPrayer.narration, track.language == locale.rawValue {
                RosaryPlayerBar(track: track,activeCue:$activeCue,follow:$followMode.enabled,seekRequest:seekRequest,speed:speed).id(track.audioUrl)
            }
        }
        .onChange(of: currentPrayer.narration?.audioUrl) { _ in activeCue=nil; followMode=RosaryFollowMode(); seekRequest=nil; speed=1; browseToken=nil }
        .accountRequiredPrompt(isPresented: $isShowingAccountRequired) {
            await progressStore.setFavorite(true, itemType: .prayer, itemID: currentPrayer.id)

        }
        .fullScreenCover(isPresented: $isShowingExpandedHeroImage) {
            if let imageURL {
                ExpandedPrayerImageView(url: imageURL) {
                    isShowingExpandedHeroImage = false
                }
            }
        }
        .task(id: "\(prayer.slug)-\(locale.rawValue)") {
            do {
                if let loaded = try await contentRepository.fetchPrayer(slug: prayer.slug, locale: locale) {
                    currentPrayer = loaded

                }
            } catch {
                currentPrayer = prayer

            }
        }
        .alert("Sanctuary", isPresented: Binding(get: { progressStore.actionError != nil }, set: { if !$0 { progressStore.actionError = nil } })) {
            Button("OK") { progressStore.actionError = nil }
        } message: { Text(localization.t(progressStore.actionError ?? "")) }
    }

    private func detailMetaChip(icon: String, text: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon)
                .font(.system(size: 13, weight: .bold))
                .foregroundStyle(AppTheme.glowGold)
            Text(text)
                .font(AppTheme.rounded(15, weight: .medium))
                .foregroundStyle(.white.opacity(0.9))
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(AppTheme.cardBackgroundSoft)
        .overlay(
            Capsule()
                .stroke(Color.white.opacity(0.1), lineWidth: 1)
        )
        .clipShape(Capsule())
    }
}

private struct PrayerSectionCard: View {
    let title: String
    let bodyText: String

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title)
                .font(AppTheme.rounded(22, weight: .bold))
                .foregroundStyle(AppTheme.cardText)
            Divider().background(AppTheme.cardText.opacity(0.2))
            Text(bodyText)
                .font(AppTheme.rounded(18, weight: .medium))
                .foregroundStyle(AppTheme.cardText.opacity(0.92))
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .appGlassCard(cornerRadius: 24)
    }
}

private struct PrayerHeroImage: View {
    let url: URL
    var isExpandable = false
    var onTap: () -> Void = {}

    var body: some View {
        GeometryReader { proxy in
            let containerSize = proxy.size
            let outerShape = RoundedRectangle(cornerRadius: 28, style: .continuous)
            let innerShape = RoundedRectangle(cornerRadius: 18, style: .continuous)

            ZStack {
                outerShape
                    .fill(AppTheme.cardBackground)

                AsyncImage(url: url) { phase in
                    switch phase {
                    case .empty:
                        ProgressView().tint(.white)
                    case .success(let image):
                        ZStack {
                            image
                                .resizable()
                                .scaledToFill()
                                .frame(width: containerSize.width, height: containerSize.height)
                                .clipped()
                                .blur(radius: 26)
                                .saturation(0.7)
                                .opacity(0.78)

                            image
                                .resizable()
                                .aspectRatio(contentMode: .fit)
                                .frame(
                                    width: max(containerSize.width - 24, 0),
                                    height: max(containerSize.height - 24, 0)
                                )
                                .frame(width: max(containerSize.width - 24, 0), height: max(containerSize.height - 24, 0))
                                .clipped()
                                .clipShape(innerShape)
                                .overlay(
                                    innerShape
                                        .stroke(Color.white.opacity(0.34), lineWidth: 1)
                                )
                        }
                        .frame(width: containerSize.width, height: containerSize.height)
                        .clipped()
                    case .failure:
                        Image(systemName: "photo")
                            .font(.system(size: 46))
                            .foregroundStyle(.white.opacity(0.7))
                    @unknown default:
                        EmptyView()
                    }
                }
                .frame(width: containerSize.width, height: containerSize.height)
            }
            .frame(width: containerSize.width, height: containerSize.height)
            .clipShape(outerShape)
            .overlay(
                outerShape
                    .stroke(Color.white.opacity(0.16), lineWidth: 1.5)
            )
            .overlay(alignment: .topTrailing) {
                if isExpandable {
                    Image(systemName: "arrow.up.left.and.arrow.down.right")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .background(AppTheme.cardBackgroundSoft)
                        .clipShape(Circle())
                        .padding(14)
                }
            }
            .contentShape(outerShape)
            .onTapGesture {
                if isExpandable {
                    onTap()
                }
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: 280)
        .clipped()
        .accessibilityAddTraits(isExpandable ? .isButton : [])
        .shadow(color: Color.black.opacity(0.22), radius: 18, x: 0, y: 10)
    }
}

private struct ExpandedPrayerImageView: View {
    let url: URL
    let onDismiss: () -> Void

    var body: some View {
        ZStack(alignment: .topTrailing) {
            Color.black.opacity(0.96)
                .ignoresSafeArea()
                .onTapGesture { onDismiss() }

            AsyncImage(url: url) { phase in
                switch phase {
                case .empty:
                    ProgressView().tint(.white)
                case .success(let image):
                    image
                        .resizable()
                        .aspectRatio(contentMode: .fit)
                        .padding(18)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                case .failure:
                    Image(systemName: "photo")
                        .font(.system(size: 54))
                        .foregroundStyle(.white.opacity(0.72))
                @unknown default:
                    EmptyView()
                }
            }
            .ignoresSafeArea()

            Button(action: onDismiss) {
                Image(systemName: "arrow.left")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: 48, height: 48)
                    .background(Color.white.opacity(0.16))
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
            .padding(.top, 18)
            .padding(.leading, 18)
        }
        .leftEdgeSwipeBack(onDismiss)
    }
}
