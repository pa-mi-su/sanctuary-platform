package app.sanctuary.android

import kotlinx.coroutines.CancellationException

internal suspend fun <T> confirmThenTrySignIn(confirm: suspend () -> Unit, signIn: suspend () -> T?): T? {
    confirm() // An invalid or expired code must keep the verification form open.
    return try {
        signIn()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}
