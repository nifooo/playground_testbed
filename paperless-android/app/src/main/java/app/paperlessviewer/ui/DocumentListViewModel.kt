package app.paperlessviewer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.paperlessviewer.data.Document
import app.paperlessviewer.data.DocumentFilter
import app.paperlessviewer.data.Lookups
import app.paperlessviewer.data.PaperlessApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class DocumentListViewModel(private val api: PaperlessApi) : ViewModel() {
    var filter by mutableStateOf(DocumentFilter())
        private set
    var documents by mutableStateOf<List<Document>>(emptyList())
        private set
    var totalCount by mutableIntStateOf(0)
        private set
    var lookups by mutableStateOf(Lookups())
        private set
    var loading by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set

    /** The next page to fetch, or null once every page is loaded. */
    private var nextPage: Int? = 1
    private var job: Job? = null

    val canLoadMore: Boolean get() = nextPage != null && !loading && error == null

    init {
        loadLookups(refresh = false)
        reload()
    }

    private fun loadLookups(refresh: Boolean) {
        viewModelScope.launch {
            // Without lookups the list still works, just without names, so errors are ignored.
            runCatching { api.lookups(refresh) }.onSuccess { lookups = it }
        }
    }

    fun setQuery(query: String) {
        if (query == filter.query) return
        filter = filter.copy(query = query)
        reload(debounce = true)
    }

    fun applyFilter(newFilter: DocumentFilter) {
        if (newFilter == filter) return
        filter = newFilter
        reload()
    }

    fun refresh() {
        loadLookups(refresh = true)
        reload(pull = true)
    }

    fun reload(debounce: Boolean = false, pull: Boolean = false) {
        job?.cancel()
        nextPage = 1
        error = null
        job = load(page = 1, replace = true, debounce = debounce, pull = pull)
    }

    fun loadMore() {
        val page = nextPage ?: return
        if (loading || error != null) return
        job = load(page = page, replace = false, debounce = false, pull = false)
    }

    /** Retries after an error, either the first page or the next one. */
    fun retry() {
        if (documents.isEmpty()) reload() else {
            error = null
            loadMore()
        }
    }

    private fun load(page: Int, replace: Boolean, debounce: Boolean, pull: Boolean): Job =
        viewModelScope.launch {
            if (debounce) delay(400)
            loading = true
            refreshing = pull
            try {
                val result = api.documents(page, filter)
                documents = if (replace) result.results else documents + result.results
                totalCount = result.count
                nextPage = if (result.next != null) page + 1 else null
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e
            } finally {
                // A newer load may have replaced this one; it owns the flags then.
                if (job == null || job == coroutineContext[Job]) {
                    loading = false
                    refreshing = false
                }
            }
        }
}
