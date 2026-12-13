package com.chfplayer.app.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chfplayer.app.R
import com.chfplayer.app.data.repository.HomeData
import com.chfplayer.app.data.repository.MediaRepository
import com.chfplayer.app.data.repository.MediaUi
import com.chfplayer.app.ui.components.EmptyState
import com.chfplayer.app.ui.components.ErrorState
import com.chfplayer.app.ui.components.LoadingState
import com.chfplayer.app.ui.components.MediaCard
import com.chfplayer.app.ui.components.PosterImage
import com.chfplayer.app.ui.components.SectionHeader
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HomeViewModel(
    private val repo: MediaRepository,
) : ViewModel() {
    sealed interface UiState {
        data object Loading : UiState

        data class Success(
            val data: HomeData,
        ) : UiState

        data class Error(
            @StringRes val messageRes: Int,
            val args: List<Any> = emptyList(),
        ) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            if (_state.value !is UiState.Success) _state.value = UiState.Loading
            try {
                _state.value = UiState.Success(repo.home(forceRefresh))
            } catch (e: Exception) {
                _state.value = UiState.Error(R.string.home_error, listOf(e.message ?: "error"))
            }
        }
    }

    companion object {
        fun factory(repo: MediaRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { HomeViewModel(repo) }
            }
    }
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenDetail: (MediaUi) -> Unit,
    onOpenRail: (String) -> Unit,
) {
    val state by viewModel.state.collectAsState()
    when (val s = state) {
        is HomeViewModel.UiState.Loading -> LoadingState(message = stringResource(R.string.home_loading))
        is HomeViewModel.UiState.Error ->
            ErrorState(
                message = stringResource(s.messageRes, *s.args.toTypedArray()),
                onRetry = { viewModel.load(forceRefresh = true) },
            )
        is HomeViewModel.UiState.Success ->
            HomeContent(
                data = s.data,
                onOpenDetail = onOpenDetail,
                onOpenRail = onOpenRail,
                onRefresh = { viewModel.load(forceRefresh = true) },
            )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeContent(
    data: HomeData,
    onOpenDetail: (MediaUi) -> Unit,
    onOpenRail: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (data.heroes.isNotEmpty()) {
                item { HeroCarousel(data.heroes, onOpenDetail) }
            }
            data.rails.forEach { rail ->
                item(key = rail.key) {
                    Column {
                        SectionHeader(title = rail.title, onSeeAll = { onOpenRail(rail.key) })
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(rail.items, key = { "${it.type}:${it.id}" }) { item ->
                                MediaCard(item = item, onClick = { onOpenDetail(item) }, modifier = Modifier.width(132.dp))
                            }
                        }
                    }
                }
            }
        }
        // Refresh button floating over the hero (top-end, below status bar).
        IconButton(
            onClick = onRefresh,
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.cd_refresh), tint = Color.White)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroCarousel(
    heroes: List<MediaUi>,
    onOpenDetail: (MediaUi) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { heroes.size })
    LaunchedEffect(heroes.size) {
        if (heroes.size > 1) {
            while (true) {
                delay(6_000)
                val next = (pagerState.currentPage + 1) % heroes.size
                pagerState.animateScrollToPage(next)
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(470.dp),
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val item = heroes[page]
            PosterImage(url = item.backdrop ?: item.poster, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors =
                            listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.35f),
                                MaterialTheme.colorScheme.background,
                            ),
                        startY = 320f,
                    ),
                ),
        )
        val current = heroes.getOrNull(pagerState.currentPage)
        if (current != null) {
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = current.type.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    current.rating?.let { Text("★ $it", style = MaterialTheme.typography.labelMedium) }
                    current.year?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                }
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.headlineLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { onOpenDetail(current) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Text(stringResource(R.string.hero_play))
                    }
                    FilledTonalButton(onClick = { onOpenDetail(current) }) {
                        Text(stringResource(R.string.hero_info))
                    }
                }
            }
        }
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            heroes.indices.forEach { index ->
                val selected = pagerState.currentPage == index
                Box(
                    Modifier
                        .size(if (selected) 22.dp else 8.dp, 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White.copy(alpha = 0.5f)
                            },
                        ),
                )
            }
        }
    }
}

@Composable
fun RailGridScreen(
    repo: MediaRepository,
    railKey: String,
    onOpenDetail: (MediaUi) -> Unit,
) {
    val rail = repo.cachedHome?.rails?.firstOrNull { it.key == railKey }
    if (rail == null) {
        EmptyState(stringResource(R.string.rail_grid_empty))
        return
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            text = rail.title,
            style = MaterialTheme.typography.headlineSmall,
            modifier =
                Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 118.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(rail.items, key = { "${it.type}:${it.id}" }) { item ->
                MediaCard(item = item, onClick = { onOpenDetail(item) })
            }
        }
    }
}

// Helper so screens outside this file can build the VM uniformly.
@Composable
fun rememberHomeViewModel(repo: MediaRepository): HomeViewModel = viewModel(factory = HomeViewModel.factory(repo))
