package com.chfplayer.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.chfplayer.app.PipState
import com.chfplayer.app.R
import com.chfplayer.app.data.local.HistoryEntry
import com.chfplayer.app.data.local.LocalStore
import com.chfplayer.app.data.local.PlayerSettings
import com.chfplayer.app.data.repository.MediaRepository
import com.chfplayer.app.data.repository.SourceUi
import com.chfplayer.app.data.repository.StreamData
import com.chfplayer.app.data.repository.SubtitleUi
import com.chfplayer.app.data.repository.hasSubtitleLanguage
import com.chfplayer.app.data.repository.normalizeLangCode
import com.chfplayer.app.ui.components.ErrorState
import com.chfplayer.app.ui.components.LoadingState
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerArgs(
    val id: String,
    val type: String,
    val title: String,
    val season: Int,
    val episode: Int,
    /** Total episodes for anime autoplay-next computation (0 = unknown). */
    val animeTotalEpisodes: Int = 0,
    /** TV seasons spec "number:count,number:count" for autoplay-next ("" = unknown). */
    val tvSeasonsSpec: String = "",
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
            val preferredSubtitleLanguage: String? = null,
        ) : UiState

        data class Error(
            @StringRes val messageRes: Int,
            val args: List<Any> = emptyList(),
        ) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state.asStateFlow()

    val settingsState: StateFlow<PlayerSettings> =
        store.settings.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            PlayerSettings(),
        )

    init {
        load()
    }

    fun setAutoplayNext(enabled: Boolean) {
        viewModelScope.launch {
            store.saveSettings(settingsState.value.copy(autoplayNextEpisode = enabled))
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            try {
                val settings = store.settings.first()
                val saved = store.progressFor(args.id, args.type, args.season, args.episode)?.positionMs ?: 0L
                val data =
                    repo.stream(
                        id = args.id,
                        type = args.type,
                        season = args.season,
                        episode = args.episode,
                        preferredSubtitleLanguage = settings.preferredSubtitleLanguage.takeIf { it.isNotBlank() },
                        tryAlternatesForSubtitle = settings.tryAlternatesForSubtitle,
                    )
                _state.value =
                    if (data.sources.isEmpty()) {
                        UiState.Error(R.string.player_error_no_server)
                    } else {
                        UiState.Ready(
                            data = data,
                            sourceIndex = 0,
                            startPositionMs = saved,
                            preferredSubtitleLanguage = settings.preferredSubtitleLanguage.takeIf { it.isNotBlank() },
                        )
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UiState.Error(R.string.player_error_fetch, listOf(e.message ?: "error"))
            }
        }
    }

    fun selectSource(index: Int) {
        _state.update { current ->
            if (current is UiState.Ready && index in current.data.sources.indices) {
                current.copy(sourceIndex = index, startPositionMs = 0L)
            } else {
                current
            }
        }
    }

    /** Switch to another provider (alternates from the API), keeping playback position. */
    fun selectProvider(
        provider: String,
        keepPositionMs: Long,
    ) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            try {
                val settings = store.settings.first()
                val data = repo.stream(args.id, args.type, args.season, args.episode, provider)
                _state.value =
                    if (data.sources.isEmpty()) {
                        UiState.Error(R.string.player_error_provider, listOf(provider))
                    } else {
                        UiState.Ready(
                            data = data,
                            sourceIndex = 0,
                            startPositionMs = keepPositionMs,
                            preferredSubtitleLanguage = settings.preferredSubtitleLanguage.takeIf { it.isNotBlank() },
                        )
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UiState.Error(R.string.player_error_provider_load, listOf(provider, e.message ?: "error"))
            }
        }
    }

    /**
     * Search alternate providers for one that actually carries subtitles in
     * [code] (e.g. Indonesian only exists on some providers), then switch to
     * it keeping the playback position. Returns false when none carries it.
     */
    suspend fun findProviderWithSubtitle(
        code: String,
        keepPositionMs: Long,
    ): Boolean {
        val data =
            try {
                repo.stream(
                    id = args.id,
                    type = args.type,
                    season = args.season,
                    episode = args.episode,
                    preferredSubtitleLanguage = code,
                    tryAlternatesForSubtitle = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CHFPlayer", "Subtitle provider search failed for $code", e)
                return false
            }
        if (data.sources.isEmpty() || !data.hasSubtitleLanguage(code)) return false
        _state.value =
            UiState.Ready(
                data = data,
                sourceIndex = 0,
                startPositionMs = keepPositionMs,
                preferredSubtitleLanguage = code,
            )
        return true
    }

    fun onPlaybackError() {
        _state.update { current ->
            when {
                current !is UiState.Ready -> current
                current.sourceIndex < current.data.sources.lastIndex ->
                    current.copy(sourceIndex = current.sourceIndex + 1, startPositionMs = 0L)
                else -> UiState.Error(R.string.player_error_playback)
            }
        }
    }

    fun saveProgress(
        positionMs: Long,
        durationMs: Long,
    ) {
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
                ),
            )
        }
    }

    companion object {
        fun factory(
            repo: MediaRepository,
            store: LocalStore,
            args: PlayerArgs,
        ): ViewModelProvider.Factory = viewModelFactory { initializer { PlayerViewModel(repo, store, args) } }
    }
}

@Composable
fun PlayerScreen(
    repo: MediaRepository,
    store: LocalStore,
    args: PlayerArgs,
    onBack: () -> Unit,
    onPlayNext: (season: Int, episode: Int) -> Unit,
) {
    val vm: PlayerViewModel = viewModel(factory = PlayerViewModel.factory(repo, store, args))
    val state by vm.state.collectAsState()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when (val s = state) {
            is PlayerViewModel.UiState.Loading -> LoadingState(message = stringResource(R.string.player_loading))
            is PlayerViewModel.UiState.Error ->
                ErrorState(
                    message = stringResource(s.messageRes, *s.args.toTypedArray()),
                    onRetry = { vm.load() },
                )
            is PlayerViewModel.UiState.Ready ->
                PlayerBox(
                    vm = vm,
                    ready = s,
                    args = args,
                    onBack = onBack,
                    onPlayNext = onPlayNext,
                )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerBox(
    vm: PlayerViewModel,
    ready: PlayerViewModel.UiState.Ready,
    args: PlayerArgs,
    onBack: () -> Unit,
    onPlayNext: (season: Int, episode: Int) -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val source = ready.data.sources[ready.sourceIndex]
    val inPip by PipState.isInPip
    var showSettings by remember { mutableStateOf(false) }
    val fullscreen = remember { mutableStateOf(false) }
    var qualityPreset by remember { mutableStateOf(QualityPreset.AUTO) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var subtitleSize by remember { mutableStateOf(SubtitleSize.NORMAL) }
    var aspectMode by remember { mutableStateOf(AspectMode.AUTO) }
    var selectedSubtitleKey by remember(source.url) { mutableStateOf<String?>(null) }
    var tracksVersion by remember { mutableIntStateOf(0) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    val nextEpisode: Pair<Int, Int>? = remember(args) { computeNextEpisode(args) }
    val playerSettings by vm.settingsState.collectAsState()
    val scope = rememberCoroutineScope()

    var alternateTypeTried by remember(source.url) { mutableStateOf(false) }
    val baseUseHls =
        source.type.equals("hls", ignoreCase = true) || source.url.contains(".m3u8", ignoreCase = true)
    val useHls = if (alternateTypeTried) !baseUseHls else baseUseHls
    val exoPlayer =
        remember(source, ready.preferredSubtitleLanguage, useHls) {
            buildPlayer(
                context,
                source,
                ready.data.subtitles,
                ready.startPositionMs,
                ready.preferredSubtitleLanguage,
                useHls,
            )
        }

    fun applyQuality(preset: QualityPreset) {
        val (width, height) =
            if (preset == QualityPreset.AUTO) {
                val metrics = context.resources.displayMetrics
                val maxDimension = maxOf(metrics.widthPixels, metrics.heightPixels)
                maxDimension to maxDimension
            } else {
                preset.maxWidth to preset.maxHeight
            }
        exoPlayer.trackSelectionParameters =
            exoPlayer.trackSelectionParameters
                .buildUpon()
                .setMaxVideoSize(width, height)
                .build()
    }

    fun applySubtitleSelection(
        option: SubtitleOption?,
        disabled: Boolean,
    ) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)
        Log.d("CHFPlayer", "applySubtitleSelection: code=${option?.code} group=${option?.group != null} disabled=$disabled")
        val group = option?.group
        when {
            disabled -> Unit
            group != null -> {
                builder.setPreferredTextLanguage(option.code)
                builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.index))
            }
            option != null -> builder.setPreferredTextLanguage(option.code)
            ready.preferredSubtitleLanguage != null ->
                builder.setPreferredTextLanguage(ready.preferredSubtitleLanguage)
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    fun applyAspectMode(mode: AspectMode) {
        playerViewRef?.resizeMode = mode.resizeMode
    }

    fun applySubtitleSize(size: SubtitleSize) {
        val subtitleView = playerViewRef?.subtitleView ?: return
        if (size == SubtitleSize.NORMAL) {
            subtitleView.setUserDefaultTextSize()
        } else {
            subtitleView.setFractionalTextSize(size.fractional)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener =
            object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    if (!alternateTypeTried && hasUnrecognizedFormatCause(error)) {
                        // Same URL, wrong source type guess: retry once flipped.
                        alternateTypeTried = true
                        Log.w("CHFPlayer", "Unrecognized format, retrying same source with alternate type", error)
                    } else {
                        vm.onPlaybackError()
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    // Keep the screen on only while actually playing (battery).
                    val window = activity?.window ?: return
                    if (isPlaying) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                override fun onTracksChanged(tracks: Tracks) {
                    Log.d("CHFPlayer", "tracks changed: ${tracks.groups.map { "${it.type}:${it.length}" }}")
                    tracksVersion++
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED && vm.settingsState.value.autoplayNextEpisode) {
                        nextEpisode?.let { (season, episode) -> onPlayNext(season, episode) }
                    }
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

    LaunchedEffect(exoPlayer) {
        // Reapply session playback settings on freshly created players
        // (e.g. after switching server/provider).
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        applyQuality(qualityPreset)
        applyAspectMode(aspectMode)
        applySubtitleSize(subtitleSize)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(exoPlayer, lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                // Pause when the app goes to background (unless in PiP) so
                // video decoding does not drain battery behind the scenes.
                if (event == Lifecycle.Event.ON_PAUSE && activity?.isInPictureInPictureMode != true) {
                    exoPlayer.pause()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        PipState.activePlayer.value = true
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            PipState.activePlayer.value = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (activity != null) setSystemBarsVisible(activity, true)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        playerViewRef = this
                        layoutParams =
                            ViewGroup.LayoutParams(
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
                modifier =
                    if (fullscreen.value) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxWidth().statusBarsPadding().aspectRatio(16f / 9f)
                    },
            )

            BackHandler(enabled = fullscreen.value) {
                fullscreen.value = false
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                activity?.let { setSystemBarsVisible(it, true) }
            }

            if (!fullscreen.value && !inPip) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = args.title.ifBlank { stringResource(R.string.player_now_playing) },
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val qualityText = source.quality?.takeIf { it.isNotBlank() }
                    Text(
                        text =
                            stringResource(
                                R.string.player_meta_subtitles,
                                listOfNotNull(source.label, qualityText).joinToString(" • "),
                                ready.data.subtitles.size,
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FilledTonalButton(
                        onClick = { showSettings = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null)
                        Text(stringResource(R.string.player_pick_server))
                    }
                    if (ready.data.subtitles.isEmpty()) {
                        Text(
                            stringResource(R.string.player_no_subtitles),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        } // Column

        if (!inPip) {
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

            if (fullscreen.value) {
                IconButton(
                    onClick = { showSettings = true },
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 84.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.cd_choose_server), tint = Color.White)
                }
            }
        }

        if (showSettings) {
            val subtitleOptions =
                remember(exoPlayer, tracksVersion) {
                    buildSubtitleOptions(exoPlayer.currentTracks, ready.data.subtitles, ready.preferredSubtitleLanguage)
                }
            val autoSubtitleKey = subtitleOptions.firstOrNull { it.isSelected }?.key
            ModalBottomSheet(
                onDismissRequest = { showSettings = false },
                sheetState = rememberBottomSheetState(SheetValue.Expanded, setOf(SheetValue.Hidden, SheetValue.Expanded)),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Text(stringResource(R.string.playback_settings), style = MaterialTheme.typography.titleMedium)

                    SettingsSection(title = stringResource(R.string.setting_subtitles)) {
                        SubtitleOptionRow(
                            label = stringResource(R.string.subtitle_auto),
                            selected = selectedSubtitleKey == null,
                            onClick = {
                                selectedSubtitleKey = null
                                applySubtitleSelection(null, false)
                            },
                        )
                        SubtitleOptionRow(
                            label = stringResource(R.string.subtitle_off),
                            selected = selectedSubtitleKey == "off",
                            onClick = {
                                selectedSubtitleKey = "off"
                                applySubtitleSelection(null, true)
                            },
                        )
                        subtitleOptions.forEach { option ->
                            SubtitleOptionRow(
                                label = option.label,
                                selected = (selectedSubtitleKey ?: autoSubtitleKey) == option.key,
                                onClick = {
                                    selectedSubtitleKey = option.key
                                    if (option.group == null) {
                                        // Option came from the stream's subtitle list, not from
                                        // a player track: find a provider carrying this language.
                                        scope.launch {
                                            val found = vm.findProviderWithSubtitle(option.code, exoPlayer.currentPosition)
                                            if (found) {
                                                applySubtitleSelection(option, false)
                                            } else {
                                                selectedSubtitleKey = null
                                            }
                                        }
                                    } else {
                                        applySubtitleSelection(option, false)
                                    }
                                },
                            )
                        }
                    }

                    SettingsSection(title = stringResource(R.string.server_dialog_title)) {
                        ready.data.sources.forEachIndexed { index, candidate ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.selectSource(index) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RadioButton(selected = index == ready.sourceIndex, onClick = { vm.selectSource(index) })
                                Column {
                                    Text(candidate.label, style = MaterialTheme.typography.bodyLarge)
                                    candidate.quality?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        if (ready.data.alternates.isNotEmpty()) {
                            Text(
                                stringResource(R.string.server_other_providers),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            )
                            ready.data.alternates.forEach { provider ->
                                TextButton(
                                    onClick = { vm.selectProvider(provider, exoPlayer.currentPosition) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(provider.replace('_', ' ').uppercase())
                                }
                            }
                        }
                    }

                    SettingsSection(title = stringResource(R.string.setting_quality)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(QualityPreset.entries) { preset ->
                                FilterChip(
                                    selected = qualityPreset == preset,
                                    onClick = {
                                        qualityPreset = preset
                                        applyQuality(preset)
                                    },
                                    label = { Text(preset.literalLabel ?: stringResource(R.string.quality_auto)) },
                                )
                            }
                        }
                    }

                    SettingsSection(title = stringResource(R.string.setting_speed)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(SPEED_OPTIONS) { (speed, label) ->
                                FilterChip(
                                    selected = playbackSpeed == speed,
                                    onClick = {
                                        playbackSpeed = speed
                                        exoPlayer.setPlaybackSpeed(speed)
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    SettingsSection(title = stringResource(R.string.setting_subtitle_size)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(SubtitleSize.entries) { size ->
                                FilterChip(
                                    selected = subtitleSize == size,
                                    onClick = {
                                        subtitleSize = size
                                        applySubtitleSize(size)
                                    },
                                    label = {
                                        Text(
                                            stringResource(
                                                when (size) {
                                                    SubtitleSize.SMALL -> R.string.subtitle_size_small
                                                    SubtitleSize.NORMAL -> R.string.subtitle_size_normal
                                                    SubtitleSize.LARGE -> R.string.subtitle_size_large
                                                },
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }

                    SettingsSection(title = stringResource(R.string.setting_aspect_ratio)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AspectMode.entries) { mode ->
                                FilterChip(
                                    selected = aspectMode == mode,
                                    onClick = {
                                        aspectMode = mode
                                        applyAspectMode(mode)
                                    },
                                    label = { Text(stringResource(mode.labelRes)) },
                                )
                            }
                        }
                    }

                    if (nextEpisode != null) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.setting_autoplay_next),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = playerSettings.autoplayNextEpisode,
                                onCheckedChange = { vm.setAutoplayNext(it) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class QualityPreset(
    val literalLabel: String?,
    val maxWidth: Int,
    val maxHeight: Int,
) {
    AUTO(null, 0, 0),
    P1080("1080p", 1920, 1080),
    P720("720p", 1280, 720),
    P480("480p", 854, 480),
    P360("360p", 640, 360),
}

private enum class SubtitleSize(
    val fractional: Float,
) {
    SMALL(0.04f),
    NORMAL(0.053f),
    LARGE(0.07f),
}

private enum class AspectMode(
    @StringRes val labelRes: Int,
    val resizeMode: Int,
) {
    AUTO(R.string.aspect_auto, AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL(R.string.aspect_fill, AspectRatioFrameLayout.RESIZE_MODE_FILL),
    FIT_WIDTH(R.string.aspect_fit_width, AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH),
    FIT_HEIGHT(R.string.aspect_fit_height, AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT),
}

private val SPEED_OPTIONS: List<Pair<Float, String>> =
    listOf(
        0.5f to "0.5×",
        0.75f to "0.75×",
        1f to "1×",
        1.25f to "1.25×",
        1.5f to "1.5×",
        2f to "2×",
    )

private data class SubtitleOption(
    val key: String,
    val label: String,
    val code: String,
    val group: Tracks.Group?,
    val index: Int,
    val isSelected: Boolean,
)

private fun friendlyLanguageLabel(code: String): String {
    val display = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault())
    return if (display.isBlank()) code.uppercase() else "$display (${code.uppercase()})"
}

private fun canonicalLangCode(raw: String?): String {
    val normalized = normalizeLangCode(raw)
    if (normalized == "und") return normalized
    val language = Locale.forLanguageTag(normalized.replace('_', '-')).language
    return language.takeIf { it.isNotBlank() } ?: normalized
}

private fun buildSubtitleOptions(
    tracks: Tracks,
    subtitles: List<SubtitleUi>,
    preferredCode: String?,
): List<SubtitleOption> {
    val fromPlayer = mutableListOf<SubtitleOption>()
    tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.forEach { group ->
        for (index in 0 until group.length) {
            val format = group.getTrackFormat(index)
            val code = canonicalLangCode(format.language ?: format.label)
            fromPlayer +=
                SubtitleOption(
                    key = "${group.mediaTrackGroup.hashCode()}:$index",
                    label = friendlyLanguageLabel(code),
                    code = code,
                    group = group,
                    index = index,
                    isSelected = group.isTrackSelected(index),
                )
        }
    }
    // Providers often ship several files per language (dut/nld/nl, cs/cze...):
    // keep exactly one option per canonical language, preferring the selected track.
    val dedupedPlayer =
        fromPlayer.groupBy { it.code }.values.map { group -> group.firstOrNull { it.isSelected } ?: group.first() }
    val playerCodes = dedupedPlayer.map { it.code }.toSet()
    val fromData =
        subtitles
            .groupBy { canonicalLangCode(it.code) }
            .values
            .map { it.first() }
            .filter { canonicalLangCode(it.code) !in playerCodes }
            .map { sub ->
                val code = canonicalLangCode(sub.code)
                SubtitleOption(
                    key = "data:$code:${sub.url.hashCode()}",
                    label = friendlyLanguageLabel(code),
                    code = code,
                    group = null,
                    index = -1,
                    isSelected = false,
                )
            }
    val preferred = preferredCode?.let { canonicalLangCode(it) }
    val merged =
        (dedupedPlayer + fromData).sortedWith(
            compareByDescending<SubtitleOption> { it.code == preferred }.thenBy { it.label.lowercase() },
        )
    Log.d("CHFPlayer", "subtitleOptions: player=${dedupedPlayer.size} data=${fromData.size} codes=${merged.take(6).map { it.code }}")
    return merged
}

private fun parseSeasonsSpec(spec: String): List<Pair<Int, Int>> =
    spec.split(',').mapNotNull { part ->
        val pieces = part.split(':')
        if (pieces.size != 2) return@mapNotNull null
        val season = pieces[0].toIntOrNull() ?: return@mapNotNull null
        val count = pieces[1].toIntOrNull() ?: return@mapNotNull null
        season to count
    }

private fun computeNextEpisode(args: PlayerArgs): Pair<Int, Int>? {
    if (args.type == "anime") {
        return if (args.animeTotalEpisodes > 0 && args.episode in 1 until args.animeTotalEpisodes) {
            0 to args.episode + 1
        } else {
            null
        }
    }
    if (args.type != "tv" || args.tvSeasonsSpec.isBlank()) return null
    val seasons = parseSeasonsSpec(args.tvSeasonsSpec)
    val index = seasons.indexOfFirst { it.first == args.season }
    if (index < 0) return null
    val (seasonNumber, episodeCount) = seasons[index]
    return if (args.episode < episodeCount) {
        seasonNumber to args.episode + 1
    } else {
        seasons.getOrNull(index + 1)?.let { it.first to 1 }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun SubtitleOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun hasUnrecognizedFormatCause(error: Throwable): Boolean {
    var current: Throwable? = error
    while (current != null) {
        if (current is UnrecognizedInputFormatException) return true
        current = current.cause
    }
    return false
}

private fun buildPlayer(
    context: Context,
    source: SourceUi,
    subtitles: List<SubtitleUi>,
    startPositionMs: Long,
    preferredSubtitleLanguage: String?,
    useHls: Boolean,
): ExoPlayer {
    val httpFactory =
        DefaultHttpDataSource
            .Factory()
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36 CHFPlayer/1.0",
            ).setDefaultRequestProperties(source.headers)
            .setAllowCrossProtocolRedirects(true)
    val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

    val subtitleConfigs =
        subtitles.mapNotNull { sub ->
            runCatching {
                MediaItem.SubtitleConfiguration
                    .Builder(Uri.parse(sub.url))
                    .setMimeType(mimeTypeFor(sub.url))
                    .setLanguage(sub.code)
                    .setLabel(sub.label)
                    .build()
            }.getOrNull()
        }
    val mediaItem =
        MediaItem
            .Builder()
            .setUri(source.url)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()

    val mediaSource =
        if (useHls) {
            HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
        }

    return ExoPlayer.Builder(context).build().apply {
        val trackParams = trackSelectionParameters.buildUpon()
        if (!preferredSubtitleLanguage.isNullOrBlank()) {
            trackParams.setPreferredTextLanguage(preferredSubtitleLanguage)
        }
        // Never decode video larger than the physical screen: decoding 4K on
        // a 1080p panel only wastes battery and generates heat.
        val maxDimension =
            maxOf(
                context.resources.displayMetrics.widthPixels,
                context.resources.displayMetrics.heightPixels,
            )
        if (maxDimension > 0) {
            trackParams.setMaxVideoSize(maxDimension, maxDimension)
        }
        trackSelectionParameters = trackParams.build()
        setMediaSource(mediaSource)
        if (startPositionMs > 5_000) seekTo(startPositionMs)
        prepare()
    }
}

private fun mimeTypeFor(url: String): String {
    // Subtitle URLs may be proxied (token query params after the real path),
    // so match the format marker anywhere in the URL instead of endsWith.
    val lower = url.lowercase()
    return when {
        ".vtt" in lower -> "text/vtt"
        ".ass" in lower || ".ssa" in lower -> "text/x-ssa"
        else -> "application/x-subrip"
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private fun setSystemBarsVisible(
    activity: Activity,
    visible: Boolean,
) {
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    if (visible) {
        controller.show(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
