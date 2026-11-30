package com.github.damontecres.wholphin.tvmode

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.tvmode.core.ChannelKind
import com.github.damontecres.wholphin.tvmode.ui.BreakCard
import com.github.damontecres.wholphin.tvmode.ui.ClassicOverlay
import com.github.damontecres.wholphin.tvmode.ui.CrtOverlay
import com.github.damontecres.wholphin.tvmode.ui.DigitOverlay
import com.github.damontecres.wholphin.tvmode.ui.FAVOURITES_TAB
import com.github.damontecres.wholphin.tvmode.ui.FeaturePresentationCard
import com.github.damontecres.wholphin.tvmode.ui.FourThreeFrame
import com.github.damontecres.wholphin.tvmode.ui.GuideModel
import com.github.damontecres.wholphin.tvmode.ui.ImageUrls
import com.github.damontecres.wholphin.tvmode.ui.LineupOverlay
import com.github.damontecres.wholphin.tvmode.ui.LocalTvTheme
import com.github.damontecres.wholphin.tvmode.ui.MusicScreen
import com.github.damontecres.wholphin.tvmode.ui.OverlayData
import com.github.damontecres.wholphin.tvmode.ui.PausedScreensaver
import com.github.damontecres.wholphin.tvmode.ui.RatingBug
import com.github.damontecres.wholphin.tvmode.ui.RetroGuide
import com.github.damontecres.wholphin.tvmode.ui.SatelliteOverlay
import com.github.damontecres.wholphin.tvmode.ui.SearchSheet
import com.github.damontecres.wholphin.tvmode.ui.SettingsDialog
import com.github.damontecres.wholphin.tvmode.ui.SignedOffCard
import com.github.damontecres.wholphin.tvmode.ui.SoundFx
import com.github.damontecres.wholphin.tvmode.ui.StarKey
import com.github.damontecres.wholphin.tvmode.ui.StillWatchingPrompt
import com.github.damontecres.wholphin.tvmode.ui.ThemeEditorDialog
import com.github.damontecres.wholphin.tvmode.ui.ThemeRoles
import com.github.damontecres.wholphin.tvmode.ui.TrackMenuDialog
import com.github.damontecres.wholphin.tvmode.ui.TrailerPanel
import com.github.damontecres.wholphin.tvmode.ui.TuningSplash
import com.github.damontecres.wholphin.tvmode.ui.TvText
import com.github.damontecres.wholphin.tvmode.ui.TvTheme
import com.github.damontecres.wholphin.tvmode.ui.UpNextCard
import com.github.damontecres.wholphin.tvmode.ui.Watermark
import com.github.damontecres.wholphin.tvmode.ui.WeatherScreen
import kotlinx.coroutines.delay

/**
 * TV mode. Full screen: Up/Down or Channel +/- change channel, digits tune by number, OK or Back opens the guide,
 * Left/Right/Info show the overlay, Play/Pause pauses, a long press on Back returns to the previous channel. In the
 * guide, OK on the programme airing now tunes to it and Back leaves TV mode.
 */
@Composable
fun CableTvScreen(
    modifier: Modifier = Modifier,
    viewModel: CableTvViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val player by viewModel.player.collectAsState()
    val settings by viewModel.settings.collectAsState()
    // States passed down unread, so a tick or a loaded description only recomposes what shows it.
    val details = viewModel.details.collectAsState()
    val clock = viewModel.clock.collectAsState()
    val focusRequester = remember { FocusRequester() }
    var guideCategory by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    val backState = remember { BackPress() }
    val images = remember(viewModel) { ImageUrls(viewModel::imageUrl) }
    val customThemes by viewModel.customThemes.collectAsState()
    var showThemeEditor by remember { mutableStateOf(false) }
    val theme =
        remember(settings.theme, settings.accent, settings.focus, settings.customTheme, customThemes) {
            val custom = customThemes.firstOrNull { it.id == settings.customTheme }
            val base = custom?.let { ThemeRoles.apply(TvTheme.of(it.base), it.colors) } ?: TvTheme.of(settings.theme)
            base.customized(settings.accent.argb, settings.focus.argb)
        }
    val sounds = remember { SoundFx() }
    DisposableEffect(Unit) { onDispose { sounds.release() } }
    LaunchedEffect(state.channel?.id) { if (settings.uiSounds && state.channel != null) sounds.channelChange() }
    LaunchedEffect(state.showGuide) { if (settings.uiSounds && state.showGuide) sounds.guideOpen() }

    // Counts the times the app has come back to the screen after being off it. The video surface and the captions are
    // rebuilt each time, so nothing drawn before leaving (a frozen caption, a dead surface) survives the return.
    var comeBack by remember { mutableIntStateOf(0) }
    val lifecycleOwner =
        androidx.compose.ui.platform.LocalContext.current
            .findActivity() as? LifecycleOwner
    DisposableEffect(lifecycleOwner, viewModel) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose { }
        var stopped = false
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        stopped = true
                        viewModel.onBackground()
                    }

                    Lifecycle.Event.ON_START -> {
                        if (stopped) {
                            stopped = false
                            comeBack++
                            viewModel.onForeground()
                        }
                    }

                    else -> {
                        Unit
                    }
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // One video surface, moved between full screen and the guide's preview window without being recreated.
    val video =
        remember(player) {
            player?.let { p -> movableContentOf { scale: ContentScale, epoch: Int -> VideoSurface(p, scale, epoch) } }
        }
    val picture: @Composable (Boolean, ContentScale) -> Unit = { compact, scale ->
        Box(Modifier.fillMaxSize()) {
            video?.invoke(scale, comeBack)
            if (state.channel?.kind == ChannelKind.WEATHER) {
                WeatherScreen(state.channel, state.weather, state.weatherError, clock, settings.clock24h, compact, Modifier.fillMaxSize())
                return@Box
            }
            state.playing?.takeIf { it.audio && !state.showStatic }?.let {
                MusicScreen(
                    state.channel,
                    it,
                    images,
                    compact,
                    Modifier.fillMaxSize(),
                )
            }
            val breakUntil = state.breakUntilMs
            if (state.showStatic || state.loading) {
                if (breakUntil != null && settings.breakScreens && !state.loading) {
                    BreakCard(state.channel, breakUntil, state.next, clock, Modifier.fillMaxSize())
                } else {
                    TuningSplash(settings.tuningStyle, state.channel, settings.tuningLogo, compact, Modifier.fillMaxSize())
                }
            }
        }
    }

    CompositionLocalProvider(LocalTvTheme provides theme) {
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .focusRequester(focusRequester)
                    .onKeyEvent {
                        handleKey(it, viewModel, state, backState) {
                            // Back closes the search sheet before anything else.
                            if (showSearch) {
                                showSearch = false
                                true
                            } else {
                                false
                            }
                        }
                    }.focusable(),
        ) {
            if (state.showGuide) {
                val favourites by viewModel.favourites.collectAsState()
                val categories =
                    (if (favourites.isNotEmpty()) listOf(FAVOURITES_TAB) else emptyList()) +
                        state.guide.mapNotNull { it.channel.category }.distinct()
                val selected = guideCategory?.takeIf { it in categories }
                RetroGuide(
                    model =
                        GuideModel(
                            rows =
                                when (selected) {
                                    null -> state.guide
                                    FAVOURITES_TAB -> state.guide.filter { it.channel.id in favourites }
                                    else -> state.guide.filter { it.channel.category == selected }
                                },
                            favourites = favourites,
                            onToggleFavourite = viewModel::toggleFavourite,
                            categories = categories,
                            category = selected,
                            current = state.channel,
                            windowStartMs = state.guideWindowStartMs,
                            nowMs = state.nowMs,
                            clock = clock,
                            details = details,
                            settings = settings,
                            images = images,
                            onCategory = { guideCategory = it },
                            onTune = viewModel::tuneTo,
                            onShift = viewModel::shiftGuide,
                            onFocusItem = viewModel::requestDetails,
                            onSettings = { showSettings = true },
                            onExit = viewModel::exit,
                            onSearch = { showSearch = true },
                            onTracks = viewModel::openTrackMenu,
                            serviceName = state.serviceName,
                            sleepLabel = sleepLabel(state.sleepAtMs, state.nowMs),
                            onSleep = viewModel::cycleSleep,
                        ),
                    preview = { picture(true, ContentScale.Fit) },
                )
                if (showSearch) {
                    SearchSheet(state.guide, state.nowMs, onTune = {
                        showSearch = false
                        viewModel.tuneTo(it)
                    })
                }
            } else {
                FullScreen(state, settings, clock, details, images, picture)
            }

            if (state.digits.isNotEmpty()) {
                DigitOverlay(state.digits, state.digitSlots, state.digitError, Modifier.align(Alignment.TopStart).padding(32.dp))
            }
            state.notice?.let { NoticeChip(it, Modifier.align(Alignment.TopEnd).padding(32.dp)) }
            if (state.paused) PausedScreensaver(state.channel)
            if (state.stillWatching) StillWatchingPrompt(state.stillWatchingUntilMs, clock)
            if (state.signedOff) SignedOffCard(state.channel)

            state.error?.let {
                TvText(it, color = Color.White, maxLines = 4, modifier = Modifier.align(Alignment.Center).padding(32.dp))
            }
        }

        val trackMenu by viewModel.trackMenu.collectAsState()
        trackMenu?.let {
            TrackMenuDialog(
                menu = it,
                onAudio = viewModel::chooseAudio,
                onSubtitle = viewModel::chooseSubtitle,
                onDismiss = viewModel::closeTrackMenu,
            )
        }

        if (showSettings) {
            val homeRowStatus by viewModel.homeRowStatus.collectAsState()
            val context = androidx.compose.ui.platform.LocalContext.current
            SettingsDialog(
                settings,
                viewModel::updateSettings,
                onDismiss = { showSettings = false },
                customThemes = customThemes,
                onEditThemes = {
                    showSettings = false
                    showThemeEditor = true
                },
                homeRowStatus = homeRowStatus,
                onHomeRow = { viewModel.homeRowAction(context.findActivity()) },
            )
        }
        if (showThemeEditor) {
            ThemeEditorDialog(
                themes = customThemes,
                currentBase = settings.theme,
                nextId = viewModel::nextThemeId,
                onSave = viewModel::saveTheme,
                onDelete = viewModel::deleteTheme,
                onUse = { id -> viewModel.updateSettings { it.copy(customTheme = id) } },
                onDismiss = { showThemeEditor = false },
            )
        }
    }

    LaunchedEffect(state.showGuide, showSettings, showThemeEditor) {
        if (!state.showGuide && !showSettings && !showThemeEditor) runCatching { focusRequester.requestFocus() }
        if (!state.showGuide) showSearch = false
    }
}

@Composable
private fun FullScreen(
    state: CableTvUiState,
    settings: TvModeSettings,
    clock: androidx.compose.runtime.State<Long>,
    details: androidx.compose.runtime.State<Map<String, com.github.damontecres.wholphin.tvmode.core.ItemDetails>>,
    images: ImageUrls,
    picture: @Composable (Boolean, ContentScale) -> Unit,
) {
    when (settings.displayMode) {
        DisplayMode.ORIGINAL -> picture(false, ContentScale.Fit)
        DisplayMode.CROP_4_3 -> FourThreeFrame(bezel = false) { picture(false, ContentScale.Crop) }
        DisplayMode.LETTERBOX_4_3 -> FourThreeFrame(bezel = false) { picture(false, ContentScale.Fit) }
        DisplayMode.BEZEL -> FourThreeFrame(bezel = true) { picture(false, ContentScale.Crop) }
    }
    CrtOverlay(settings.scanlines, settings.vignette && settings.displayMode != DisplayMode.BEZEL)

    val playing = !state.showStatic && !state.loading
    state.playing?.takeIf { it.trailer && playing && !state.showBanner }?.let { TrailerPanel(it, state.trailerTarget, settings.clock24h) }
    if (playing) {
        Watermark(state.channel, settings.watermark, settings.watermarkCorner, settings.watermarkOpacity, clock, settings.watermarkSize)
        if (settings.featurePresentation) FeaturePresentationCard(state.programStart, clock)
        if (settings.ratingBug) RatingBug(state.programStart, clock)
        if (settings.upNextCard && !state.showBanner) UpNextCard(state.now, state.next, clock, settings.clock24h)
    }
    if (state.showBanner) {
        val data =
            OverlayData(
                channel = state.channel,
                now = state.now,
                next = state.next,
                upcoming = state.upcoming,
                details = details,
                nowMs = state.nowMs,
                clock = clock,
                clock24h = settings.clock24h,
                showMediaInfo = settings.mediaInfo,
                images = images,
            )
        when (settings.overlayStyle) {
            OverlayStyle.CLASSIC -> ClassicOverlay(data)
            OverlayStyle.LINEUP -> LineupOverlay(data)
            OverlayStyle.SATELLITE -> SatelliteOverlay(data)
        }
    }
}

private fun sleepLabel(
    sleepAtMs: Long?,
    nowMs: Long,
): String = sleepAtMs?.let { "SLEEP ${((it - nowMs) / 60_000).coerceAtLeast(1)}m" } ?: "SLEEP OFF"

@Composable
private fun VideoSurface(
    player: Player,
    scale: ContentScale,
    epoch: Int,
) {
    // Letterbox or pillarbox to the video's own aspect ratio (pixel aspect included) instead of stretching.
    val presentation = rememberPresentationState(player)
    // The captions on screen follow what the player says it is showing now, and are pushed straight to the caption view
    // rather than through the view's Compose update block: that block stops running once the video has been moved
    // between full screen and the guide's preview window, which left the last line frozen on screen (across every
    // channel) until TV mode was closed. Every event that can end a caption re-reads the player, and a once-a-second
    // pass puts the right captions on the view whatever happened to it.
    val captions = remember(player) { CaptionView() }
    DisposableEffect(player) {
        val listener =
            object : Player.Listener {
                private fun refresh() = captions.show(visibleCues(player))

                override fun onCues(cueGroup: CueGroup) = refresh()

                override fun onTracksChanged(tracks: Tracks) = refresh()

                override fun onMediaItemTransition(
                    mediaItem: MediaItem?,
                    reason: Int,
                ) = refresh()

                override fun onTimelineChanged(
                    timeline: Timeline,
                    reason: Int,
                ) = refresh()

                override fun onPlaybackStateChanged(playbackState: Int) = refresh()

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) = refresh()
            }
        player.addListener(listener)
        captions.show(visibleCues(player))
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player, epoch) {
        while (true) {
            // Redrawing repaints the view, so only do it while there is something on it to repair; with no captions
            // this is a reference comparison.
            val now = visibleCues(player)
            if (now.isEmpty()) captions.show(now) else captions.redraw(now)
            delay(CAPTION_CHECK_MS)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.resizeWithContentScale(scale, presentation.videoSizeDp)) {
            // Rebuilt each time the app comes back (see comeBack), so a surface or caption view from before it left is
            // never reused.
            key(epoch) {
                PlayerSurface(
                    player = player,
                    surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                    modifier = Modifier.fillMaxSize(),
                )
                // Subtitles over the picture, in the viewer's caption style (Android accessibility settings).
                AndroidView(
                    factory = { context ->
                        SubtitleView(context)
                            .apply {
                                setUserDefaultStyle()
                                setUserDefaultTextSize()
                            }.also { captions.attach(it, visibleCues(player)) }
                    },
                    update = { captions.show(visibleCues(player)) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private const val CAPTION_CHECK_MS = 1_000L

/** Puts captions on a [SubtitleView] directly, remembering what it was last given. */
private class CaptionView {
    private var view: SubtitleView? = null
    private var shown: List<Cue>? = null

    /** Starts using [view], showing [cues] on it. */
    fun attach(
        view: SubtitleView,
        cues: List<Cue>,
    ) {
        this.view = view
        shown = null
        show(cues)
    }

    /** Shows [cues] unless the view already has them. */
    fun show(cues: List<Cue>) {
        val view = view ?: return
        if (cues !== shown) {
            view.setCues(cues)
            shown = cues
        }
    }

    /** Shows [cues] again whatever the view has, repairing a view that lost them. */
    fun redraw(cues: List<Cue>) {
        view?.setCues(cues)
        shown = cues
    }
}

/** The captions the player is showing now: none when no subtitle track is selected, whatever was last announced. */
private fun visibleCues(player: Player): List<Cue> =
    if (player.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }) {
        player.currentCues.cues
    } else {
        emptyList()
    }

/** Tells a short Back press from a long one. */
private class BackPress {
    var longPressHandled = false
}

private fun handleKey(
    event: KeyEvent,
    viewModel: CableTvViewModel,
    state: CableTvUiState,
    back: BackPress,
    closeOverlay: () -> Boolean,
): Boolean {
    if (event.type == KeyEventType.KeyDown) viewModel.noteInput()
    // A signed-off TV wakes on any key (noteInput re-tunes); swallow the press.
    if (state.signedOff || state.stillWatching) return true
    if (state.paused) {
        if (event.type == KeyEventType.KeyUp) viewModel.togglePause()
        return true
    }
    if (event.key == Key.Back) {
        when (event.type) {
            KeyEventType.KeyDown -> {
                if (event.nativeKeyEvent.repeatCount > 0 && !back.longPressHandled && !state.showGuide) {
                    back.longPressHandled = true
                    viewModel.lastChannel()
                }
            }

            KeyEventType.KeyUp -> {
                if (back.longPressHandled) {
                    back.longPressHandled = false
                } else if (!closeOverlay()) {
                    viewModel.back()
                }
            }
        }
        return true
    }
    if (event.type != KeyEventType.KeyDown) return false
    // With the guide open, let focus move through it; only the guide keys are ours.
    if (state.showGuide) {
        return when (event.key) {
            Key.Guide, Key.Menu -> {
                viewModel.toggleGuide()
                true
            }

            else -> {
                false
            }
        }
    }
    digitOf(event.key)?.let {
        viewModel.digit(it)
        return true
    }
    return when (event.key) {
        Key.DirectionUp, Key.ChannelUp, Key.PageUp -> {
            viewModel.channelUp()
            true
        }

        Key.DirectionDown, Key.ChannelDown, Key.PageDown -> {
            viewModel.channelDown()
            true
        }

        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
            // On a trailer whose show is on now, OK tunes there.
            if (state.playing?.trailer == true &&
                state.trailerTarget?.airingNow == true
            ) {
                viewModel.tuneToTrailerTarget()
            } else {
                viewModel.toggleGuide()
            }
            true
        }

        Key.Guide, Key.Menu -> {
            viewModel.toggleGuide()
            true
        }

        Key.Info, Key.DirectionLeft, Key.DirectionRight -> {
            viewModel.showInfo()
            true
        }

        Key.MediaPlayPause, Key.MediaPause -> {
            viewModel.togglePause()
            true
        }

        Key.Captions, Key.C -> {
            viewModel.toggleSubtitles()
            true
        }

        // The audio-track key, or A: pick the audio and subtitle tracks.
        Key.MediaAudioTrack, Key.A -> {
            viewModel.openTrackMenu()
            true
        }

        // * (or yellow) marks the channel as a favourite; # (or blue) limits up/down to favourites.
        Key.NumPadMultiply, StarKey, Key.ProgramYellow -> {
            viewModel.toggleFavourite()
            true
        }

        Key.Pound, Key.ProgramBlue -> {
            viewModel.toggleFavouritesOnly()
            true
        }

        Key.LastChannel -> {
            viewModel.lastChannel()
            true
        }

        else -> {
            false
        }
    }
}

private fun digitOf(key: Key): Int? =
    when (key) {
        Key.Zero, Key.NumPad0 -> 0
        Key.One, Key.NumPad1 -> 1
        Key.Two, Key.NumPad2 -> 2
        Key.Three, Key.NumPad3 -> 3
        Key.Four, Key.NumPad4 -> 4
        Key.Five, Key.NumPad5 -> 5
        Key.Six, Key.NumPad6 -> 6
        Key.Seven, Key.NumPad7 -> 7
        Key.Eight, Key.NumPad8 -> 8
        Key.Nine, Key.NumPad9 -> 9
        else -> null
    }

/** A short message in the corner, such as "Subtitles on". */
@Composable
private fun NoticeChip(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .background(Color(0xCC000000), RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text, color = Color.White, fontSize = 18.sp)
    }
}

/** The Activity behind a Compose context, for system prompts that need one. */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var context = this
    while (context is android.content.ContextWrapper) {
        if (context is android.app.Activity) return context
        context = context.baseContext
    }
    return null
}
