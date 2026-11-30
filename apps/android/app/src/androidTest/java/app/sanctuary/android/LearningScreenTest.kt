package app.sanctuary.android

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.sanctuary.android.data.*
import app.sanctuary.android.ui.theme.SanctuaryTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class LearningScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private class Fixture : LearningDataSource {
        var profileValue = LearningProfile("family", 1)
        var completed = false
        var failReview = false
        var paginated = false
        var failPage = false
        val reviewEvents = mutableListOf<LearningReview>()
        val prompt =
            LearningPrompt("question-one", "Who taught the Our Father?", listOf("Jesus", "Moses"))
        val card =
            LearningCard(
                "question-one",
                prompt.prompt,
                "Jesus",
                "Jesus taught this prayer to his followers.",
                emptyList(),
            )
        var current =
            LearningRun(
                "run-one",
                "lesson",
                "lesson-one",
                null,
                (1..5).map { prompt.copy(id = "question-$it") },
                emptyList(),
                0,
                false,
            )

        override suspend fun profile() = profileValue

        override suspend fun saveProfile(profile: LearningProfile): LearningProfile {
            profileValue = profile
            return profile
        }

        override suspend fun library(audience: String, after: String?, signedIn: Boolean) =
            LearningPage(
                listOf(
                    LearningSummary(
                        "lesson-one",
                        "a-lesson",
                        "A lesson",
                        "Learn together",
                        audience,
                        "foundations",
                        "Foundations",
                        1,
                        1,
                        completed,
                    ),
                ),
                null,
            )

        override suspend fun lesson(id: String) =
            LearningLesson(
                id,
                "A lesson",
                "Read this lesson together.",
                emptyList(),
                listOf(prompt),
            )

        override suspend fun reading(body: LearningReadingUpdate) =
            LearningReadingProgress(body.lessonId, body.step, 1, "2026-11-29T12:00:00Z")

        override suspend fun daily(audience: String) =
            LearningDaily("2026-11-29", "2026-11-30T00:00:00Z", current.questions)

        override suspend fun start(body: LearningStart): LearningRun {
            return current
        }

        override suspend fun answer(run: String, question: String, selected: Int): LearningRun {
            val answers = current.answers + LearningFeedback(question, selected, 0, selected == 0, card.explanation, emptyList())
            completed = answers.size == current.questions.size
            current = current.copy(answers = answers, score = answers.count { it.correct }, completed = completed)
            return current
        }

        override suspend fun cards(audience: String, after: String?): LearningPage<LearningCard> {
            if (after != null && failPage) { failPage = false; throw java.io.IOException("Page outage") }
            return LearningPage(listOf(if (after == null) card else card.copy(id = "question-two", prompt = "A second discovery")), if (paginated && after == null) "page-two" else null)
        }

        override suspend fun due(audience: String) = listOf(card)

        override suspend fun review(body: LearningReview): LearningReviewState {
            reviewEvents.add(body)
            if (failReview) {
                failReview = false
                throw java.io.IOException("Offline fixture")
            }
            return LearningReviewState(body.questionId, 0, "2026-11-30T12:00:00Z")
        }
    }

    @Test
    fun guestsSeeAccountGateWithoutLearningContent() {
        val vm = LearningViewModel(Fixture())
        var signIns = 0
        compose.setContent { SanctuaryTheme { LearningScreen(vm, null, {}, { signIns++ }) } }
        compose.onNodeWithText("Sign in or create an account").performScrollTo().performClick()
        assertEquals(1, signIns)
        assertTrue(vm.library.isEmpty())
        compose.onNodeWithText("Children & family").assertDoesNotExist()
    }

    @Test
    fun practiceUsesServerFeedbackAndBackReturnsOneScreen() {
        val fixture = Fixture()
        val vm = LearningViewModel(fixture)
        var exits = 0
        compose.setContent { SanctuaryTheme { LearningScreen(vm, "owner", { exits++ }, {}) } }
        compose.waitUntil(5000) { vm.library.isNotEmpty() && !vm.busy }
        compose.onNodeWithText("A lesson").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.lesson != null && !vm.busy }
        compose.onNodeWithText("Practice this lesson").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.current != null && !vm.busy }
        compose.onNodeWithText("Moses").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.feedback != null && !vm.busy }
        compose.onNodeWithText("Here’s something to take with you").assertExists()
        compose.onNodeWithText(fixture.card.explanation).assertExists()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5000) { !vm.active && !vm.busy }
        assertEquals(0, exits)
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals(1, exits)
    }

    @Test
    fun uncertainReviewRetryKeepsItsEventId() {
        val fixture = Fixture()
        val vm = LearningViewModel(fixture)
        compose.setContent { SanctuaryTheme { LearningScreen(vm, "owner", {}, {}) } }
        compose.waitUntil(5000) { vm.library.isNotEmpty() && !vm.busy }
        compose.onNodeWithText("Review due cards").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.card != null && !vm.busy }
        compose.onNodeWithText("Reveal answer").performScrollTo().performClick()
        fixture.failReview = true
        compose.onNodeWithText("Got it").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.error != null && !vm.busy }
        compose.onNodeWithText("Try again").performScrollTo().performClick()
        compose.waitUntil(5000) { fixture.reviewEvents.size == 2 && !vm.busy }
        assertEquals(fixture.reviewEvents[0], fixture.reviewEvents[1])
        assertFalse(vm.reviewPending)
    }
    @Test
    fun savedReviewPageRetryDoesNotDuplicateReview() {
        val fixture = Fixture().apply { paginated = true }
        val vm = LearningViewModel(fixture)
        compose.setContent { SanctuaryTheme { LearningScreen(vm, "owner", {}, {}) } }
        compose.waitUntil(5000) { vm.library.isNotEmpty() && !vm.busy }
        compose.onNodeWithText("Flashcards").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.card != null && !vm.busy }
        compose.onNodeWithText("Reveal answer").performScrollTo().performClick()
        fixture.failPage = true
        compose.onNodeWithText("Got it").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.error != null && !vm.busy }
        compose.onNodeWithText("Try again").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.card?.id == "question-two" && !vm.busy }
        compose.onNodeWithText("A second discovery").assertExists()
        assertEquals(1, fixture.reviewEvents.size)
        assertFalse(vm.reviewPending)
    }

    @Test
    fun allAudiencesCompletePracticeAndDailyWithServerScores() {
        val fixture = Fixture()
        val vm = LearningViewModel(fixture)
        compose.setContent { SanctuaryTheme { LearningScreen(vm, "owner", {}, {}) } }
        compose.waitUntil(5000) { vm.library.isNotEmpty() && !vm.busy }
        for (audience in listOf("family", "explore", "deepen")) {
            compose.runOnIdle { vm.choose(audience, 1) }
            compose.waitUntil(5000) { vm.profile.audience == audience && !vm.busy }
            for (daily in listOf(false, true)) {
                fixture.current = fixture.current.copy(answers = emptyList(), completed = false, score = 0, mode = if (daily) "daily" else "lesson")
                if (daily) { compose.onNodeWithText("Let’s begin").performScrollTo().performClick() }
                else {
                    compose.onNodeWithText("A lesson").performScrollTo().performClick()
                    compose.waitUntil(5000) { vm.lesson != null && !vm.busy }
                    compose.onNodeWithText("Practice this lesson").performScrollTo().performClick()
                }
                compose.waitUntil(5000) { vm.current != null && !vm.busy }
                repeat(5) { index ->
                    compose.onNodeWithText("Jesus").performScrollTo().performClick()
                    compose.waitUntil(5000) { vm.feedback != null && !vm.busy }
                    compose.onNodeWithText(if (index == 4) "See results" else "Continue").performScrollTo().performClick()
                }
                compose.onNodeWithText("Look how far you’ve come").assertExists()
                assertEquals(5, vm.run?.score)
                compose.onNodeWithText("Return to your path").performScrollTo().performClick()
                compose.waitUntil(5000) { !vm.active && !vm.busy }
            }
        }
    }

}
