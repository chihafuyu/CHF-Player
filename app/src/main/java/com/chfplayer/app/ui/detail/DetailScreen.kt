package com.chfplayer.app.ui.detail

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.chfplayer.app.data.local.FavoriteEntry
import com.chfplayer.app.data.local.HistoryEntry
import com.chfplayer.app.data.local.LocalStore
import com.chfplayer.app.data.repository.DetailUi
import com.chfplayer.app.data.repository.MediaRepository
import com.chfplayer.app.data.repository.MediaUi
import com.chfplayer.app.ui.components.ErrorState
import com.chfplayer.app.ui.components.LoadingState
import com.chfplayer.app.ui.components.MediaCard
import com.chfplayer.app.ui.components.PosterImage
import com.chfplayer.app.ui.components.SectionHeader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DetailViewModel(
    private val repo: MediaRepository,
    private val store: LocalStore,
    private val item: MediaUi,
) : ViewModel() {
    sealed interface UiState {
        data object Loading : UiState

        data class Success(
            val detail: DetailUi,
            val isFavorite: Boolean,
            val resume: HistoryEntry?,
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

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            try {
                val detail = repo.details(item)
                val fav = store.isFavorite(item.id, item.type)
                val resume =
                    store.history
                        .first()
                        .firstOrNull { it.id == item.id && it.type == item.type }
                _state.value = UiState.Success(detail, fav, resume)
            } catch (e: Exception) {
                _state.value = UiState.Error(R.string.detail_error, listOf(e.message ?: "error"))
            }
        }
    }

    fun toggleFavorite() {
        val current = _state.value as? UiState.Success ?: return
        viewModelScope.launch {
            val nowFavorite =
                store.toggleFavorite(
                    FavoriteEntry(
                        id = item.id,
                        type = item.type,
                        title = current.detail.title,
                        poster = current.detail.poster,
                        backdrop = current.detail.backdrop,
                        year = current.detail.year,
                        rating = current.detail.rating,
                    ),
                )
            _state.value = current.copy(isFavorite = nowFavorite)
        }
    }

    companion object {
        fun factory(
            repo: MediaRepository,
            store: LocalStore,
            id: String,
            type: String,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    DetailViewModel(
                        repo = repo,
                        store = store,
                        item =
                            MediaUi(
                                id = id,
                                title = "",
                                type = type,
                                poster = null,
                                backdrop = null,
                                rating = null,
                                year = null,
                                overview = null,
                            ),
                    )
                }
            }
    }
}

@Composable
fun DetailScreen(
    containerRepo: MediaRepository,
    containerStore: LocalStore,
    type: String,
    id: String,
    onBack: () -> Unit,
    onPlay: (season: Int, episode: Int, title: String, animeTotal: Int, tvSpec: String) -> Unit,
    onOpenDetail: (MediaUi) -> Unit,
) {
    val vm: DetailViewModel = viewModel(factory = DetailViewModel.factory(containerRepo, containerStore, id, type))
    val state by vm.state.collectAsState()
    when (val s = state) {
        is DetailViewModel.UiState.Loading -> LoadingState(message = stringResource(R.string.detail_loading))
        is DetailViewModel.UiState.Error ->
            ErrorState(
                message = stringResource(s.messageRes, *s.args.toTypedArray()),
                onRetry = { vm.load() },
            )
        is DetailViewModel.UiState.Success ->
            DetailContent(
                success = s,
                onBack = onBack,
                onToggleFavorite = { vm.toggleFavorite() },
                onPlay = onPlay,
                onOpenDetail = onOpenDetail,
            )
    }
}

@Composable
private fun DetailContent(
    success: DetailViewModel.UiState.Success,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlay: (season: Int, episode: Int, title: String, animeTotal: Int, tvSpec: String) -> Unit,
    onOpenDetail: (MediaUi) -> Unit,
) {
    val detail = success.detail
    var selectedSeasonIndex by remember(detail) { mutableIntStateOf(0) }
    var selectedEpisode by remember(detail, selectedSeasonIndex) { mutableIntStateOf(1) }
    var expanded by remember(detail) { mutableStateOf(false) }
    val season = detail.seasons.getOrNull(selectedSeasonIndex)
    val seasonOffset = detail.seasons.take(selectedSeasonIndex).sumOf { it.episodeCount }
    val animeTotalEpisodes = if (detail.type == "anime") detail.seasons.sumOf { it.episodeCount } else 0
    val tvSeasonsSpec = detail.seasons.joinToString(",") { "${it.number}:${it.episodeCount}" }

    fun playSelected() {
        when {
            detail.type == "anime" && season != null ->
                onPlay(0, seasonOffset + selectedEpisode, detail.title, animeTotalEpisodes, tvSeasonsSpec)
            season != null ->
                onPlay(season.number, selectedEpisode, detail.title, animeTotalEpisodes, tvSeasonsSpec)
            else -> onPlay(0, 0, detail.title, animeTotalEpisodes, tvSeasonsSpec)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(320.dp),
        ) {
            PosterImage(url = detail.backdrop ?: detail.poster, modifier = Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background,
                                ),
                            startY = 0f,
                            endY = 900f,
                        ),
                    ),
            )
            IconButton(
                onClick = onBack,
                modifier =
                    Modifier
                        .statusBarsPadding()
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f)),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White)
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PosterImage(
                    url = detail.poster,
                    modifier =
                        Modifier
                            .width(112.dp)
                            .height(168.dp)
                            .clip(RoundedCornerShape(12.dp)),
                )
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(detail.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val meta =
                        listOfNotNull(detail.year, detail.releaseDate?.take(10), detail.runtimeText)
                            .joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!detail.rating.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(detail.rating, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (detail.genres.isNotEmpty()) {
                        Text(
                            detail.genres.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { playSelected() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    val label =
                        when {
                            success.resume != null && season == null -> stringResource(R.string.play_resume)
                            season != null -> stringResource(R.string.play_episode, season.number, selectedEpisode)
                            else -> stringResource(R.string.play_now)
                        }
                    Text(label)
                }
                FilledTonalButton(onClick = onToggleFavorite) {
                    Icon(
                        if (success.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = null,
                    )
                    Text(stringResource(R.string.favorite))
                }
            }

            success.resume?.let { resume ->
                val watchedPart =
                    buildString {
                        if (resume.season > 0) append("S${resume.season} ")
                        if (resume.episode > 0) append("E${resume.episode}")
                    }.trim()
                val percent = (resume.progressFraction * 100).toInt()
                Text(
                    text =
                        if (watchedPart.isEmpty()) {
                            stringResource(R.string.resume_banner_percent, percent)
                        } else {
                            stringResource(R.string.resume_banner, watchedPart, percent)
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onPlay(resume.season, resume.episode, detail.title, animeTotalEpisodes, tvSeasonsSpec)
                            }.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            detail.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        overview,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (expanded) stringResource(R.string.overview_less) else stringResource(R.string.overview_more),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier =
                            Modifier
                                .clickable { expanded = !expanded }
                                .padding(vertical = 4.dp),
                    )
                }
            }

            if (season != null) {
                Text(stringResource(R.string.pick_episode), style = MaterialTheme.typography.titleMedium)
                if (detail.seasons.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(detail.seasons.withIndex().toList(), key = { it.value.number }) { (index, s) ->
                            FilterChip(
                                selected = index == selectedSeasonIndex,
                                onClick = {
                                    selectedSeasonIndex = index
                                    selectedEpisode = 1
                                },
                                label = { Text(s.title) },
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.episodes_count, season.title, season.episodeCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 56.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .border(0.dp, Color.Transparent),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items((1..season.episodeCount).toList()) { ep ->
                        FilledTonalButton(
                            onClick = { selectedEpisode = ep },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (selectedEpisode == ep) "E$ep ✓" else "E$ep",
                                style = MaterialTheme.typography.labelMedium,
                                color =
                                    if (selectedEpisode ==
                                        ep
                                    ) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                            )
                        }
                    }
                }
            }

            if (detail.cast.isNotEmpty()) {
                Text(stringResource(R.string.cast_title), style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(detail.cast, key = { it.name + (it.character ?: "") }) { person ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
                            PosterImage(
                                url = person.profile,
                                modifier =
                                    Modifier
                                        .size(72.dp)
                                        .clip(CircleShape),
                            )
                            Text(person.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            person.character?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (detail.similar.isNotEmpty()) {
            SectionHeader(stringResource(R.string.similar_title))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(detail.similar, key = { "${it.type}:${it.id}" }) { item ->
                    MediaCard(item = item, onClick = { onOpenDetail(item) }, modifier = Modifier.width(132.dp))
                }
            }
        }
        Box(Modifier.height(28.dp))
    }
}
