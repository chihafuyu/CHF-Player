package com.chfplayer.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.chfplayer.app.PipState
import com.chfplayer.app.data.local.HistoryEntry
import com.chfplayer.app.data.local.LocalStore
import com.chfplayer.app.data.repository.MediaRepository
import com.chfplayer.app.data.repository.SourceUi
import com.chfplayer.app.data.repository.StreamData
import com.chfplayer.app.data.repository.SubtitleUi
import com.chfplayer.app.ui.components.ErrorState
import com.chfplayer.app.ui.components.LoadingState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerArgs(
    val id: String,
    val type: String,
    val title: String,
    val season: Int,
    val episode: Int,
)

class PlayerViewModel(
    private val repo: MediaRepository,
    private val store: LocalStore,
    private val args: PlayerArgs,
) : ViewModel() {

    sealed interface UiState {
        data object Loading : UiState
        data class Ready(
            val data: StreamData,
            val sourceIndex: Int,
            val startPositionMs: Long,
        ) : UiState
        data class Error(val message: String) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            try {
                val saved = store.progressFor(args.id, args.type, args.season, args.episode)?.positionMs ?: 0L
                val data = repo.stream(args.id, args.type, args.season, args.episode)
                _state.value = if (data.sources.isEmpty()) {
                    UiState.Error("Tidak ada server stream yang tersedia untuk judul ini. Coba lagi nanti.")
                } else {
                    UiState.Ready(data, 0, saved)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UiState.Error("Gagal mengambil stream. (${e.message ?: "error"})")
            }
        }
    }

    fun selectSource(index: Int) {
        _state.update { current ->
            if (current is UiState.Ready && index in current.data.sources.indices) {
                current.copy(sourceIndex = index, startPositionMs = 0L)
            } else current
        }
    }

    /** Switch to another provider (alternates from the API), keeping playback position. */
    fun selectProvider(provider: String, keepPositionMs: Long) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            try {
                val data = repo.stream(args.id, args.type, args.season, args.episode, provider)
                _state.value = if (data.sources.isEmpty()) {
                    UiState.Error("Provider $provider tidak punya stream untuk judul ini.")
                } else {
                    UiState.Ready(data, 0, keepPositionMs)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UiState.Error("Gagal memuat provider $provider. (${e.message ?: "error"})")
            }
        }
    }

    fun onPlaybackError() {
        _state.update { current ->
            when {
                current !is UiState.Ready -> current
                current.sourceIndex < current.data.sources.lastIndex ->
                    current.copy(sourceIndex = current.sourceIndex + 1, startPositionMs = 0L)
                else -> UiState.Error("Server gagal memutar video. Coba server lain dari menu Server.")
            }
        }
    }

    fun saveProgress(positionMs: Long, durationMs: Long) {
        if (positionMs <= 0 || durationMs <= 0) return
        viewModelScope.launch {
            store.saveProgress(
                HistoryEntry(
                    id = args.id,
                    type = args.type,
                    title = args.title.ifBlank { "Video" },
                    poster = null,
                    backdrop = null,
                    season = args.season,
                    episode = args.episode,
                    positionMs = positionMs,
                    durationMs = durationMs,
                )
            )
        }
    }

    companion object {
        fun factory(repo: MediaRepository, store: LocalStore, args: PlayerArgs): ViewModelProvider.Factory =
            viewModelFactory { initializer { PlayerViewModel(repo, store, args) } }
    }
}

@Composable
fun PlayerScreen(
    repo: MediaRepository,
    store: LocalStore,
    args: PlayerArgs,
    onBack: () -> Unit,
) {
    val vm: PlayerViewModel = viewModel(factory = PlayerViewModel.factory(repo, store, args))
    val state by vm.state.collectAsState()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when (val s = state) {
            is PlayerViewModel.UiState.Loading -> LoadingState(message = "Menyiapkan stream…")
            is PlayerViewModel.UiState.Error -> ErrorState(message = s.message, onRetry = { vm.load() })
            is PlayerViewModel.UiState.Ready -> PlayerBox(
                vm = vm,
                ready = s,
                args = args,
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun PlayerBox(
    vm: PlayerViewModel,
    ready: PlayerViewModel.UiState.Ready,
    args: PlayerArgs,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val source = ready.data.sources[ready.sourceIndex]
    val inPip by PipState.isInPip
    var showServers by remember { mutableStateOf(false) }
    val fullscreen = remember { mutableStateOf(false) }

    val exoPlayer = remember(source) {
        buildPlayer(context, source, ready.data.subtitles, ready.startPositionMs)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                vm.onPlaybackError()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            vm.saveProgress(exoPlayer.currentPosition, exoPlayer.duration)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        exoPlayer.playWhenReady = true
        while (true) {
            delay(5_000)
            val duration = exoPlayer.duration
            if (duration > 0) vm.saveProgress(exoPlayer.currentPosition, duration)
        }
    }

    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        PipState.activePlayer.value = true
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            PipState.activePlayer.value = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (activity != null) setSystemBarsVisible(activity, true)
        }
    }

    Box(Modifier.fillMaxSize()) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(android.graphics.Color.BLACK)
                useController = true
                setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                player = exoPlayer
                setFullscreenButtonClickListener {
                    val act = activity ?: return@setFullscreenButtonClickListener
                    val nowFullscreen = !fullscreen.value
                    fullscreen.value = nowFullscreen
                    if (nowFullscreen) {
                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        setSystemBarsVisible(act, false)
                    } else {
                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        setSystemBarsVisible(act, true)
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    )

    if (!inPip) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = args.title.ifBlank { "Now Playing" },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val quality = source.quality?.takeIf { it.isNotBlank() }
                Text(
                    text = listOfNotNull(source.label, quality).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        FilledTonalButton(
            onClick = { showServers = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 84.dp),
        ) {
            Icon(Icons.Filled.Settings, contentDescription = null)
            Text("Server")
        }
    }

    if (showServers) {
        AlertDialog(
            onDismissRequest = { showServers = false },
            title = { Text("Pilih Server") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ready.data.sources.forEachIndexed { index, candidate ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.selectSource(index)
                                    showServers = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = index == ready.sourceIndex, onClick = {
                                vm.selectSource(index)
                                showServers = false
                            })
                            Column {
                                Text(candidate.label, style = MaterialTheme.typography.bodyLarge)
                                candidate.quality?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (ready.data.alternates.isNotEmpty()) {
                        Text(
                            "Provider lain",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                        )
                        ready.data.alternates.forEach { provider ->
                            TextButton(
                                onClick = {
                                    vm.selectProvider(provider, exoPlayer.currentPosition)
                                    showServers = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(provider.replace('_', ' ').uppercase())
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showServers = false }) { Text("Tutup") }
            },
        )
    }
    }
}

private fun buildPlayer(
    context: Context,
    source: SourceUi,
    subtitles: List<SubtitleUi>,
    startPositionMs: Long,
): ExoPlayer {
    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36 CHFPlayer/1.0"
        )
        .setDefaultRequestProperties(source.headers)
        .setAllowCrossProtocolRedirects(true)
    val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

    val subtitleConfigs = subtitles.mapNotNull { sub ->
        runCatching {
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setMimeType(mimeTypeFor(sub.url))
                .setLanguage(sub.code)
                .setLabel(sub.label)
                .build()
        }.getOrNull()
    }
    val mediaItem = MediaItem.Builder()
        .setUri(source.url)
        .setSubtitleConfigurations(subtitleConfigs)
        .build()

    val mediaSource = if (source.url.contains(".m3u8", ignoreCase = true)) {
        HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
    } else {
        ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
    }

    return ExoPlayer.Builder(context).build().apply {
        setMediaSource(mediaSource)
        if (startPositionMs > 5_000) seekTo(startPositionMs)
        prepare()
    }
}

private fun mimeTypeFor(url: String): String {
    val clean = url.substringBefore('?').lowercase()
    return when {
        clean.endsWith(".vtt") -> "text/vtt"
        clean.endsWith(".ass") || clean.endsWith(".ssa") -> "text/x-ssa"
        else -> "application/x-subrip"
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun setSystemBarsVisible(activity: Activity, visible: Boolean) {
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    if (visible) {
        controller.show(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
