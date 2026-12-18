package app.sanctuary.android

import app.sanctuary.android.data.SearchTerm
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class TermSearchRequestsTest {
    @Test fun typingCoalescesAndOnlyTheLatestQueryLoads() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val calls = Channel<String>(Channel.UNLIMITED)
            val state = MutableStateFlow(TermSearchUiState())
            val requests = TermSearchRequests(scope, state) { calls.send(it); emptyList() }
            delay(300)
            assertTrue("Creating a request owner must not load", calls.tryReceive().isFailure)
            state.value = state.value.copy(query = "pea")
            requests.load(debounce = true)
            delay(80)
            state.value = state.value.copy(query = "peace")
            requests.load(debounce = true)
            assertTrue(calls.tryReceive().isFailure)
            assertEquals("peace", withTimeout(2000) { calls.receive() })
            delay(300)
            assertTrue(calls.tryReceive().isFailure)
            assertFalse(state.value.isLoading)
        } finally { scope.cancel() }
    }

    @Test fun keyboardSubmitCancelsThePendingDebounce() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val calls = Channel<String>(Channel.UNLIMITED)
            val state = MutableStateFlow(TermSearchUiState(query = "peace"))
            val requests = TermSearchRequests(scope, state) { calls.send(it); emptyList() }
            requests.load(debounce = true)
            yield()
            requests.load()
            assertEquals("peace", withTimeout(2000) { calls.receive() })
            delay(350)
            assertTrue("No delayed second request after submitting", calls.tryReceive().isFailure)
            assertNull(state.value.error)
        } finally { scope.cancel() }
    }

    @Test fun supersededResponseCannotReplaceTheLatestResults() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val calls = Channel<String>(Channel.UNLIMITED)
            val oldReply = CompletableDeferred<Unit>()
            val state = MutableStateFlow(TermSearchUiState(query = "old"))
            val requests = TermSearchRequests(scope, state) { query ->
                calls.send(query)
                if (query == "old") withContext(NonCancellable) { oldReply.await() }
                listOf(SearchTerm(query, query, 1))
            }
            requests.load()
            assertEquals("old", calls.receive())
            state.value = state.value.copy(query = "new")
            requests.load()
            assertEquals("new", calls.receive())
            yield()
            oldReply.complete(Unit)
            yield()
            assertEquals("new", state.value.terms.single().key)
            assertEquals("new", state.value.loadedQuery)
            assertNull(state.value.error)
            assertFalse(state.value.isLoading)
        } finally { scope.cancel() }
    }
}
