package app.sanctuary.android

import app.sanctuary.android.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LearningRecoveryTest {
    private class Fixture : LearningDataSource {
        val prompt = LearningPrompt("q", "Question", listOf("A", "B"))
        val card = LearningCard("q", "Question", "A", "Explanation", emptyList())
        val run = LearningRun("run", "lesson", "lesson", null, listOf(prompt), emptyList(), 0, false)
        var failPage = false
        var failAnswer = false
        var failCards = false
        var failReview = false
        var startGate: CompletableDeferred<Unit>? = null
        val reviews = mutableListOf<LearningReview>()
        val answers = mutableListOf<Int>()
        override suspend fun profile() = LearningProfile("family", 1)
        override suspend fun saveProfile(profile: LearningProfile) = profile
        override suspend fun library(audience: String, after: String?, signedIn: Boolean) = LearningPage<LearningSummary>(emptyList(), null)
        override suspend fun daily(audience: String) = LearningDaily("2026-11-29", "2026-11-30T00:00:00Z", emptyList())
        override suspend fun lesson(id: String) = LearningLesson(id, "Title", "Reading", emptyList(), listOf(prompt))
        override suspend fun reading(body: LearningReadingUpdate) = LearningReadingProgress(body.lessonId, body.step, 1, "2026-11-29T12:00:00Z")
        override suspend fun start(body: LearningStart): LearningRun { startGate?.await(); return run }
        override suspend fun answer(run: String, question: String, selected: Int): LearningRun {
            answers.add(selected)
            if (failAnswer) { failAnswer = false; error("Offline") }
            return this.run
        }
        override suspend fun cards(audience: String, after: String?): LearningPage<LearningCard> {
            if (failCards) { failCards = false; error("Offline") }
            if (after != null && failPage) { failPage = false; error("Offline") }
            return if (after == null) LearningPage(listOf(card), "next") else LearningPage(emptyList(), null)
        }
        override suspend fun due(audience: String) = listOf(card)
        override suspend fun review(body: LearningReview): LearningReviewState {
            reviews.add(body)
            if (failReview) { failReview = false; error("Offline") }
            return LearningReviewState(body.questionId, 0, "2026-11-30T12:00:00Z")
        }
    }
    private fun scenario(test: suspend TestScope.(LearningViewModel, Fixture) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fixture = Fixture()
        val vm = LearningViewModel(fixture)
        try { vm.resetOwner("owner"); runCurrent(); test(vm, fixture) }
        finally { vm.cancel(); Dispatchers.resetMain() }
    }
    @Test fun nextPageRetryDoesNotWriteAnotherReview() = scenario { vm, f ->
        vm.loadCards(false); runCurrent()
        f.failPage = true
        vm.review(true); runCurrent()
        assertNotNull(vm.error)
        assertTrue(vm.reviewPending)
        vm.retry(); runCurrent()
        assertNull(vm.error)
        assertEquals(1, f.reviews.size)
        assertTrue(vm.cards!!.isEmpty())
        assertFalse(vm.reviewPending)
    }
    @Test fun retryPreservesAnswerSelection() = scenario { vm, f ->
        vm.start(false, "lesson"); runCurrent()
        f.failAnswer = true
        vm.answer(1); runCurrent()
        vm.retry(); runCurrent()
        assertEquals(listOf(1, 1), f.answers)
        assertNull(vm.error)
    }
    @Test fun backCancelsDelayedStart() = scenario { vm, f ->
        vm.openLesson("lesson"); runCurrent()
        f.startGate = CompletableDeferred()
        vm.start(false, "lesson"); runCurrent()
        vm.leaveActivity(); runCurrent()
        f.startGate!!.complete(Unit); runCurrent()
        assertNull(vm.run)
        assertNull(vm.lesson)
        assertFalse(vm.busy)
    }
    @Test fun failedDeckLoadCanBeRetried() = scenario { vm, f ->
        f.failCards = true
        vm.loadCards(false); runCurrent()
        vm.retry(); runCurrent()
        assertNotNull(vm.cards)
        assertNull(vm.error)
    }
    @Test fun accountChangeClearsFailedReview() = scenario { vm, f ->
        vm.loadCards(true); runCurrent()
        f.failReview = true
        vm.review(true); runCurrent()
        vm.resetOwner("other"); runCurrent()
        assertFalse(vm.reviewPending)
        assertNull(vm.cards)
        assertNull(vm.error)
    }
}
