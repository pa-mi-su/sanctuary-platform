package app.sanctuary.android

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ConfirmedRegistrationTest {
    @Test fun failureAfterConfirmationFallsBackToLogin() = runBlocking {
        assertNull(confirmThenTrySignIn<String>({}) { throw java.io.IOException("offline") })
        assertNull(confirmThenTrySignIn<String>({}) { null })
        assertEquals("session", confirmThenTrySignIn({}) { "session" })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectedConfirmationNeverAttemptsSignIn(): Unit = runBlocking {
        confirmThenTrySignIn<Unit>({ throw IllegalArgumentException("Invalid code") }) {
            fail("Cannot sign in before the code was confirmed")
        }
    }

    @Test(expected = CancellationException::class)
    fun abandonedFlowStaysCancelled(): Unit = runBlocking {
        confirmThenTrySignIn<Unit>({}) { throw CancellationException() }
        Unit
    }
}
