package app.sanctuary.android

import app.sanctuary.android.data.SearchTerm
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One request owner per term search; mounting a screen never starts a request. */
internal class TermSearchRequests(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<TermSearchUiState>,
    private val search: suspend (String) -> List<SearchTerm>
) {
    private var job: Job? = null
    private var generation = 0

    fun cancel() {
        generation++
        job?.cancel()
    }

    fun load(debounce: Boolean = false) {
        cancel()
        val request = generation
        val query = state.value.query
        job = scope.launch {
            if (debounce) delay(250)
            state.update { it.copy(isLoading = true, error = null) }
            try {
                val terms = search(query)
                if (generation == request && state.value.query == query) {
                    state.update { it.copy(terms = terms, loadedQuery = query, isLoading = false, error = null) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (generation == request && state.value.query == query) {
                    state.update { it.copy(isLoading = false, error = failure.message) }
                }
            }
        }
    }
}
