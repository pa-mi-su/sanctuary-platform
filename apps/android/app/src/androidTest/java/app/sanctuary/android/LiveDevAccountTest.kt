package app.sanctuary.android

import androidx.test.platform.app.InstrumentationRegistry
import app.sanctuary.android.data.AccountContentReminder
import app.sanctuary.android.data.CommitmentStatus
import app.sanctuary.android.data.SanctuaryApiFactory
import app.sanctuary.android.data.SessionRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in DEV integration fixture. Credentials live only in app-private cache. */
class LiveDevAccountTest {
    @Test fun readsRestartedWebNovenaAndRoundTripsOnlyItsOwnReminder() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val input = File(context.cacheDir, "live-dev-account.json")
        assumeTrue("Supply an authorized disposable DEV fixture", input.exists())
        check(BuildConfig.ENVIRONMENT == "dev")
        val credentials = try { JSONObject(input.readText()) } finally { input.delete() }
        val repository = SessionRepository(context, SanctuaryApiFactory.create { null })
        repository.login(credentials.getString("email"), credentials.getString("password"))
        assertNotNull("DEV session did not persist", repository.currentSession())
        val active = repository.listNovenaCommitments().filter { it.status == CommitmentStatus.Active }
        assertEquals("Expected the isolated web restart fixture", 1, active.size)
        assertEquals(1, active.single().currentDay)
        assertTrue(active.single().completedDays.isEmpty())
        repository.listFavorites() // Decode the same account collection as web.
        val before = repository.contentReminders()
        val prayer = repository.listPrayers("").firstOrNull { prayer -> before.none { it.slug == prayer.slug && it.kind == "prayers" } }
        assumeTrue("Do not overwrite an existing reminder", prayer != null)
        val fixture = AccountContentReminder("prayers", prayer!!.slug, "DEV parity fixture", 12, 34)
        try {
            repository.saveContentReminder(fixture)
            assertTrue(repository.contentReminders().contains(fixture))
        } finally {
            repository.deleteContentReminder(fixture.kind, fixture.slug)
        }
        assertEquals(before.toSet(), repository.contentReminders().toSet())
    }
}
