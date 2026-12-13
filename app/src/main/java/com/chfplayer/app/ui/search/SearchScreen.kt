package com.chfplayer.app.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chfplayer.app.R
import com.chfplayer.app.data.repository.MediaRepository
import com.chfplayer.app.data.repository.MediaUi
import com.chfplayer.app.ui.components.EmptyState
import com.chfplayer.app.ui.components.ErrorState
import com.chfplayer.app.ui.components.LoadingState
import com.chfplayer.app.ui.components.MediaCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val type: String = "all",
    val items: List<MediaUi> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val errorRes: Int? = null,
    val errorArgs: List<Any> = emptyList(),
    val searched: Boolean = false,
)

class SearchViewModel(
    private val repo: MediaRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()
    private var searchJob: Job? = null

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
        searchJob?.cancel()
        searchJob =
            viewModelScope.launch {
                delay(450)
                val q = _state.value.query.trim()
                if (q.isBlank()) {
                    _state.update { it.copy(items = emptyList(), searched = false, errorRes = null, errorArgs = emptyList()) }
                } else {
                    runSearch(reset = true)
                }
            }
    }

    fun onTypeChange(type: String) {
        if (_state.value.type == type) return
        _state.update { it.copy(type = type) }
        if (_state.value.query.isNotBlank()) {
            searchJob?.cancel()
            searchJob = viewModelScope.launch { runSearch(reset = true) }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.loadingMore || s.page >= s.totalPages || s.query.isBlank()) return
        viewModelScope.launch { runSearch(reset = false) }
    }

    fun retry() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(reset = true) }
    }

    private suspend fun runSearch(reset: Boolean) {
        val s = _state.value
        val q = s.query.trim()
        if (q.isBlank()) return
        val targetPage = if (reset) 1 else s.page + 1
        _state.update {
            it.copy(
                loading = reset,
                loadingMore = !reset,
                errorRes = null,
                errorArgs = emptyList(),
                searched = true,
            )
        }
        try {
            val (newItems, totalPages) = fetchPage(q, s.type, targetPage)
            _state.update { current ->
                val merged =
                    if (reset) {
                        newItems
                    } else {
                        (current.items + newItems)
                            .distinctBy { "${it.type}:${it.id}" }
                    }
                current.copy(
                    items = merged,
                    page = targetPage,
                    totalPages = totalPages,
                    loading = false,
                    loadingMore = false,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    loading = false,
                    loadingMore = false,
                    errorRes = if (reset) R.string.search_error else it.errorRes,
                    errorArgs = if (reset) listOf(e.message ?: "error") else it.errorArgs,
                )
            }
        }
    }

    private suspend fun fetchPage(
        query: String,
        type: String,
        page: Int,
    ): Pair<List<MediaUi>, Int> =
        when (type) {
            "anime" -> repo.search(query, "anime", page).let { it.items to it.totalPages }
            "movie", "tv" -> repo.search(query, type, page).let { it.items to it.totalPages }
            else -> {
                val movies = repo.search(query, "movie", page)
                val series = repo.search(query, "tv", page)
                (movies.items + series.items) to maxOf(movies.totalPages, series.totalPages)
            }
        }

    companion object {
        fun factory(repo: MediaRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { SearchViewModel(repo) }
            }
    }
}

@Composable
fun SearchScreen(
    repo: MediaRepository,
    onOpenDetail: (MediaUi) -> Unit,
) {
    val vm: SearchViewModel =
        androidx.lifecycle.viewmodel.compose
            .viewModel(factory = SearchViewModel.factory(repo))
    val state by vm.state.collectAsState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(gridState, state.items.size) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index ?: -1
        }.collect { lastVisible ->
            if (lastVisible >= 0 && lastVisible >= state.items.lastIndex - 6 && state.items.isNotEmpty()) {
                vm.loadMore()
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { vm.onQueryChange(it) },
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { vm.onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear))
                    }
                }
            },
            singleLine = true,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
        )

        val types =
            listOf(
                "all" to stringResource(R.string.search_type_all),
                "movie" to stringResource(R.string.search_type_movie),
                "tv" to stringResource(R.string.search_type_tv),
                "anime" to stringResource(R.string.search_type_anime),
            )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(types) { (value, label) ->
                FilterChip(
                    selected = state.type == value,
                    onClick = { vm.onTypeChange(value) },
                    label = { Text(label) },
                )
            }
        }

        val errorRes = state.errorRes
        when {
            state.loading -> LoadingState(message = stringResource(R.string.search_loading))
            errorRes != null && state.items.isEmpty() ->
                ErrorState(
                    message = stringResource(errorRes, *state.errorArgs.toTypedArray()),
                    onRetry = { vm.retry() },
                )
            !state.searched -> EmptyState(stringResource(R.string.search_empty_hint))
            state.items.isEmpty() -> EmptyState(stringResource(R.string.search_empty_result, state.query))
            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 118.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.items, key = { "${it.type}:${it.id}" }) { item ->
                        MediaCard(item = item, onClick = { onOpenDetail(item) })
                    }
                }
            }
        }
    }
}
