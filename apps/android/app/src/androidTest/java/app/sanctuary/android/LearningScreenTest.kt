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
                listOf(prompt),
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

        override suspend fun daily(audience: String) =
            LearningDaily("2026-11-29", "2026-11-30T00:00:00Z", emptyList())

        override suspend fun start(body: LearningStart): LearningRun {
            return current
        }

        override suspend fun answer(run: String, question: String, selected: Int): LearningRun {
            completed = true
            current =
                current.copy(
                    answers =
                        listOf(
                            LearningFeedback(
                                question,
                                selected,
                                0,
                                selected == 0,
                                card.explanation,
                                emptyList(),
                            ),
                        ),
                    score = if (selected == 0) 1 else 0,
                    completed = true,
                )
            return current
        }

        override suspend fun cards(audience: String, after: String?) =
            LearningPage(listOf(card), null)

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
    fun familyOnboardingAndGuestCardsDoNotRequireChildIdentity() {
        val fixture = Fixture()
        val vm = LearningViewModel(fixture)
        compose.setContent { SanctuaryTheme { LearningScreen(vm, null, {}, {}) } }
        compose.onNodeWithText("Children & family").performScrollTo().performClick()
        compose.onNodeWithText("Start with the basics").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.profile.audience == "family" && !vm.busy }
        compose.onNodeWithText("Flashcards — explore and remember").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.cards != null && !vm.busy }
        compose.onNodeWithText(fixture.card.explanation).assertDoesNotExist()
        compose.onNodeWithText("Reveal answer").performScrollTo().performClick()
        compose.onNodeWithText(fixture.card.explanation).assertExists()
        compose.onNodeWithText("Got it").performScrollTo().performClick()
        compose.waitUntil(5000) { vm.cards?.isEmpty() == true }
        assertTrue(fixture.reviewEvents.isEmpty())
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
        compose.onNodeWithText("Let’s learn this together").assertExists()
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
}
