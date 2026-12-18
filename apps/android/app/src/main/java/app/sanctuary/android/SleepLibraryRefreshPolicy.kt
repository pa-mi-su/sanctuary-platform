package app.sanctuary.android

/** Avoid issuing new signed cover tickets for every ordinary Home tab visit. */
internal class SleepLibraryRefreshPolicy(private val ttlMillis: Long = 5 * 60 * 1000L) {
    private var scope: Pair<String?, String>? = null
    private var loadedAt: Long? = null
    fun needsRefresh(owner: String?, language: String, now: Long): Boolean =
        scope != (owner to language) || loadedAt?.let { now - it >= ttlMillis } != false
    fun loaded(owner: String?, language: String, now: Long) {
        scope = owner to language
        loadedAt = now
    }
    fun clear() { scope = null; loadedAt = null }
}
