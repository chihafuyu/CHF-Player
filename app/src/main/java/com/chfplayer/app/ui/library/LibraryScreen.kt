package com.chfplayer.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chfplayer.app.R
import com.chfplayer.app.data.local.FavoriteEntry
import com.chfplayer.app.data.local.HistoryEntry
import com.chfplayer.app.data.local.LocalStore
import com.chfplayer.app.data.repository.MediaUi
import com.chfplayer.app.ui.components.EmptyState
import com.chfplayer.app.ui.components.MediaCard
import com.chfplayer.app.ui.components.PosterImage
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    store: LocalStore,
    onOpenDetail: (MediaUi) -> Unit,
    onPlayHistory: (HistoryEntry) -> Unit,
) {
    val favorites by store.favorites.collectAsState(initial = emptyList())
    val history by store.history.collectAsState(initial = emptyList())
    var tab by remember { mutableIntStateOf(0) }
    val scope = remember { CoroutineScope(Dispatchers.Main.immediate) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.nav_library),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text(stringResource(R.string.tab_history, history.size)) })
            }
            item {
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text(stringResource(R.string.tab_favorites, favorites.size)) })
            }
        }

        if (tab == 0) {
            if (history.isEmpty()) {
                EmptyState(stringResource(R.string.history_empty))
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { scope.launch { store.clearHistory() } }) {
                        Text(stringResource(R.string.clear_history))
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(history, key = { it.key }) { entry ->
                        HistoryRow(
                            entry = entry,
                            onClick = { onPlayHistory(entry) },
                            onRemove = { scope.launch { store.removeHistory(entry.key) } },
                        )
                    }
                }
            }
        } else {
            if (favorites.isEmpty()) {
                EmptyState(stringResource(R.string.favorites_empty))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 118.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(favorites, key = { "${it.type}:${it.id}" }) { fav ->
                        MediaCard(item = fav.toMediaUi(), onClick = { onOpenDetail(fav.toMediaUi()) })
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val dateText =
        remember(entry.updatedAt) {
            SimpleDateFormat("dd MMM yyyy, HH:mm").format(Date(entry.updatedAt))
        }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterImage(
            url = entry.backdrop ?: entry.poster,
            modifier =
                Modifier
                    .width(112.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(8.dp)),
        )
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(entry.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val episodeText =
                buildString {
                    if (entry.season > 0) append("S${entry.season} ")
                    if (entry.episode > 0) append("E${entry.episode} ")
                    append(entry.type.uppercase())
                    append(" • ").append(dateText)
                }
            Text(episodeText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            LinearProgressIndicator(
                progress = { entry.progressFraction },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_remove_history))
        }
    }
}

private fun FavoriteEntry.toMediaUi() =
    MediaUi(
        id = id,
        title = title,
        type = type,
        poster = poster,
        backdrop = backdrop,
        rating = rating,
        year = year,
        overview = null,
    )
