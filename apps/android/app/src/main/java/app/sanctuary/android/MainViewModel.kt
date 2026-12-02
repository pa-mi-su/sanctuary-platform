package app.sanctuary.android

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sanctuary.android.data.AuthRegistrationResponse
import app.sanctuary.android.data.LiturgicalDay
import app.sanctuary.android.data.NovenaCalendarDate
import app.sanctuary.android.data.NovenaDayDetail
import app.sanctuary.android.data.NovenaDetail
import app.sanctuary.android.data.NovenaSummary
import app.sanctuary.android.data.PrayerDetail
import app.sanctuary.android.data.PrayerSummary
import app.sanctuary.android.data.ReminderConfig
import app.sanctuary.android.data.SaintDateGroup
import app.sanctuary.android.data.SaintDetail
import app.sanctuary.android.data.SleepStory
import app.sanctuary.android.data.SaintSummary
import app.sanctuary.android.data.SanctuaryApiFactory
import app.sanctuary.android.data.SearchTerm
import app.sanctuary.android.data.SessionBootstrapResult
import app.sanctuary.android.data.SessionRepository
import app.sanctuary.android.data.StoredSession
import app.sanctuary.android.data.CommitmentStatus
import app.sanctuary.android.data.FavoriteItemType
import app.sanctuary.android.data.UserFavorite
import app.sanctuary.android.data.UserNovenaCommitment
import app.sanctuary.android.data.UserProfile
import app.sanctuary.android.ui.AppLanguage
import app.sanctuary.android.ui.SanctuaryStrings
import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SessionStatus {
    SignedOut,
    Loading,
    AwaitingConfirmation,
    Authenticated,
    Failed
}

data class SessionUiState(
    val status: SessionStatus = SessionStatus.Loading,
    val isBootstrapping: Boolean = false,
    val isSavingReminderPreferences: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val session: StoredSession? = null,
    val profile: UserProfile? = null,
    val pendingConfirmationEmail: String? = null,
    val pendingPasswordResetEmail: String? = null,
    val message: String? = null,
    val isErrorMessage: Boolean = false
)

data class ContentListUiState<T>(
    val allItems: List<T> = emptyList(),
    val items: List<T> = emptyList(),
    val isLoading: Boolean = false,
    val query: String = "",
    val error: String? = null
)

private data class SearchDocument(
    val itemId: String,
    val primaryText: String,
    val secondaryText: String = "",
    val auxiliaryText: String = ""
) {
    val normalizedPrimary: String = normalizeSearchText(primaryText)
    val normalizedSecondary: String = normalizeSearchText(secondaryText)
    val normalizedAuxiliary: String = normalizeSearchText(auxiliaryText)
    val primaryTokens: List<String> = normalizedPrimary.searchTokens()
    val secondaryTokens: List<String> = normalizedSecondary.searchTokens()
    val auxiliaryTokens: List<String> = normalizedAuxiliary.searchTokens()
}

data class TermSearchUiState(
    val terms: List<SearchTerm> = emptyList(),
    val selectedTerm: SearchTerm? = null,
    val novenas: List<NovenaSummary> = emptyList(),
    val saints: List<SaintSummary> = emptyList(),
    val isLoading: Boolean = false,
    val query: String = "",
    val error: String? = null,
    val loadedQuery: String? = null
)

data class ContentDetailUiState<T>(
    val item: T? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

data class NovenaProgressUiState(
    val commitments: List<UserNovenaCommitment> = emptyList(),
    val favorites: List<UserFavorite> = emptyList(),
    val pendingNovenaStarts: Set<String> = emptySet(),
    val pendingNovenaStops: Set<String> = emptySet(),
    val pendingNovenaCompletions: Set<String> = emptySet(),
    val saintNames: Map<String, String> = emptyMap(),
    val saintSlugs: Map<String, String> = emptyMap(),
    val novenaTitles: Map<String, String> = emptyMap(),
    val novenaDurations: Map<String, Int> = emptyMap(),
    val prayerTitles: Map<String, String> = emptyMap(),
    val prayerSlugs: Map<String, String> = emptyMap(),
    val novenaImages: Map<String, String> = emptyMap(),
    val saintImages: Map<String, String> = emptyMap(),
    val prayerImages: Map<String, String> = emptyMap(),
    val isLoading: Boolean = false,
    val error: String? = null
)

internal fun NovenaProgressUiState.withOptimisticFavorite(
    itemType: FavoriteItemType,
    itemId: String,
    enabled: Boolean,
    displayName: String? = null,
    slug: String? = null,
    durationDays: Int? = null,
    createdAt: String = Instant.now().toString()
): NovenaProgressUiState {
    val updatedFavorites = if (enabled) {
        favorites.filterNot { it.itemType == itemType && it.itemId == itemId } +
            UserFavorite(itemType, itemId, createdAt)
    } else {
        favorites.filterNot { it.itemType == itemType && it.itemId == itemId }
    }
    if (!enabled) {
        return copy(favorites = updatedFavorites, error = null)
    }

    val canonicalName = displayName?.trim()?.takeIf { it.isNotEmpty() }
    val canonicalSlug = slug?.trim()?.takeIf { it.isNotEmpty() }
    return when (itemType) {
        FavoriteItemType.Saint -> copy(
            favorites = updatedFavorites,
            saintNames = canonicalName?.let { saintNames + (itemId to it) } ?: saintNames,
            saintSlugs = canonicalSlug?.let { saintSlugs + (itemId to it) } ?: saintSlugs,
            error = null
        )
        FavoriteItemType.Novena -> copy(
            favorites = updatedFavorites,
            novenaTitles = canonicalName?.let { novenaTitles + (itemId to it) } ?: novenaTitles,
            novenaDurations = durationDays?.let { novenaDurations + (itemId to it) } ?: novenaDurations,
            error = null
        )
        FavoriteItemType.Prayer -> copy(
            favorites = updatedFavorites,
            prayerTitles = canonicalName?.let { prayerTitles + (itemId to it) } ?: prayerTitles,
            prayerSlugs = canonicalSlug?.let { prayerSlugs + (itemId to it) } ?: prayerSlugs,
            error = null
        )
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val reminderScheduler = AndroidReminderScheduler(application.applicationContext)
    private val repository = SessionRepository(
        context = application.applicationContext,
        api = SanctuaryApiFactory.create {
            _session.value.session?.idToken ?: _session.value.session?.accessToken
        }
    )
    private val pendingFavoriteToggles = mutableSetOf<String>()
    private val pendingNovenaStarts = mutableSetOf<String>()
    private val pendingNovenaStops = mutableSetOf<String>()

    private val _session = MutableStateFlow(
        SessionUiState(
            status = SessionStatus.Loading,
            isBootstrapping = true
        )
    )
    val session: StateFlow<SessionUiState> = _session.asStateFlow()

    private val _appLanguage = MutableStateFlow(AppLanguage.fromCode(repository.currentLanguage()))
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    private fun l10n() = SanctuaryStrings(_appLanguage.value)

    private val _saints = MutableStateFlow(ContentListUiState<SaintSummary>())
    val saints: StateFlow<ContentListUiState<SaintSummary>> = _saints.asStateFlow()
    private val _sleepStories = MutableStateFlow<List<SleepStory>>(emptyList())
    val sleepStories: StateFlow<List<SleepStory>> = _sleepStories.asStateFlow()
    private val _sleepScripture = MutableStateFlow<List<SleepStory>>(emptyList())
    val sleepScripture: StateFlow<List<SleepStory>> = _sleepScripture.asStateFlow()
    private var featuredSaintCatalog = emptyList<SaintSummary>()
    private val _featuredSaint = MutableStateFlow<SaintSummary?>(null)
    val featuredSaint: StateFlow<SaintSummary?> = _featuredSaint.asStateFlow()

    private val _novenas = MutableStateFlow(ContentListUiState<NovenaSummary>())
    val novenas: StateFlow<ContentListUiState<NovenaSummary>> = _novenas.asStateFlow()

    private val _intentionTerms = MutableStateFlow(TermSearchUiState())
    val intentionTerms: StateFlow<TermSearchUiState> = _intentionTerms.asStateFlow()

    private val _patronageTerms = MutableStateFlow(TermSearchUiState())
    private val intentionRequests = TermSearchRequests(viewModelScope, _intentionTerms, repository::searchIntentionTerms)
    private val patronageRequests = TermSearchRequests(viewModelScope, _patronageTerms, repository::searchPatronageTerms)
    val patronageTerms: StateFlow<TermSearchUiState> = _patronageTerms.asStateFlow()

    private val _prayers = MutableStateFlow(ContentListUiState<PrayerSummary>())
    val prayers: StateFlow<ContentListUiState<PrayerSummary>> = _prayers.asStateFlow()

    private val _rosaries = MutableStateFlow(ContentListUiState<PrayerSummary>())
    val rosaries: StateFlow<ContentListUiState<PrayerSummary>> = _rosaries.asStateFlow()

    private val _saintDetail = MutableStateFlow(ContentDetailUiState<SaintDetail>())
    val saintDetail: StateFlow<ContentDetailUiState<SaintDetail>> = _saintDetail.asStateFlow()

    private val _novenaDetail = MutableStateFlow(ContentDetailUiState<NovenaDetail>())
    val novenaDetail: StateFlow<ContentDetailUiState<NovenaDetail>> = _novenaDetail.asStateFlow()

    private val _prayerDetail = MutableStateFlow(ContentDetailUiState<PrayerDetail>())
    val prayerDetail: StateFlow<ContentDetailUiState<PrayerDetail>> = _prayerDetail.asStateFlow()

    private val _novenaProgress = MutableStateFlow(NovenaProgressUiState())
    val novenaProgress: StateFlow<NovenaProgressUiState> = _novenaProgress.asStateFlow()

    init {
        bootstrap()
    }

    fun bootstrap() {
        viewModelScope.launch {
            _session.update {
                it.copy(
                    status = SessionStatus.Loading,
                    isBootstrapping = true,
                    message = null,
                    isErrorMessage = false
                )
            }
            val result = runCatching {
                withTimeoutOrNull(10_000) { repository.bootstrap() }
                    ?: SessionBootstrapResult.signedOut()
            }.getOrElse { failure ->
                SessionBootstrapResult.signedOut()
            }
            if (result.authenticated) {
                _appLanguage.value = AppLanguage.fromCode(result.profile?.preferredLanguage ?: repository.currentLanguage())
                _session.value = SessionUiState(
                    status = SessionStatus.Authenticated,
                    isBootstrapping = false,
                    isSavingReminderPreferences = false,
                    session = result.session,
                    profile = result.profile
                )
                syncReminderScheduler(
                    profile = result.profile,
                    activeCommitmentCount = 0
                )
                loadInitialContent()
                refreshNovenaProgress()
                syncPushDevice()
            } else {
                if (repository.currentSession() == null) cancelAccountReminders()
                else AccountReminderSync.deferUntilAuthenticated(getApplication(), repository)
                _appLanguage.value = AppLanguage.fromCode(repository.currentLanguage())
                _session.value = SessionUiState(
                    status = if (repository.currentSession() == null) SessionStatus.SignedOut else SessionStatus.Failed,
                    message = result.errorMessage,
                    isBootstrapping = false,
                    isSavingReminderPreferences = false
                )
                loadInitialContent()
                _novenaProgress.value = NovenaProgressUiState()
                syncPushDevice()
            }
        }
    }

    private var accountFormGeneration = 0
    private var accountFormJob: kotlinx.coroutines.Job? = null

    fun abandonAccountForm() {
        accountFormGeneration++
        accountFormJob?.cancel()
        _session.update { current ->
            current.copy(
                status = if (current.session != null) current.status else SessionStatus.SignedOut,
                pendingConfirmationEmail = null, pendingPasswordResetEmail = null,
                message = null, isErrorMessage = false
            )
        }
    }

    fun register(firstName: String, lastName: String, email: String, password: String) {
        if (!beginAuthRequest()) return
        val generation = accountFormGeneration
        accountFormJob = viewModelScope.launch {
            runCatching {
                withTimeoutOrNull(15_000) {
                    repository.register(firstName, lastName, email, password)
                } ?: throw IllegalStateException(l10n().t("status.registerTimeout"))
            }.onSuccess { response: AuthRegistrationResponse ->
                if (generation != accountFormGeneration) return@onSuccess
                _session.value = SessionUiState(
                    status = SessionStatus.AwaitingConfirmation,
                    pendingConfirmationEmail = response.email,
                    message = "${l10n().t("auth.confirmationSentPrefix")} ${response.email}.",
                    isErrorMessage = false
                )
            }.onFailure { failure ->
                if (generation != accountFormGeneration) return@onFailure
                _session.value = SessionUiState(
                    status = SessionStatus.Failed,
                    pendingConfirmationEmail = email,
                    message = failure.message,
                    isErrorMessage = true
                )
            }
        }
    }

    fun confirmRegistration(code: String, password: String? = null) {
        val email = _session.value.pendingConfirmationEmail ?: return
        if (!beginAuthRequest()) return
        val generation = accountFormGeneration
        accountFormJob = viewModelScope.launch {
            var confirmationMessage: String? = null
            runCatching {
                val confirmation = withTimeoutOrNull(15_000) {
                    repository.confirm(email = email, code = code)
                } ?: throw IllegalStateException(l10n().t("status.confirmTimeout"))
                confirmationMessage = confirmation.message

                if (!password.isNullOrEmpty()) {
                    withTimeoutOrNull(15_000) {
                        repository.login(email, password)
                    } ?: throw IllegalStateException(l10n().t("status.loginTimeout"))
                } else {
                    null
                }
            }.onSuccess { loginResult ->
                if (generation != accountFormGeneration) return@onSuccess
                if (loginResult?.authenticated == true) {
                    applyAuthenticatedSession(loginResult)
                } else {
                    _session.value = _session.value.copy(
                        status = SessionStatus.SignedOut,
                        pendingConfirmationEmail = email,
                        message = confirmationMessage,
                        isErrorMessage = false
                    )
                }
            }.onFailure { failure ->
                if (generation != accountFormGeneration) return@onFailure
                _session.value = _session.value.copy(
                    status = SessionStatus.Failed,
                    message = failure.message,
                    isErrorMessage = true
                )
            }
        }
    }

    fun resendConfirmation() {
        val email = _session.value.pendingConfirmationEmail ?: return
        if (!beginAuthRequest()) return
        val generation = accountFormGeneration
        accountFormJob = viewModelScope.launch {
            runCatching {
                withTimeoutOrNull(15_000) {
                    repository.resendConfirmation(email)
                } ?: throw IllegalStateException(l10n().t("status.resendTimeout"))
            }
                .onSuccess { response ->
                    if (generation != accountFormGeneration) return@onSuccess
                    _session.value = _session.value.copy(
                        status = SessionStatus.AwaitingConfirmation,
                        message = response.message,
                        isErrorMessage = false
                    )
                }.onFailure { failure ->
                    if (generation != accountFormGeneration) return@onFailure
                    _session.value = _session.value.copy(
                        status = SessionStatus.Failed,
                        message = failure.message,
                        isErrorMessage = true
                    )
                }
        }
    }

    fun forgotPassword(email: String) {
        if (!beginAuthRequest()) return
        val generation = accountFormGeneration
        accountFormJob = viewModelScope.launch {
            runCatching {
                withTimeoutOrNull(15_000) {
                    repository.forgotPassword(email)
                } ?: throw IllegalStateException(l10n().t("status.forgotTimeout"))
            }
                .onSuccess { response ->
                    if (generation != accountFormGeneration) return@onSuccess
                    _session.value = SessionUiState(
                        status = SessionStatus.SignedOut,
                        pendingPasswordResetEmail = email,
                        message = response.message,
                        isErrorMessage = false
                    )
                }.onFailure { failure ->
                    if (generation != accountFormGeneration) return@onFailure
                    _session.value = SessionUiState(
                        status = SessionStatus.Failed,
                        pendingPasswordResetEmail = email,
                        message = failure.message,
                        isErrorMessage = true
                    )
                }
        }
    }

    fun resetPassword(email: String, code: String, newPassword: String) {
        if (!beginAuthRequest()) return
        val generation = accountFormGeneration
        accountFormJob = viewModelScope.launch {
            runCatching {
                withTimeoutOrNull(15_000) {
                    repository.resetPassword(email, code, newPassword)
                } ?: throw IllegalStateException(l10n().t("status.resetTimeout"))
            }
                .onSuccess { result ->
                    if (generation != accountFormGeneration) return@onSuccess
                    if (result.authenticated) {
                        applyAuthenticatedSession(result)
                    } else {
                        _session.value = SessionUiState(
                            status = SessionStatus.Failed,
                            pendingPasswordResetEmail = email,
                            message = result.errorMessage ?: l10n().t("status.loginFailed"),
                            isErrorMessage = true
                        )
                    }
                }.onFailure { failure ->
                    if (generation != accountFormGeneration) return@onFailure
                    _session.value = SessionUiState(
                        status = SessionStatus.Failed,
                        pendingPasswordResetEmail = email,
                        message = failure.message,
                        isErrorMessage = true
                    )
                }
        }
    }

    fun login(email: String, password: String) {
        if (!beginAuthRequest()) return
        val generation = accountFormGeneration
        accountFormJob = viewModelScope.launch {
            runCatching {
                withTimeoutOrNull(15_000) {
                    repository.login(email, password)
                } ?: throw IllegalStateException(l10n().t("status.loginTimeout"))
            }
                .onSuccess { result ->
                    if (generation != accountFormGeneration) return@onSuccess
                    if (result.authenticated) {
                        applyAuthenticatedSession(result)
                    } else {
                        cancelAccountReminders()
                        _session.value = SessionUiState(
                            status = SessionStatus.Failed,
                            message = result.errorMessage ?: l10n().t("status.loginFailed"),
                            isErrorMessage = true
                        )
                    }
                }.onFailure { failure ->
                    if (generation != accountFormGeneration) return@onFailure
                    _session.value = SessionUiState(
                        status = SessionStatus.Failed,
                        message = failure.message,
                        isErrorMessage = true
                    )
                }
        }
    }

    private val _homeNavigation = MutableStateFlow(0)
    val homeNavigation: StateFlow<Int> = _homeNavigation.asStateFlow()
    val announcementRequest = MutableStateFlow<String?>(null)
    fun openAnnouncement(id:String){announcementRequest.value=id}
    fun consumeAnnouncement(){announcementRequest.value=null}
    fun openHome() { closeSaintDetail(); closeNovenaDetail(); closePrayerDetail(); _homeNavigation.value += 1 }

    fun syncPushDevice() {
        if (_session.value.status != SessionStatus.Loading) {
            if (_session.value.profile == null && repository.currentSession() != null) {
                AccountReminderSync.deferUntilAuthenticated(getApplication(), repository)
            } else AccountReminderSync.configure(getApplication(), repository, _session.value.profile?.userId)
            if (_session.value.status == SessionStatus.Authenticated) viewModelScope.launch { AccountReminderSync.refresh() }
        }
        viewModelScope.launch { runCatching { AndroidPushNotifications.sync(getApplication(), repository) } }
    }

    fun retrySessionOnResume() {
        if (_session.value.status == SessionStatus.Failed && repository.currentSession() != null) bootstrap()
    }

    fun logout() {
        sleepLibraryJob?.cancel(); sleepLibraryRefresh.clear(); _sleepStories.value = emptyList(); _sleepScripture.value = emptyList()
        repository.logout()
        cancelAccountReminders()
        _session.value = SessionUiState(status = SessionStatus.SignedOut, isSavingReminderPreferences = false)
        syncPushDevice()
        _novenaProgress.value = NovenaProgressUiState()
        loadInitialContent()
    }

    fun deleteAccount() {
        val current = _session.value
        if (current.status != SessionStatus.Authenticated || current.isDeletingAccount) return

        viewModelScope.launch {
            _session.update {
                it.copy(
                    isDeletingAccount = true,
                    message = null,
                    isErrorMessage = false
                )
            }

            runCatching {
                withTimeoutOrNull(20_000) {
                    repository.deleteAccount()
                } ?: throw IllegalStateException(l10n().t("status.deleteAccountTimeout"))
            }.onSuccess {
                cancelAccountReminders()
                _session.value = SessionUiState(status = SessionStatus.SignedOut)
                syncPushDevice()
                _novenaProgress.value = NovenaProgressUiState()
                loadInitialContent()
            }.onFailure { failure ->
                _session.update {
                    it.copy(
                        status = SessionStatus.Authenticated,
                        isDeletingAccount = false,
                        message = failure.message ?: l10n().t("status.deleteAccountFailed"),
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    private fun applyAuthenticatedSession(result: SessionBootstrapResult) {
        _novenaProgress.update { it.copy(isLoading = true, error = null) }
        _session.value = SessionUiState(
            status = SessionStatus.Authenticated,
            isBootstrapping = false,
            isSavingReminderPreferences = false,
            session = result.session,
            profile = result.profile
        )
        syncReminderScheduler(
            profile = result.profile,
            activeCommitmentCount = 0
        )
        loadInitialContent()
        refreshNovenaProgress()
        syncPushDevice()
    }

    fun updateLanguage(language: AppLanguage) {
        if (_appLanguage.value == language) return
        viewModelScope.launch {
            _appLanguage.value = language
            runCatching { repository.updatePreferredLanguage(language.code) }
                .onSuccess { updatedProfile ->
                    if (updatedProfile != null) {
                        syncReminderScheduler(
                            profile = updatedProfile,
                            activeCommitmentCount = _novenaProgress.value.commitments.count { it.status == CommitmentStatus.Active }
                        )
                        _session.update {
                            it.copy(
                                status = SessionStatus.Authenticated,
                                profile = updatedProfile,
                                message = null,
                                isErrorMessage = false
                            )
                        }
                    }
                }
            loadInitialContent()
            refreshNovenaProgress()
        }
    }

    fun updateReminderPreferences(novenaEnabled: Boolean, dailyEnabled: Boolean) {
        val previousProfile = _session.value.profile ?: return
        if (_session.value.status != SessionStatus.Authenticated) return

        viewModelScope.launch {
            _session.update {
                it.copy(
                    isSavingReminderPreferences = true,
                    profile = previousProfile.copy(
                        novenaRemindersEnabled = novenaEnabled,
                        feastRemindersEnabled = dailyEnabled
                    ),
                    message = null,
                    isErrorMessage = false
                )
            }

            runCatching {
                repository.updateReminderPreferences(
                    novenaEnabled = novenaEnabled,
                    dailyEnabled = dailyEnabled
                )
            }.onSuccess { updatedProfile ->
                syncReminderScheduler(
                    profile = updatedProfile,
                    activeCommitmentCount = _novenaProgress.value.commitments.count { it.status == CommitmentStatus.Active }
                )
                _session.update {
                    it.copy(
                        status = SessionStatus.Authenticated,
                        isSavingReminderPreferences = false,
                        profile = updatedProfile,
                        message = if (novenaEnabled || dailyEnabled) {
                            l10n().t("status.remindersUpdated")
                        } else {
                            l10n().t("status.remindersOff")
                        },
                        isErrorMessage = false
                    )
                }
            }.onFailure { failure ->
                _session.update {
                    it.copy(
                        status = SessionStatus.Authenticated,
                        isSavingReminderPreferences = false,
                        profile = previousProfile,
                        message = failure.message,
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun updateSaintQuery(query: String) {
        _saints.update { it.copy(query = query) }
        filterSaints()
    }

    fun updateNovenaQuery(query: String) {
        _novenas.update { it.copy(query = query) }
        filterNovenas()
    }

    fun updatePrayerQuery(query: String) {
        _prayers.update { it.copy(query = query) }
        filterPrayers()
    }

    fun updateRosaryQuery(query: String) {
        _rosaries.update { it.copy(query = query) }
        filterRosaries()
    }

    fun updateIntentionTermQuery(query: String) {
        if (_intentionTerms.value.query == query) return
        _intentionTerms.update { it.copy(query = query, selectedTerm = null, novenas = emptyList(), saints = emptyList(), isLoading = false, error = null) }
        intentionRequests.load(debounce = true)
    }

    fun updatePatronageTermQuery(query: String) {
        if (_patronageTerms.value.query == query) return
        _patronageTerms.update { it.copy(query = query, selectedTerm = null, novenas = emptyList(), saints = emptyList(), isLoading = false, error = null) }
        patronageRequests.load(debounce = true)
    }

    fun refreshDailyFeaturedSaint(items: List<SaintSummary> = featuredSaintCatalog) {
        if (items.isEmpty()) return
        featuredSaintCatalog = items
        val preferences = getApplication<Application>().getSharedPreferences("featured-saint", android.content.Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now().toString()
        val selected = selectDailyFeaturedSaint(items, today, preferences.getString("day", null), preferences.getString("id", null))
        _featuredSaint.value = selected
        if (selected != null) {
            val cached = org.json.JSONObject().put("id", selected.id).put("slug", selected.slug)
                .put("name", selected.name).put("imageURL", selected.imageUrl).toString()
            preferences.edit().putString("day", today).putString("id", selected.id).putString("cached", cached).apply()
        }
    }

    fun loadSaints() {
        if (_saints.value.allItems.isNotEmpty()) {
            filterSaints()
            return
        }
        viewModelScope.launch {
            _saints.update { it.copy(isLoading = true, error = null) }
            runCatching {
                repository.listSaints("")
            }.onSuccess { items ->
                refreshDailyFeaturedSaint(items)
                _saints.value = _saints.value.copy(allItems = items, isLoading = false, error = null)
                filterSaints()
            }.onFailure { failure ->
                _saints.value = _saints.value.copy(isLoading = false, error = failure.message)
            }
        }
    }

    fun loadNovenas() {
        if (_novenas.value.allItems.isNotEmpty()) {
            filterNovenas()
            return
        }
        viewModelScope.launch {
            _novenas.update { it.copy(isLoading = true, error = null) }
            runCatching {
                repository.listNovenas("")
            }.onSuccess { items ->
                _novenas.value = _novenas.value.copy(allItems = items, isLoading = false, error = null)
                filterNovenas()
            }.onFailure { failure ->
                _novenas.value = _novenas.value.copy(isLoading = false, error = failure.message)
            }
        }
    }

    fun loadPrayers() {
        if (_prayers.value.allItems.isNotEmpty()) {
            filterPrayers()
            return
        }
        viewModelScope.launch {
            _prayers.update { it.copy(isLoading = true, error = null) }
            runCatching {
                repository.listPrayers("")
            }.onSuccess { items ->
                _prayers.value = _prayers.value.copy(allItems = items, isLoading = false, error = null)
                filterPrayers()
            }.onFailure { failure ->
                _prayers.value = _prayers.value.copy(isLoading = false, error = failure.message)
            }
        }
    }

    fun loadRosaries() {
        if (_rosaries.value.allItems.isNotEmpty()) {
            filterRosaries()
            return
        }
        viewModelScope.launch {
            _rosaries.update { it.copy(isLoading = true, error = null) }
            runCatching {
                repository.listRosaries("")
            }.onSuccess { items ->
                _rosaries.value = _rosaries.value.copy(allItems = items, isLoading = false, error = null)
                filterRosaries()
            }.onFailure { failure ->
                _rosaries.value = _rosaries.value.copy(isLoading = false, error = failure.message)
            }
        }
    }

    fun loadIntentionTerms() {
        intentionRequests.load()
    }

    fun loadPatronageTerms() {
        patronageRequests.load()
    }

    fun clearSelectedIntentionTerm() {
        val previous = _intentionTerms.value
        _intentionTerms.update { it.copy(selectedTerm = null, novenas = emptyList(), saints = emptyList()) }
        // A term may have been opened while its query debounce was pending.
        if (previous.selectedTerm != null && previous.loadedQuery != previous.query) intentionRequests.load()
    }

    fun clearSelectedPatronageTerm() {
        val previous = _patronageTerms.value
        _patronageTerms.update { it.copy(selectedTerm = null, novenas = emptyList(), saints = emptyList()) }
        // A term may have been opened while its query debounce was pending.
        if (previous.selectedTerm != null && previous.loadedQuery != previous.query) patronageRequests.load()
    }

    fun selectIntentionTerm(term: SearchTerm, onSingleNovena: (String) -> Unit) {
        intentionRequests.cancel()
        viewModelScope.launch {
            _intentionTerms.update { it.copy(selectedTerm = term, isLoading = true, error = null, novenas = emptyList()) }
            runCatching {
                repository.listNovenasByIntention(term.key)
            }.onSuccess { novenas ->
                if (novenas.size == 1) {
                    _intentionTerms.update { it.copy(novenas = novenas, isLoading = false, error = null) }
                    onSingleNovena(novenas.first().slug)
                } else {
                    _intentionTerms.update { it.copy(novenas = novenas, isLoading = false, error = null) }
                }
            }.onFailure { failure ->
                _intentionTerms.update { it.copy(isLoading = false, error = failure.message) }
            }
        }
    }

    fun selectPatronageTerm(term: SearchTerm, onSingleSaint: (String) -> Unit) {
        patronageRequests.cancel()
        viewModelScope.launch {
            _patronageTerms.update { it.copy(selectedTerm = term, isLoading = true, error = null, saints = emptyList()) }
            runCatching {
                repository.listSaintsByPatronage(term.key)
            }.onSuccess { saints ->
                if (saints.size == 1) {
                    _patronageTerms.update { it.copy(saints = saints, isLoading = false, error = null) }
                    onSingleSaint(saints.first().slug)
                } else {
                    _patronageTerms.update { it.copy(saints = saints, isLoading = false, error = null) }
                }
            }.onFailure { failure ->
                _patronageTerms.update { it.copy(isLoading = false, error = failure.message) }
            }
        }
    }

    private fun filterSaints() {
        _saints.update { state ->
            state.copy(
                items = rankSearchResults(
                    query = state.query,
                    items = state.allItems,
                    document = { saint ->
                        SearchDocument(
                            itemId = saint.id,
                            primaryText = saint.name,
                            secondaryText = saint.slug,
                            auxiliaryText = listOfNotNull(saint.summary).joinToString(" ")
                        )
                    }
                )
            )
        }
    }

    private fun filterNovenas() {
        _novenas.update { state ->
            state.copy(
                items = rankSearchResults(
                    query = state.query,
                    items = state.allItems,
                    document = { novena ->
                        SearchDocument(
                            itemId = novena.id,
                            primaryText = novena.title,
                            secondaryText = novena.slug,
                            auxiliaryText = novena.description
                        )
                    }
                )
            )
        }
    }

    private fun filterPrayers() {
        _prayers.update { state ->
            state.copy(
                items = rankSearchResults(
                    query = state.query,
                    items = state.allItems,
                    document = { prayer ->
                        SearchDocument(
                            itemId = prayer.id,
                            primaryText = prayer.title,
                            secondaryText = "${prayer.category} ${prayer.slug}",
                            auxiliaryText = prayer.bodyPreview
                        )
                    }
                )
            )
        }
    }

    private fun filterRosaries() {
        _rosaries.update { state ->
            state.copy(
                items = rankSearchResults(
                    query = state.query,
                    items = state.allItems,
                    document = { prayer ->
                        SearchDocument(
                            itemId = prayer.id,
                            primaryText = prayer.title,
                            secondaryText = "${prayer.category} ${prayer.slug}",
                            auxiliaryText = prayer.bodyPreview
                        )
                    }
                )
            )
        }
    }

    fun openSaint(slug: String) {
        viewModelScope.launch {
            _saintDetail.value = ContentDetailUiState(isLoading = true)
            runCatching {
                repository.fetchSaintDetail(slug)
            }.onSuccess { detail ->
                _saintDetail.value = ContentDetailUiState(item = detail)
            }.onFailure { failure ->
                _saintDetail.value = ContentDetailUiState(error = failure.message)
            }
        }
    }

    fun closeSaintDetail() {
        _saintDetail.value = ContentDetailUiState()
    }

    fun openNovena(slug: String) {
        viewModelScope.launch {
            _novenaDetail.value = ContentDetailUiState(isLoading = true)
            runCatching {
                repository.fetchNovenaDetail(slug)
            }.onSuccess { detail ->
                _novenaDetail.value = ContentDetailUiState(item = detail)
            }.onFailure { failure ->
                _novenaDetail.value = ContentDetailUiState(error = failure.message)
            }
        }
    }

    fun closeNovenaDetail() {
        _novenaDetail.value = ContentDetailUiState()
    }

    fun refreshNovenaProgress() {
        if (_session.value.status != SessionStatus.Authenticated) {
            cancelAccountReminders()
            _novenaProgress.value = NovenaProgressUiState()
            return
        }

        val owner = _session.value.profile?.userId
        val revision = progressRevision
        _novenaProgress.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.listNovenaCommitments() }
                .onSuccess { commitments ->
                    runCatching { repository.listFavorites() }
                        .onSuccess { favorites ->
                            val novenaIds = (commitments.map { it.novenaId } + favorites.filter { it.itemType == FavoriteItemType.Novena }.map { it.itemId })
                                .distinct()
                            val saintIds = favorites.filter { it.itemType == FavoriteItemType.Saint }.map { it.itemId }.distinct()
                            val prayerIds = favorites.filter { it.itemType == FavoriteItemType.Prayer }.map { it.itemId }.distinct()

                            val novenaDetails = novenaIds.associateWith { id ->
                                runCatching { repository.fetchNovenaDetail(id) }.getOrNull()
                            }
                            val prayerDetails = prayerIds.associateWith { id ->
                                runCatching { repository.fetchPrayerDetail(id) }.getOrNull()
                            }
                            val allSaints = runCatching { repository.listSaints("") }.getOrNull().orEmpty()
                            val saintSummaries = saintIds.associateWith { id ->
                                allSaints.firstOrNull { it.id == id || it.slug == id }
                            }
                            val saintDetails = saintIds.associateWith { id ->
                                val slug = saintSummaries[id]?.slug ?: id
                                runCatching { repository.fetchSaintDetail(slug) }.getOrNull()
                            }
                            val saintNames = saintIds.mapNotNull { id ->
                                (saintDetails[id]?.name ?: saintSummaries[id]?.name)?.let { id to it }
                            }.toMap()
                            val saintSlugs = saintIds.mapNotNull { id ->
                                (saintDetails[id]?.slug ?: saintSummaries[id]?.slug)?.let { id to it }
                            }.toMap()
                            val activeCommitmentCount = commitments.count { it.status == CommitmentStatus.Active }
                            syncReminderScheduler(
                                profile = _session.value.profile,
                                activeCommitmentCount = activeCommitmentCount
                            )

                            if (_session.value.profile?.userId != owner) return@onSuccess
                            if (progressRevision != revision) { _novenaProgress.update { it.copy(isLoading=false) }; return@onSuccess }
                            val existing = _novenaProgress.value
                            _novenaProgress.value = NovenaProgressUiState(
                                commitments = commitments,
                                favorites = favorites,
                                pendingNovenaStarts = existing.pendingNovenaStarts,
                                pendingNovenaStops = existing.pendingNovenaStops,
                                pendingNovenaCompletions = existing.pendingNovenaCompletions,
                                novenaImages = existing.novenaImages + novenaDetails.mapNotNull { (id, detail) -> detail?.imageUrl?.let { id to it } }.toMap(),
                                saintImages = existing.saintImages + saintIds.mapNotNull { id -> (saintDetails[id]?.imageUrl ?: saintSummaries[id]?.imageUrl)?.let { id to it } }.toMap(),
                                prayerImages = existing.prayerImages + prayerDetails.mapNotNull { (id, detail) -> detail?.imageUrl?.let { id to it } }.toMap(),
                                saintNames = existing.saintNames + saintNames,
                                saintSlugs = existing.saintSlugs + saintSlugs,
                                novenaTitles = existing.novenaTitles + novenaDetails.mapNotNull { (id, detail) -> detail?.let { id to it.title } }.toMap(),
                                novenaDurations = existing.novenaDurations + novenaDetails.mapNotNull { (id, detail) -> detail?.let { id to it.durationDays } }.toMap(),
                                prayerTitles = existing.prayerTitles + prayerDetails.mapNotNull { (id, detail) -> detail?.let { id to it.title } }.toMap(),
                                prayerSlugs = existing.prayerSlugs + prayerDetails.mapNotNull { (id, detail) -> detail?.let { id to it.slug } }.toMap(),
                                isLoading = false
                            )
                        }.onFailure { failure ->
                            val existing = _novenaProgress.value
                            _novenaProgress.value = NovenaProgressUiState(
                                commitments = commitments,
                                favorites = existing.favorites,
                                pendingNovenaStarts = existing.pendingNovenaStarts,
                                pendingNovenaStops = existing.pendingNovenaStops,
                                pendingNovenaCompletions = existing.pendingNovenaCompletions,
                                novenaImages = existing.novenaImages,
                                saintImages = existing.saintImages,
                                prayerImages = existing.prayerImages,
                                saintNames = existing.saintNames,
                                saintSlugs = existing.saintSlugs,
                                novenaTitles = existing.novenaTitles,
                                novenaDurations = existing.novenaDurations,
                                prayerTitles = existing.prayerTitles,
                                prayerSlugs = existing.prayerSlugs,
                                isLoading = false,
                                error = failure.message
                            )
                        }
                }.onFailure { failure ->
                    _novenaProgress.update { it.copy(isLoading = false, error = failure.message) }
                }
        }
    }

    fun startNovena(novenaId: String) {
        if (_session.value.status != SessionStatus.Authenticated) return
        if (novenaId in pendingNovenaStops || novenaId in completingDays || !pendingNovenaStarts.add(novenaId)) {
            return
        }
        progressRevision++
        val previousProgress = _novenaProgress.value
        val previousProfile = _session.value.profile
        val wasAlreadyActive = previousProgress.commitments.any {
            it.novenaId == novenaId && it.status == CommitmentStatus.Active
        }
        val now = Instant.now().toString()

        _novenaProgress.update { progress ->
            val activeCommitment = UserNovenaCommitment(
                novenaId = novenaId,
                startedAt = now,
                currentDay = 1,
                completedDays = emptyList(),
                reminder = ReminderConfig(
                    enabled = false,
                    morningHour = null,
                    eveningHour = null,
                    timeZoneId = java.util.TimeZone.getDefault().id
                ),
                status = CommitmentStatus.Active,
                updatedAt = now
            )
            progress.copy(
                commitments = progress.commitments
                    .filterNot { it.novenaId == novenaId }
                    .plus(activeCommitment),
                pendingNovenaStarts = progress.pendingNovenaStarts + novenaId,
                error = null
            )
        }
        if (!wasAlreadyActive) {
            updateActiveNovenaCount(1)
        }

        viewModelScope.launch {
            runCatching { repository.startNovena(novenaId) }
                .onSuccess { commitment ->
                    pendingNovenaStarts.remove(novenaId)
                    _novenaProgress.update { progress ->
                        progress.copy(
                            commitments = progress.commitments
                                .filterNot { it.novenaId == novenaId }
                                .plus(commitment),
                            pendingNovenaStarts = progress.pendingNovenaStarts - novenaId,
                            error = null
                        )
                    }
                }.onFailure { failure ->
                    pendingNovenaStarts.remove(novenaId)
                    _novenaProgress.value = previousProgress.copy(error = failure.message)
                    _session.update { it.copy(profile = previousProfile) }
                }
        }
    }

    private fun updateActiveNovenaCount(delta: Int) {
        _session.update { sessionState ->
            val profile = sessionState.profile ?: return@update sessionState
            sessionState.copy(profile = profile.copy(activeNovenaCount = (profile.activeNovenaCount + delta).coerceAtLeast(0)))
        }
    }

    fun stopNovena(novenaId: String) {
        if (_session.value.status != SessionStatus.Authenticated) return
        if (novenaId in pendingNovenaStarts || novenaId in completingDays || !pendingNovenaStops.add(novenaId)) {
            return
        }
        progressRevision++
        val previousProgress = _novenaProgress.value
        val previousProfile = _session.value.profile
        val owner = _session.value.profile?.userId
        val hadActiveCommitment = previousProgress.commitments.any {
            it.novenaId == novenaId && it.status == CommitmentStatus.Active
        }

        _novenaProgress.update { it.copy(pendingNovenaStops = it.pendingNovenaStops + novenaId, error = null) }

        viewModelScope.launch {
            runCatching { repository.stopNovena(novenaId) }
                .onSuccess {
                    pendingNovenaStops.remove(novenaId)
                    if (_session.value.profile?.userId == owner) {
                        progressRevision++
                        _novenaProgress.update { it.copy(
                            commitments = it.commitments.filterNot { row -> row.novenaId == novenaId },
                            pendingNovenaStops = it.pendingNovenaStops - novenaId,
                            error = null
                        ) }
                        if (hadActiveCommitment) updateActiveNovenaCount(-1)
                    }
                }.onFailure { failure ->
                    pendingNovenaStops.remove(novenaId)
                    if (_session.value.profile?.userId == owner) _novenaProgress.update {
                        it.copy(pendingNovenaStops = it.pendingNovenaStops - novenaId, error = failure.message)
                    }
                }
        }
    }

    private var progressRevision = 0
    private val completingDays = mutableSetOf<String>()
    fun completeNovenaDay(novenaId: String, totalDays: Int) {
        if (_session.value.status != SessionStatus.Authenticated || novenaId in pendingNovenaStarts || novenaId in pendingNovenaStops || !completingDays.add(novenaId)) return
        progressRevision++
        val owner = _session.value.profile?.userId
        val current = _novenaProgress.value.commitments.firstOrNull { it.novenaId == novenaId && it.status == CommitmentStatus.Active }
        if (current == null) { completingDays.remove(novenaId); return }
        val end = current.currentDay >= maxOf(1, totalDays)
        val optimistic = current.copy(currentDay = if (end) maxOf(1, totalDays) else current.currentDay + 1,
            completedDays = (current.completedDays + current.currentDay).distinct().sorted(),
            status = if (end) CommitmentStatus.Completed else CommitmentStatus.Active)
        _novenaProgress.update { it.copy(commitments = it.commitments.map { row -> if (row.novenaId == novenaId) optimistic else row }, pendingNovenaCompletions = it.pendingNovenaCompletions + novenaId, error = null) }
        viewModelScope.launch {
            try {
                val saved = repository.completeCurrentNovenaDay(novenaId, totalDays, current)
                if (_session.value.profile?.userId == owner) {
                    progressRevision++
                    _novenaProgress.update { it.copy(commitments = it.commitments.map { row -> if (row.novenaId == novenaId) saved else row }) }
                }
            } catch (failure: Exception) {
                if (_session.value.profile?.userId == owner) _novenaProgress.update { it.copy(commitments = it.commitments.map { row -> if (row.novenaId == novenaId) current else row }, error = failure.message) }
            } finally {
                completingDays.remove(novenaId)
                if (_session.value.profile?.userId == owner) _novenaProgress.update { it.copy(pendingNovenaCompletions = it.pendingNovenaCompletions - novenaId) }
            }
        }
    }

    fun toggleFavorite(
        itemType: FavoriteItemType,
        itemId: String,
        displayName: String? = null,
        slug: String? = null,
        durationDays: Int? = null
    ) {
        if (_session.value.status != SessionStatus.Authenticated) return
        val mutationKey = "${itemType.name}:$itemId"
        if (!pendingFavoriteToggles.add(mutationKey)) {
            return
        }
        progressRevision++
        val previousProgress = _novenaProgress.value
        val previousProfile = _session.value.profile
        val currentlyFavorite = previousProgress.favorites.any { it.itemType == itemType && it.itemId == itemId }
        val nextFavorite = !currentlyFavorite

        _novenaProgress.update { progress ->
            progress.withOptimisticFavorite(
                itemType = itemType,
                itemId = itemId,
                enabled = nextFavorite,
                displayName = displayName,
                slug = slug,
                durationDays = durationDays
            )
        }
        updateFavoriteCount(itemType, if (nextFavorite) 1 else -1)

        viewModelScope.launch {
            runCatching {
                repository.toggleFavorite(
                    itemType = itemType,
                    itemId = itemId,
                    enabled = nextFavorite
                )
            }.onSuccess {
                pendingFavoriteToggles.remove(mutationKey)
                refreshNovenaProgress()
            }.onFailure { failure ->
                pendingFavoriteToggles.remove(mutationKey)
                _novenaProgress.value = previousProgress.copy(error = failure.message)
                _session.update { it.copy(profile = previousProfile) }
            }
        }
    }

    private fun updateFavoriteCount(itemType: FavoriteItemType, delta: Int) {
        _session.update { sessionState ->
            val profile = sessionState.profile ?: return@update sessionState
            val updatedProfile = when (itemType) {
                FavoriteItemType.Saint -> profile.copy(favoriteSaintCount = (profile.favoriteSaintCount + delta).coerceAtLeast(0))
                FavoriteItemType.Novena -> profile.copy(favoriteNovenaCount = (profile.favoriteNovenaCount + delta).coerceAtLeast(0))
                FavoriteItemType.Prayer -> profile.copy(favoritePrayerCount = (profile.favoritePrayerCount + delta).coerceAtLeast(0))
            }
            sessionState.copy(profile = updatedProfile)
        }
    }

    fun openPrayer(slug: String) {
        viewModelScope.launch {
            _prayerDetail.value = ContentDetailUiState(isLoading = true)
            runCatching {
                repository.fetchPrayerDetail(slug)
            }.onSuccess { detail ->
                _prayerDetail.value = ContentDetailUiState(item = detail)
            }.onFailure { failure ->
                _prayerDetail.value = ContentDetailUiState(error = failure.message)
            }
        }
    }

    fun closePrayerDetail() {
        _prayerDetail.value = ContentDetailUiState()
    }

    private var sleepLibraryJob: kotlinx.coroutines.Job? = null
    private val sleepLibraryRefresh = SleepLibraryRefreshPolicy()
    private var sleepLibraryScope: Pair<String?, String>? = null
    fun loadSleepLibrary() {
        val owner = _session.value.session?.email
        val language = repository.currentLanguage()
        val scope = owner to language
        if (sleepLibraryScope == scope && (sleepLibraryJob?.isActive == true ||
                !sleepLibraryRefresh.needsRefresh(owner, language, android.os.SystemClock.elapsedRealtime()))) return
        sleepLibraryJob?.cancel()
        if (sleepLibraryScope != scope) {
            _sleepStories.value = emptyList(); _sleepScripture.value = emptyList()
            sleepLibraryScope = scope
        }
        sleepLibraryJob = viewModelScope.launch {
            val stories = runCatching { if (owner == null) repository.listSleepPreviews() else repository.listSleepStories() }.getOrNull()
            if (stories != null && kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true && owner == _session.value.session?.email && language == repository.currentLanguage()) _sleepStories.value = stories.filter { it.kind != "scripture" }
            val scripture = runCatching { if (owner == null) repository.listSleepPreviews("scripture") else repository.listSleepStories("scripture") }.getOrNull()
            if (scripture != null && kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true && owner == _session.value.session?.email && language == repository.currentLanguage()) _sleepScripture.value = scripture.filter { it.kind == "scripture" }
            if (stories != null && scripture != null && kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true &&
                owner == _session.value.session?.email && language == repository.currentLanguage()) {
                sleepLibraryRefresh.loaded(owner, language, android.os.SystemClock.elapsedRealtime())
            }
        }
    }
    suspend fun sleepStoryDetail(slug: String): SleepStory = repository.sleepStoryDetail(slug)

    private fun loadInitialContent() {
        if (_featuredSaint.value == null) {
            val fallback = runCatching {
                val data = getApplication<Application>().assets.open("featured_saints.json").bufferedReader().use { it.readText() }
                val rows = org.json.JSONArray(data)
                (0 until rows.length()).map { index ->
                    val row = rows.getJSONObject(index)
                    SaintSummary(row.getString("id"), row.getString("slug"),
                        row.getJSONObject("nameByLocale").optString(repository.currentLanguage(), row.getString("name")),
                        "", null, row.getString("imageURL"))
                }
            }.getOrDefault(emptyList())
            val cached = runCatching {
                val saved = getApplication<Application>().getSharedPreferences("featured-saint", android.content.Context.MODE_PRIVATE).getString("cached", null)
                saved?.let { raw -> org.json.JSONObject(raw).let { row ->
                    SaintSummary(row.getString("id"), row.getString("slug"), row.getString("name"), "", null, row.getString("imageURL"))
                } }
            }.getOrNull()
            refreshDailyFeaturedSaint(listOfNotNull(cached) + fallback)
        }
        loadSaints()
        loadNovenas()
        loadPrayers()
        loadRosaries()
    }

    private fun cancelAccountReminders() {
        AccountReminderSync.configure(getApplication(), repository, null)
        reminderScheduler.cancelAll()
    }

    private fun syncReminderScheduler(profile: UserProfile?, activeCommitmentCount: Int) {
        if (profile == null) {
            cancelAccountReminders()
            return
        }
        reminderScheduler.syncDigestReminder(
            activeCommitmentCount = activeCommitmentCount,
            novenaEnabled = profile.novenaRemindersEnabled,
            generalDailyEnabled = profile.feastRemindersEnabled
        )
    }

    private fun beginAuthRequest(): Boolean {
        if (_session.value.status == SessionStatus.Loading) return false
        _session.update {
            it.copy(
                status = SessionStatus.Loading,
                isBootstrapping = false,
                isSavingReminderPreferences = false,
                message = null,
                isErrorMessage = false
            )
        }
        return true
    }

    suspend fun fetchSaintsByFeastDay(month: Int, day: Int): List<SaintSummary> {
        return repository.listSaintsByFeastDay(month, day)
    }

    suspend fun fetchSaintsInRange(start: String, end: String): List<SaintDateGroup> {
        return repository.listSaintsInRange(start, end)
    }

    suspend fun fetchNovenasInRange(start: String, end: String): List<NovenaCalendarDate> {
        return repository.listNovenaCalendarRange(start, end)
    }

    suspend fun fetchLiturgicalRange(start: String, end: String): List<LiturgicalDay> {
        return repository.listLiturgicalRange(start, end)
    }

}

private fun <T> rankSearchResults(
    query: String,
    items: List<T>,
    document: (T) -> SearchDocument
): List<T> {
    val normalizedQuery = normalizeSearchText(query)
    if (normalizedQuery.isBlank()) return items

    val queryTokens = normalizedQuery.searchTokens()
    if (queryTokens.isEmpty()) return items

    return items
        .mapNotNull { item ->
            val doc = document(item)
            val score = scoreSearchDocument(doc, normalizedQuery, queryTokens) ?: return@mapNotNull null
            item to score
        }
        .sortedWith(
            compareByDescending<Pair<T, Int>> { it.second }
                .thenBy { document(it.first).itemId }
        )
        .map { it.first }
}

private fun scoreSearchDocument(
    document: SearchDocument,
    query: String,
    queryTokens: List<String>
): Int? {
    if (!queryTokens.all { token -> tokenMatchesDocument(token, document) }) return null

    var score = 0
    score += when {
        document.normalizedPrimary == query -> 500
        document.normalizedPrimary.contains(query) -> 220
        else -> 0
    }
    if (document.normalizedSecondary.contains(query)) score += 90
    if (document.normalizedAuxiliary.contains(query)) score += 45

    queryTokens.forEach { token ->
        score += tokenScore(token, document.primaryTokens, exact = 80, prefix = 50)
        score += tokenScore(token, document.secondaryTokens, exact = 24, prefix = 12)
        score += tokenScore(token, document.auxiliaryTokens, exact = 10, prefix = 5)
    }

    if (queryTokens.size > 1 && phrasePrefixMatches(queryTokens, document.primaryTokens)) {
        score += 140
    }
    return score
}

private fun tokenMatchesDocument(token: String, document: SearchDocument): Boolean {
    return tokenScore(token, document.primaryTokens, exact = 1, prefix = 1) > 0 ||
        tokenScore(token, document.secondaryTokens, exact = 1, prefix = 1) > 0 ||
        tokenScore(token, document.auxiliaryTokens, exact = 1, prefix = 1) > 0
}

private fun tokenScore(token: String, tokens: List<String>, exact: Int, prefix: Int): Int {
    if (tokens.contains(token)) return exact
    if (tokens.any { it.startsWith(token) }) return prefix
    return 0
}

private fun phrasePrefixMatches(queryTokens: List<String>, tokens: List<String>): Boolean {
    if (queryTokens.size > tokens.size) return false
    return (0..(tokens.size - queryTokens.size)).any { start ->
        queryTokens.indices.all { offset ->
            tokens[start + offset].startsWith(queryTokens[offset])
        }
    }
}

private fun normalizeSearchText(value: String): String {
    val spaced = value.replace("_", " ").replace("-", " ")
    val withoutMarks = Normalizer.normalize(spaced, Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
    return withoutMarks
        .lowercase(Locale.getDefault())
        .replace("[^a-z0-9]+".toRegex(), " ")
        .trim()
}

private fun String.searchTokens(): List<String> {
    return split(" ").filter { it.isNotBlank() }
}
