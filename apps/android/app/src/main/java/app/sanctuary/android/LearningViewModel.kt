package app.sanctuary.android

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sanctuary.android.data.*
import java.util.UUID
import kotlinx.coroutines.*

class LearningViewModel(private val repository: LearningDataSource) : ViewModel() {
    var profile by mutableStateOf(LearningProfile())
        private set

    var library by mutableStateOf<List<LearningSummary>>(emptyList())
        private set

    var nextCursor by mutableStateOf<String?>(null)
        private set

    var daily by mutableStateOf<LearningDaily?>(null)
        private set

    var lesson by mutableStateOf<LearningLesson?>(null)
        private set

    var run by mutableStateOf<LearningRun?>(null)
        private set

    var readingStep by mutableIntStateOf(0)
        private set

    private var pendingReadingStep: Int? = null

    var questionIndex by mutableIntStateOf(0)
        private set

    var cards by mutableStateOf<List<LearningCard>?>(null)
        private set

    private var cardsCursor: String? = null
    var cardIndex by mutableIntStateOf(0)
        private set

    var revealed by mutableStateOf(false)
    var busy by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    private var owner: String? = null
    private var generation = 0
    private var job: Job? = null
    private var pendingStart: LearningStart? = null
    private var pendingReview: LearningReview? = null
    private var retryWork: (suspend () -> Unit)? = null
    private var pendingCardsPage: Pair<String, String>? = null

    fun owns(id: String?) = owner == id

    val signedIn
        get() = owner != null

    val reviewPending
        get() = pendingReview != null || pendingCardsPage != null

    fun retry() {
        if (pendingCardsPage != null) {
            perform { fetchCardsPage() }
            return
        }
        retryWork?.let { perform(it); return }
        pendingReadingStep?.let {
            goToReadingPage(it)
            return
        }
        val pendingCard = pendingReview
        val pendingRun = pendingStart
        if (pendingCard != null) review(pendingCard.remembered)
        else if (pendingRun != null) start(pendingRun.daily, pendingRun.lessonId)
        else if (profile.audience == null) resetOwner(owner) else if (!active) loadLibrary()
    }

    val active
        get() = lesson != null || run != null || cards != null

    val current
        get() = run?.questions?.getOrNull(questionIndex)

    val feedback
        get() = run?.answers?.find { it.questionId == current?.id }

    val card
        get() = cards?.getOrNull(cardIndex)

    private fun perform(work: suspend () -> Unit) {
        if (!signedIn || busy) return
        val g = generation
        busy = true
        retryWork = work
        error = null
        job = viewModelScope.launch {
            try {
                work()
                if (g == generation) retryWork = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (g == generation)
                    error =
                        "We couldn’t finish that request. Your saved progress is safe. Please retry."
            } finally {
                if (g == generation) busy = false
            }
        }
    }

    fun resetOwner(id: String?) {
        cancel()
        owner = id
        profile = LearningProfile()
        library = emptyList()
        nextCursor = null
        daily = null
        lesson = null
        readingStep = 0
        pendingReadingStep = null
        run = null
        cards = null
        pendingStart = null
        pendingReview = null
        pendingCardsPage = null
        retryWork = null
        error = null
        if (id != null)
            perform {
                val g = generation
                val p = repository.profile()
                if (g == generation) {
                    profile = p
                    if (p.audience != null) fetchLibrary()
                }
            }
    }

    fun cancel() {
        generation++
        job?.cancel()
        retryWork = null
        busy = false
    }

    fun changePath() {
        cancel()
        profile = LearningProfile()
        error = null
    }

    fun choose(audience: String, level: Int) {
        perform {
            val g = generation
            val p = LearningProfile(audience, level)
            if (signedIn) repository.saveProfile(p)
            if (g == generation) {
                profile = p
                fetchLibrary()
            }
        }
    }

    private suspend fun fetchLibrary(append: Boolean = false) {
        val audience = profile.audience ?: return
        val g = generation
        val page = repository.library(audience, if (append) nextCursor else null, signedIn)
        val challenge = repository.daily(audience)
        if (g == generation) {
            library =
                ((if (append) library else emptyList()) + page.items).sortedWith(
                    compareBy({ it.position }, { it.id }),
                )
            nextCursor = page.nextCursor
            daily = challenge
        }
    }

    fun loadLibrary(append: Boolean = false) {
        perform { fetchLibrary(append) }
    }

    fun openLesson(id: String) {
        perform {
            val g = generation
            val value = repository.lesson(id)
            repository.reading(LearningReadingUpdate(id, 0))
            if (g == generation) {
                readingStep = 0
                lesson = value
            }
        }
    }

    val readingPages
        get() =
            lesson?.reading?.trim()?.split(Regex("\\n\\s*\\n"))?.filter { it.isNotBlank() }
                ?: emptyList()

    fun goToReadingPage(index: Int) {
        val value = lesson ?: return
        if (busy || index !in readingPages.indices) return
        pendingReadingStep = index
        perform {
            val g = generation
            repository.reading(LearningReadingUpdate(value.id, index))
            if (g == generation) {
                readingStep = index
                pendingReadingStep = null
            }
        }
    }

    fun start(daily: Boolean, lessonId: String? = null) {
        perform {
            val g = generation
            if (pendingStart?.daily != daily || pendingStart?.lessonId != lessonId)
                pendingStart = null
            val body =
                pendingStart
                    ?: LearningStart(
                        UUID.randomUUID().toString(),
                        lessonId,
                        daily,
                        profile.audience ?: "explore",
                    )
            pendingStart = body
            val result = repository.start(body)
            if (g == generation) {
                run = result
                questionIndex =
                    if (result.completed) result.questions.size
                    else
                        result.questions
                            .indexOfFirst { q -> result.answers.none { it.questionId == q.id } }
                            .coerceAtLeast(0)
                pendingStart = null
            }
        }
    }

    fun answer(selected: Int) {
        val r = run ?: return
        val q = current ?: return
        if (feedback != null) return
        perform {
            val g = generation
            val result = repository.answer(r.id, q.id, selected)
            if (g == generation) run = result
        }
    }

    fun next() {
        questionIndex++
    }

    fun loadCards(due: Boolean) {
        perform {
            val g = generation
            val page =
                if (due) LearningPage(repository.due(profile.audience ?: "explore"), null)
                else repository.cards(profile.audience ?: "explore", null)
            if (g == generation) {
                cards = page.items
                cardsCursor = page.nextCursor
                cardIndex = 0
                revealed = false
            }
        }
    }

    fun review(remembered: Boolean) {
        if (pendingCardsPage != null) {
            perform { fetchCardsPage() }
            return
        }
        val card = card ?: return
        perform {
            val g = generation
            if (signedIn) {
                val body =
                    pendingReview
                        ?: LearningReview(UUID.randomUUID().toString(), card.id, remembered)
                pendingReview = body
                repository.review(body)
            }
            if (g != generation) return@perform
            pendingReview = null
            if (cardIndex + 1 < (cards?.size ?: 0)) cardIndex++
            else if (cardsCursor != null) {
                pendingCardsPage = (profile.audience ?: "explore") to cardsCursor!!
                fetchCardsPage()
                if (g != generation) return@perform
            } else {
                cards = emptyList()
                cardIndex = 0
            }
            revealed = false
        }
    }

    private suspend fun fetchCardsPage() {
        val pending = pendingCardsPage ?: return
        val g = generation
        val page = repository.cards(pending.first, pending.second)
        if (g != generation) return
        cards = page.items
        cardsCursor = page.nextCursor
        cardIndex = 0
        revealed = false
        pendingCardsPage = null
    }

    fun leaveActivity() {
        cancel()
        lesson = null
        readingStep = 0
        pendingReadingStep = null
        run = null
        cards = null
        pendingStart = null
        pendingReview = null
        pendingCardsPage = null
        retryWork = null
        error = null
        loadLibrary()
    }
}
