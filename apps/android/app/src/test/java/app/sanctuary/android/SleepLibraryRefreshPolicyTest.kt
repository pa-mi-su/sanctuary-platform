package app.sanctuary.android
import org.junit.Assert.*
import org.junit.Test
class SleepLibraryRefreshPolicyTest {
    @Test fun ordinaryTabReturnsReuseCatalogButExpiryRefreshesIt() {
        val policy = SleepLibraryRefreshPolicy(300_000)
        assertTrue(policy.needsRefresh(null, "en", 0))
        policy.loaded(null, "en", 0)
        assertFalse(policy.needsRefresh(null, "en", 50))
        assertFalse(policy.needsRefresh(null, "en", 299_999))
        assertTrue(policy.needsRefresh(null, "en", 300_000))
    }
    @Test fun accountLanguageChangesAndLogoutNeverReuseAnotherScope() {
        val policy = SleepLibraryRefreshPolicy()
        policy.loaded("a", "en", 0)
        assertTrue(policy.needsRefresh("b", "en", 1))
        assertTrue(policy.needsRefresh("a", "es", 1))
        assertTrue(policy.needsRefresh(null, "en", 1))
        policy.clear()
        assertTrue(policy.needsRefresh("a", "en", 1))
    }
}
