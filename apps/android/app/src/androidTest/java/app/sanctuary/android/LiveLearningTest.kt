package app.sanctuary.android

import androidx.test.platform.app.InstrumentationRegistry
import app.sanctuary.android.data.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in real DEV transport. Only disposable learner credentials are accepted. */
class LiveLearningTest {
    @Test fun webCompletionsReachNativeClientAndReviewsPersist() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val input = File(context.cacheDir, "live-learning.json")
        assumeTrue("Supply a disposable DEV learner", input.exists())
        check(BuildConfig.ENVIRONMENT == "dev" && BuildConfig.API_BASE_URL == "https://dev-api.mydailysanctuary.com")
        val credentials = try { JSONObject(input.readText()) } finally { input.delete() }
        val email = credentials.getString("email")
        check(email.startsWith("learning-browser-") && email.endsWith("@example.invalid"))
        val session = SessionRepository(context, SanctuaryApiFactory.create { null })
        try {
            session.login(email, credentials.getString("password"))
            val learning = LearningRepository(session)
            for (audience in listOf("family", "explore", "deepen")) {
                val library = learning.library(audience, null, true).items
                assertTrue(library.any { it.completed })
                assertEquals(5, learning.lesson(library.first().id).questions.size)
                assertEquals(5, learning.daily(audience).questions.size)
                val run = learning.start(LearningStart(UUID.randomUUID().toString(), null, true, audience))
                assertTrue(run.completed)
                assertEquals(5, run.answers.size)
                val cards = learning.cards(audience, null).items
                assertTrue(cards.isNotEmpty())
                val review = learning.review(LearningReview(UUID.randomUUID().toString(), cards.first().id, true))
                assertEquals(cards.first().id, review.questionId)
            }
        } finally { session.logout() }
    }
}
