package nl.julian.aerial.wallpaper

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import nl.julian.aerial.data.Immich
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nl.julian.aerial.data.FavouriteMode
import nl.julian.aerial.data.LauncherConfig
import nl.julian.aerial.data.OwnMedia
import nl.julian.aerial.data.PictureBlur
import nl.julian.aerial.data.SunDay
import nl.julian.aerial.data.VideoQuality
import nl.julian.aerial.data.aerialTimes
import nl.julian.aerial.data.sunPhase
import java.time.LocalTime
import nl.julian.aerial.theme.FluidEasing
import nl.julian.aerial.theme.seedsSimilar
import nl.julian.aerial.ui.AmbientBackdrop
import nl.julian.aerial.ui.Snow
import nl.julian.aerial.ui.SnowOnPhoto
import nl.julian.aerial.ui.snowing

/** No frame and nothing downloaded within this window = a dead stream; skip it. */
private const val STALL_MS = 8_000L
/** A clip still downloading gets this many of those before it's skipped too. */
private const val STALL_TRIES = 8
/** When, after a clip's first frame, the picture is sampled for the UI colours. */
private const val SAMPLE_DELAY_MS = 1_500L
/** This long before a clip ends, the next one starts downloading. */
private const val PREFETCH_MS = 60_000L
/** The still kept for the next start: soft enough at this size, and quick to load. */
private const val STILL_W = 960
private const val STILL_H = 540
/** How often a new random batch of Immich photos is fetched. */
private const val IMMICH_REFRESH_MS = 3_600_000L
/** How often frosted glass takes a new frame of the picture. */
private const val FROST_EVERY_MS = 8_000L

/**
 * Apple TV-style aerial video behind the home screen: muted, aspect-filled,
 * one clip after another, each faded up from the ambient backdrop once its
 * first frame is on screen.
 *
 * Player lifecycle, SurfaceView choice and fade approach adapted from
 * couchy-launcher's VideoWallpaper (GPL-3.0, see NOTICE).
 */
@OptIn(UnstableApi::class)
@Composable
fun AerialBackground(
    modifier: Modifier = Modifier,
    /** Scenery, day and night, favourites, skips, quality and your own media come from here. */
    config: LauncherConfig,
    /** Sunrise and sunset from the weather, for "follow the sun"; empty until it loads (the clock guesses). */
    sun: List<SunDay> = emptyList(),
    /** Called with a new theme seed colour whenever the picture's palette shifts. */
    onSeed: (Int) -> Unit = {},
    /** Called when a clip starts, e.g. to caption it. */
    onClip: (Aerial) -> Unit = {},
    /** With frosted glass: a tiny copy of the picture every few seconds, to draw blurred behind the panels. */
    onFrame: (ImageBitmap?) -> Unit = {},
    /** The screensaver: nothing on the picture to read, so it isn't blurred. */
    sharp: Boolean = false,
    /** For a TV with little memory: a still until [atRest], then the video, which holds its picture while the remote is used. */
    light: Boolean = false,
    /** Whether the remote hasn't been touched for a moment. Only read in light mode. */
    atRest: () -> Boolean = { true },
    /** Whether a new clip may be downloaded while there are enough on disk: not while someone uses the TV. */
    mayDownload: Boolean = true,
) {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    // Null while a chosen "Auto" is worked out, in the background.
    val best by produceState(config.videoQuality.takeIf { it != VideoQuality.Auto }, config.videoQuality) {
        value = withContext(Dispatchers.Default) { AerialMedia.resolve(context, config.videoQuality) }
    }
    // Colour and blur for the video; turned off for good if this TV's GPU can't run them.
    var effectsFailed by remember { mutableStateOf(false) }
    val effects = remember(config.pictureColour, config.pictureBlur, effectsFailed) {
        if (effectsFailed) emptyList() else videoEffects(config.pictureColour, config.pictureBlur)
    }
    val shownEffects = if (sharp && effects.isNotEmpty()) videoEffects(config.pictureColour, PictureBlur.Off) else effects
    val stream = best?.let { if (effects.isEmpty()) it else streamWithEffects(it, config.pictureBlur) }
    val own = config.ownMedia
    val immich = config.immich
    val local by produceState(emptyList<Aerial>(), own, config.links, immich) {
        if (own == OwnMedia.Off) {
            value = emptyList()
            return@produceState
        }
        while (true) {
            value = withContext(Dispatchers.IO) {
                // Links ending in "/" are web folders: their files join your own media.
                LocalMedia.load(context) + config.links.filter { it.endsWith("/") }.flatMap(LocalMedia::folder) +
                    immich?.let(Immich::photos).orEmpty()
            }
            // Immich hands out a random batch: a new one every hour, so the photos don't repeat all day.
            if (immich == null) break
            delay(IMMICH_REFRESH_MS)
        }
    }

    val kind = config.scenery.kind
    // Checked every minute, so the clips change with the light, not only when the weather refreshes.
    val phase by produceState(sunPhase(System.currentTimeMillis(), sun, LocalTime.now().hour), sun) {
        while (true) {
            value = sunPhase(System.currentTimeMillis(), sun, LocalTime.now().hour)
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val times = config.aerialTimes(phase)
    val skipped = config.skipped
    val favourites = if (config.favouriteMode == FavouriteMode.Normal) emptySet() else config.favourites
    val onlyFavourites = config.favouriteMode == FavouriteMode.Only
    val clips by produceState(Aerials.cache) { value = withContext(Dispatchers.IO) { Aerials.load(context) } }
    val queue = remember(clips, kind, times, skipped, favourites, onlyFavourites, local, config.links) {
        val all = (clips ?: return@remember null).filter { it.uri !in skipped }
        val picked = all.filter { kind == null || it.kind == kind }
        // The first set of tags this scenery has clips for (untagged clips, underwater ones, fit any time).
        val tags = times?.firstOrNull { set -> picked.any { it.time in set } }
        val timed = picked.filter { times == null || it.time.isEmpty() || tags != null && it.time in tags }
        // A scenery with no clips falls back to everything.
        val aerials = timed.ifEmpty { picked }.ifEmpty { all }
        // Links (videos, streams, photos on the web) count as your own media too.
        val mine = (local + config.links.filterNot { it.endsWith("/") }.map(LocalMedia::link)).filter { it.uri !in skipped }
        val pool = when (own) {
            OwnMedia.Off -> aerials
            OwnMedia.Mix -> aerials + mine
            OwnMedia.Only -> mine.ifEmpty { aerials }
        }
        val liked = pool.filter { it.uri in favourites }
        AerialQueue(if (onlyFavourites) liked.ifEmpty { pool } else pool + liked)
    }
    val photoMs = config.photoSeconds * 1000L
    var current by remember { mutableStateOf<Aerial?>(null) }
    LaunchedEffect(queue, stream) {
        if (queue == null || stream == null) return@LaunchedEffect
        // Begin with a clip that's already on disk: instant, and works offline.
        withContext(Dispatchers.IO) {
            val room = AerialMedia.room(context)
            queue.preferFirst { it.fits(stream, room) }
            queue.preferFirst { AerialMedia.isFullyCached(context, it.stream(stream)) }
        }
        // Keep the clip on screen if it still belongs (e.g. it was just made a favourite).
        if (current == null || !queue.contains(current!!)) current = queue.next()
    }

    // Callbacks and effects that outlive a scenery change must use the
    // current queue, not the one that existed when they were created.
    val liveQueue by rememberUpdatedState(queue)
    // Counted, as the next clip can be the same one: a single favourite plays again.
    var plays by remember { mutableIntStateOf(0) }
    /** Clips in a row that gave no picture. */
    var failures by remember { mutableIntStateOf(0) }
    fun advance(failed: Boolean = false) {
        if (failed) failures++
        current = liveQueue?.next()
        plays++
    }

    val reveal = remember { Animatable(0f) }
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var firstFrameGen by remember { mutableIntStateOf(0) }

    // The home screen first: setting up the player holds the main thread, so it waits until that's drawn.
    var drawn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        repeat(3) { withFrameNanos { } }
        drawn = true
    }

    val download by rememberUpdatedState(mayDownload)
    val mayPlay by rememberUpdatedState { !light || atRest() }
    /** Makes or releases the player for how things are now; set by the effect below. */
    val refresh = remember { arrayOf({}) }

    // The hardware decoder is held only while the launcher is visible.
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    // A new player when the effects change: Media3 sets them up once, before the first clip.
    DisposableEffect(lifecycleOwner, effects, drawn, light) {
        if (!drawn) return@DisposableEffect onDispose { }
        fun build(): ExoPlayer = ExoPlayer.Builder(context)
            .setRenderersFactory(DefaultRenderersFactory(context).setEnableDecoderFallback(true))
            .setMediaSourceFactory(DefaultMediaSourceFactory(AerialMedia.dataSourceFactory(context)))
            // A muted wallpaper never seeks; the default 50 s buffer just pins RAM.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .run { if (light) setBufferDurationsMs(5_000, 8_000, 1_500, 3_000) else setBufferDurationsMs(10_000, 15_000, 2_500, 5_000) }
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            // Media3 holds a wake lock during playback by default. A wallpaper
            // has no use for it, and it may keep a TV from going to standby.
            .setWakeMode(C.WAKE_MODE_NONE)
            // Both hold up the main thread, so the whole home screen, when the TV is slow to let go of its decoder.
            .setReleaseTimeoutMs(300)
            .setDetachSurfaceTimeoutMs(500)
            .build().apply {
                volume = 0f
                // Muted anyway: don't decode or play out the audio at all, which
                // saves the TV's CPU and keeps an idle audio stream from looking like playback.
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                repeatMode = Player.REPEAT_MODE_OFF
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                if (effects.isNotEmpty()) setVideoEffects(effects)
                playWhenReady = true
            }

        // Held while started and the screen is on. Some TVs (Philips) keep the
        // launcher started in standby: the player then failed clip after clip
        // without a network, and woke up with a lost decoder and a black picture.
        val power = context.getSystemService(PowerManager::class.java)
        // Forgotten first: an error while it's released says nothing about the clip.
        fun release() {
            val old = player
            player = null
            old?.release()
        }
        fun update() {
            val want = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && power?.isInteractive != false
            if (want && player == null && mayPlay()) player = build()
            if (!want) release()
        }
        refresh[0] = ::update
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_STOP) update()
        }
        val screen = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = update()
        }
        update()
        lifecycleOwner.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(
            context, screen,
            IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            context.unregisterReceiver(screen)
            refresh[0] = {}
            release()
        }
    }

    // Light mode: paused while the remote is used, so the picture stays and the decoder rests.
    LaunchedEffect(player, light) {
        snapshotFlow { mayPlay() }.collect { play ->
            refresh[0]()
            player?.playWhenReady = play
        }
    }

    // On the running player, so the clip plays on when the blur comes and goes.
    LaunchedEffect(player, sharp) { if (effects.isNotEmpty()) player?.setVideoEffects(shownEffects) }

    val blurred = effects.isNotEmpty() && !sharp && config.pictureBlur != PictureBlur.Off
    LaunchedEffect(surfaceView, blurred) {
        val holder = surfaceView?.holder ?: return@LaunchedEffect
        if (blurred) holder.setFixedSize(BLURRED_WIDTH, BLURRED_HEIGHT) else holder.setSizeFromLayout()
    }

    // Released player → snap the cover back so the return shows the backdrop, not black.
    LaunchedEffect(player == null) { if (player == null) reveal.snapTo(0f) }

    DisposableEffect(player) {
        val p = player ?: return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { firstFrameGen++ }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.forEach { g ->
                    val f = g.getTrackFormat(0)
                    Log.i("Aerial", "video ${f.sampleMimeType} ${f.codecs} ${f.width}x${f.height}")
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) advance()
            }
            override fun onPlayerError(error: PlaybackException) {
                if (player !== p) return
                Log.w("Aerial", "play error ${error.errorCodeName}: ${current?.uri}")
                if (error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED
                ) effectsFailed = true
                advance(failed = true)
            }
        }
        p.addListener(listener)
        onDispose { p.removeListener(listener) }
    }

    var photo by remember { mutableStateOf<Aerial?>(null) }
    LaunchedEffect(player, current, stream, plays) {
        val p = player ?: return@LaunchedEffect
        val clip = current ?: return@LaunchedEffect
        if (stream == null) return@LaunchedEffect
        // Fade the old clip down to the backdrop before swapping.
        if (reveal.value > 0f) reveal.animateTo(0f, tween(600, easing = FluidEasing))
        // Without a network clip after clip fails at once: slow down, instead of keeping the TV busy.
        if (failures > 1) delay(((failures - 1) * 2_000L).coerceAtMost(30_000L))
        val genBefore = firstFrameGen
        Log.i("Aerial", "play ${clip.title}: ${clip.stream(stream)}")
        onClip(clip)
        if (clip.photo) {
            // The photo layer below draws it and bumps firstFrameGen once loaded.
            p.stop()
            p.clearMediaItems()
            photo = clip
            delay(photoMs)
            advance()
            return@LaunchedEffect
        }
        photo = null
        val item = MediaItem.fromUri(clip.stream(stream))
        // Your own videos play straight from storage, so they don't push the aerials out of the cache.
        if (clip.local) p.setMediaSource(DefaultMediaSourceFactory(DefaultDataSource.Factory(context).setTransferListener(AerialMedia.counter)).createMediaSource(item))
        else {
            // A clip that's too big to keep would only push the others off the disk.
            val save = withContext(Dispatchers.IO) { clip.fits(stream, AerialMedia.room(context)) }
            p.setMediaSource(DefaultMediaSourceFactory(AerialMedia.dataSourceFactory(context, save)).createMediaSource(item))
        }
        p.prepare()
        // On a slow connection a clip can take longer. Skipping it then made things
        // worse: a new clip, download and decoder every few seconds, and never a picture.
        for (i in 1..STALL_TRIES) {
            val before = AerialMedia.downloaded.get()
            delay(STALL_MS)
            if (firstFrameGen != genBefore || AerialMedia.downloaded.get() == before) break
        }
        val resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        if (firstFrameGen == genBefore && resumed) {
            Log.w("Aerial", "no frame, skipping: ${clip.uri}")
            advance(failed = true)
        }
    }

    // Near a clip's end, choose the next one, mostly from disk, and fetch its start, so it follows without a wait.
    LaunchedEffect(player, current, stream, plays) {
        val p = player ?: return@LaunchedEffect
        val clip = current
        if (stream == null || clip == null) return@LaunchedEffect
        // The duration is negative until it's known.
        while (!clip.photo && (p.duration <= 0 || p.duration - p.currentPosition > PREFETCH_MS)) delay(5_000)
        val queued = liveQueue ?: return@LaunchedEffect
        val onDisk = withContext(Dispatchers.IO) {
            val room = AerialMedia.room(context)
            // Clips too big to keep wait until the others have played.
            queued.preferFirst { it.fits(stream, room) }
            if (download && AerialMedia.newClipDue(context)) emptySet()
            else queued.streamed.filterTo(mutableSetOf()) { AerialMedia.isFullyCached(context, it.stream(stream)) }
        }
        queued.replay(onDisk)
        val next = queued.peek()
        if (clip.photo) return@LaunchedEffect
        if (!next.photo && !next.local) AerialMedia.prefetch(context, next.stream(stream))
    }

    // First frame is up: slow fade in.
    LaunchedEffect(firstFrameGen) {
        if (firstFrameGen == 0) return@LaunchedEffect
        failures = 0
        reveal.animateTo(1f, tween(1400, easing = FluidEasing))
        if (!light) LastLook.clearStill()
    }

    // Sample the picture once per clip (a re-theme recolours the whole UI,
    // which is too much work to repeat every few seconds on a TV chip).
    // Skip palette shifts too small to notice.
    var lastSeed by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(firstFrameGen) {
        if (firstFrameGen == 0) return@LaunchedEffect
        delay(SAMPLE_DELAY_MS) // well into the fade-in, so the frame is the new clip
        if (photo != null) return@LaunchedEffect // the video surface is empty under a photo
        val view = surfaceView ?: return@LaunchedEffect
        FrameSampler.seed(view)?.let { seed ->
            val before = lastSeed ?: LastLook.seed
            if (before == null || !seedsSimilar(before, seed)) {
                lastSeed = seed
                onSeed(seed)
                withContext(Dispatchers.IO) { LastLook.saveSeed(context, seed) }
            }
        }
        // For the next cold start. Not of your own videos: guests would see it.
        val still = if (current?.local == false) FrameSampler.grab(view, STILL_W, STILL_H) else null
        if (light) LastLook.show(still)
        withContext(Dispatchers.IO) { LastLook.saveStill(context, still) }
    }

    val sampleWidth = config.glass.sampleWidth
    LaunchedEffect(sampleWidth, surfaceView) {
        onFrame(null)
        val view = surfaceView ?: return@LaunchedEffect
        if (sampleWidth == 0) return@LaunchedEffect
        // The first frame soon, then a new one now and then: each fades in over
        // the last (see Frost), and a fade redraws the panels while it runs.
        var wait = 1_000L
        while (true) {
            delay(wait)
            if (photo == null && reveal.value > 0.5f) {
                FrameSampler.frost(view, sampleWidth)?.let {
                    onFrame(it.asImageBitmap())
                    wait = FROST_EVERY_MS
                }
            }
        }
    }

    // SurfaceView, not TextureView: SurfaceFlinger composites it off the UI
    // thread, so the video never stutters while focus animations run. It can't
    // alpha-blend, so the fade is the backdrop drawn on top with falling alpha.
    Box(modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { SurfaceView(it).also { v -> surfaceView = v } },
            update = { view -> player?.setVideoSurfaceView(view) },
        )
        // Before the layers below: its surface cuts through whatever is drawn before it.
        val snowing = config.snowing()
        if (snowing && photo == null) Snow()
        photo?.let { shown ->
            // A slow push-in, so a still doesn't look frozen.
            val zoom = remember(shown) { Animatable(1f) }
            if (!light) LaunchedEffect(shown) { zoom.animateTo(1.08f, tween(photoMs.toInt() + 1_000, easing = LinearEasing)) }
            // Immich photos need the API key, sent as a header so it stays out of the URI (and out of backups).
            val model = if (immich != null && Immich.owns(immich, shown.uri)) {
                ImageRequest.Builder(context).data(shown.uri)
                    .httpHeaders(NetworkHeaders.Builder().set(Immich.KEY_HEADER, immich.apiKey).build())
                    .build()
            } else shown.uri
            AsyncImage(
                model, contentDescription = null, contentScale = ContentScale.Crop,
                onSuccess = { firstFrameGen++ },
                onError = { advance(failed = true) },
                colorFilter = photoColourFilter(config.pictureColour),
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }
                    .blur(photoBlurDp(if (sharp) PictureBlur.Off else config.pictureBlur).dp),
            )
        }
        if (snowing && photo != null) SnowOnPhoto()
        // Gone entirely once the clip is fully up, not just transparent: a
        // full-screen layer costs fill rate on every frame, seen or not.
        val covered by remember { derivedStateOf { reveal.value >= 1f } }
        if (!covered) AmbientBackdrop { 1f - reveal.value }
        // Brightness: a black layer, which works on any TV and on HDR.
        if (config.pictureBrightness < 100) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - config.pictureBrightness / 100f)))
        }
    }
}
