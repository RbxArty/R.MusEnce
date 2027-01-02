package ru.rbarty.ymusence.media

import ru.rbarty.ymusence.ui.AccentText
import ru.rbarty.ymusence.ui.Deep
import ru.rbarty.ymusence.ui.Foreground
import ru.rbarty.ymusence.ui.Glass
import ru.rbarty.ymusence.ui.Muted
import ru.rbarty.ymusence.ui.standardThemeOutline
import ru.rbarty.ymusence.ui.surfaceGradient
import ru.rbarty.ymusence.ui.LocalPlayerVisualizerEnabled

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.lang.ref.WeakReference

internal data class PersonalLibraryPlaybackState(
    val track: PersonalLibraryTrack,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val repeatMode: Int = 0,
    val shuffle: Boolean = false,
    val audioSessionId: Int = 0
)

internal class PersonalLibraryPlaybackController(context: Context) {
    init {
        activeController = WeakReference(this)
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: PersonalPcmPlayer? = null
    private var prepared = false
    private var progressJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null
    private var publishedMetadataKey: String? = null
    private var publishedArtwork: Bitmap? = null
    private var publishedArtworkUrl: String? = null
    private var repeatMode = 0
    private var shuffle = false
    private val mediaSession = MediaSession(appContext, "R.MusEnce.PersonalLibrary").apply {
        setFlags(
            MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
        )
        setSessionActivity(
            PendingIntent.getActivity(
                appContext,
                1001,
                Intent(appContext, ru.rbarty.ymusence.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = resume()
            override fun onPause() = pause()
            override fun onStop() = stop()
            override fun onSeekTo(pos: Long) = seekTo(pos)
            override fun onSkipToNext() = nextTrack()
            override fun onSkipToPrevious() = previousTrack()
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    }
    private val _state = MutableStateFlow<PersonalLibraryPlaybackState?>(null)
    val state: StateFlow<PersonalLibraryPlaybackState?> = _state.asStateFlow()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> stop()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> pause()
        }
    }

    fun play(track: PersonalLibraryTrack): Boolean {
        // Validate the target before stopping the current track. A stale library
        // row must not leave the UI showing a player that has already been torn down.
        val localFile = track.localFileName.takeIf { it.isNotBlank() }?.let {
            File(File(appContext.filesDir, "personal_media_library"), it)
        }
        val streamUrl = track.streamUrl?.takeIf { it.startsWith("https://api.audius.co/v1/tracks/") }
        require(streamUrl != null || (localFile?.isFile == true && localFile.length() > 0L)) {
            appContext.getString(ru.rbarty.ymusence.R.string.playback_file_unavailable)
        }
        stopInternal()
        if (!requestFocus()) {
            stop()
            return false
        }
        // Audio focus asks well-behaved players to yield. Explicitly pause any
        // remaining active music sessions as a fallback for players that ignore it.
        MusicSessionListener.pauseExternalSessionsForBuiltInPlayback()
        mediaSession.isActive = true
        // Promote playback to a foreground media service while the user is still
        // in the app; async preparation may finish after the Activity is backgrounded.
        PersonalLibraryMediaNotificationService.start(appContext, mediaSession.sessionToken)
        val next = PersonalPcmPlayer(appContext)
        player = next
        prepared = false
        _state.value = PersonalLibraryPlaybackState(track, false, 0L, 0L, repeatMode, shuffle, next.audioSessionId)
        next.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        next.setOnPreparedListener { media ->
            if (player !== media) return@setOnPreparedListener
            prepared = true
            if (runCatching { media.start() }.isFailure) {
                stop()
                return@setOnPreparedListener
            }
            val durationMs = media.duration.toLong().coerceAtLeast(0L)
            _state.value = PersonalLibraryPlaybackState(track, true, 0L, durationMs, repeatMode, shuffle, media.audioSessionId)
            publishMediaSession(track, isPlaying = true, positionMs = 0L, durationMs = durationMs)
            startProgressUpdates()
        }
        next.setOnCompletionListener { media ->
            // A late callback from a released/replaced MediaPlayer must not skip
            // the newly selected track or mutate its queue state.
            if (player !== media) return@setOnCompletionListener
            progressJob?.cancel()
            val completed = _state.value?.track ?: track
            // Completion is a queue transition, not a stopped-player state.
            if (repeatMode == 2) {
                if (runCatching { play(completed) }.getOrDefault(false).not()) stop()
            } else {
                val tracks = PersonalMediaLibraryStore.load(appContext)
                val shuffledId = if (shuffle) {
                    tracks.filterNot { it.id == completed.id }.randomOrNull()?.id
                } else null
                val nextId = selectNextTrackAfterCompletion(
                    trackIds = tracks.map { it.id },
                    completedTrackId = completed.id,
                    shuffle = shuffle,
                    repeatAll = repeatMode == 1,
                    shuffledTrackId = shuffledId
                )
                val nextTrack = nextId?.let { id -> tracks.firstOrNull { it.id == id } }
                if (nextTrack == null || !runCatching { play(nextTrack) }.getOrDefault(false)) stop()
            }
        }
        next.setOnErrorListener { media, _, _ ->
            if (player === media) stop()
            true
        }
        try {
            if (streamUrl != null) {
                next.setDataSource(streamUrl)
            } else {
                next.setDataSource(requireNotNull(localFile).absolutePath)
            }
            next.prepareAsync()
            return true
        } catch (error: Exception) {
            stop()
            throw error
        }
    }

    fun nextTrack() = skipTrack(-1)

    fun previousTrack() {
        val position = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: _state.value?.positionMs ?: 0L
        if (position >= 5000L) seekTo(0L) else skipTrack(1)
    }

    private fun skipTrack(offset: Int) {
        val current = _state.value ?: return
        val tracks = PersonalMediaLibraryStore.load(appContext)
        val index = tracks.indexOfFirst { it.id == current.track.id }
        if (index < 0 || tracks.isEmpty()) return
        val target = if (shuffle) {
            tracks.filterNot { it.id == current.track.id }.randomOrNull()
                ?: if (repeatMode == 1) tracks.firstOrNull { it.id == current.track.id } else null
        } else {
            tracks.getOrNull(index + offset)
                ?: if (repeatMode == 1) tracks.getOrNull(Math.floorMod(index + offset, tracks.size)) else null
        }
        target?.let { selected -> runCatching { play(selected) } }
    }

    private fun publishModeState() {
        _state.value = _state.value?.copy(repeatMode = repeatMode, shuffle = shuffle)
    }

    fun cycleRepeatMode() {
        repeatMode = (repeatMode + 1) % 3 // off -> repeat all -> repeat one -> off
        publishModeState()
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        publishModeState()
    }

    fun toggle() {
        val media = player ?: return
        if (!prepared) return
        if (media.isPlaying) pause() else resume()
    }

    private fun resume() {
        val current = _state.value ?: return
        val media = player ?: return
        if (!prepared || runCatching { media.isPlaying }.getOrDefault(false)) return
        if (!requestFocus()) return
        if (runCatching { media.start() }.isFailure) {
            stop()
            return
        }
        _state.value = current.copy(isPlaying = true)
        publishMediaSession(current.track, true, current.positionMs, current.durationMs)
        startProgressUpdates()
    }

    fun seekTo(positionMs: Long) {
        val media = player ?: return
        if (!prepared) return
        val duration = media.duration.toLong().coerceAtLeast(0L)
        if (duration <= 0L) return
        val target = positionMs.coerceIn(0L, duration)
        media.seekTo(target.toInt())
        _state.value = _state.value?.copy(positionMs = target)?.also {
            publishMediaSession(it.track, it.isPlaying, target, it.durationMs)
        }
    }

    fun stop() {
        stopInternal()
        _state.value = null
        // Explicitly terminate the Android MediaSession before deactivating it.
        // Otherwise Android may keep its last PAUSED metadata in the session list,
        // allowing the notification listener to republish the previous track.
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(0L)
                .setState(PlaybackState.STATE_STOPPED, 0L, 0f)
                .build()
        )
        mediaSession.setMetadata(null)
        publishedMetadataKey = null
        publishedArtwork = null
        publishedArtworkUrl = null
        mediaSession.isActive = false
        MusicSessionState.publish(null)
    }

    fun release() {
        val currentController = activeController?.get()
        val ownsSharedPlayback = currentController == null || currentController === this
        if (ownsSharedPlayback) {
            // Clear shared state only when this is still the active controller.
            // An external player's activity must survive an idle controller release.
            if (_state.value != null || player != null) stop() else stopInternal()
        } else {
            // A replacement controller already owns the shared notification service.
            // Dispose only this old instance; never stop or clear the replacement's track.
            progressJob?.cancel()
            runCatching { player?.stop() }
            runCatching { player?.release() }
            player = null
            prepared = false
            abandonFocus()
            mediaSession.isActive = false
        }
        mediaSession.release()
        scope.coroutineContext[Job]?.cancel()
        if (activeController?.get() === this) activeController = null
    }

    private fun pause() {
        val media = player ?: return
        if (runCatching { media.isPlaying }.getOrDefault(false)) {
            media.pause()
            progressJob?.cancel()
            _state.value = _state.value?.copy(isPlaying = false, positionMs = media.currentPosition.toLong())?.also {
                publishMediaSession(it.track, false, it.positionMs, it.durationMs)
            }
        }
        abandonFocus()
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val media = player ?: break
                val current = _state.value ?: break
                val position = runCatching { media.currentPosition.toLong() }
                    .getOrDefault(current.positionMs).coerceAtLeast(0L)
                val duration = runCatching { media.duration.toLong() }
                    .getOrDefault(current.durationMs).let { if (it > 0L) it else current.durationMs }
                _state.value = current.copy(positionMs = position, durationMs = duration, audioSessionId = media.audioSessionId)
                publishMediaSession(current.track, current.isPlaying, position, duration)
                delay(500)
            }
        }
    }


    private fun publishMediaSession(track: PersonalLibraryTrack, isPlaying: Boolean, positionMs: Long, durationMs: Long) {
        // MediaSession position is refreshed twice per second. Decode artwork and
        // rebuild metadata only when the actual track metadata changes.
        val metadataKey = listOf(track.id, track.title, track.artist, track.album.orEmpty(), durationMs).joinToString("|")
        if (metadataKey != publishedMetadataKey) {
            val artworkFile = File(File(appContext.filesDir, "personal_media_library"), "${track.id}.jpg")
            publishedArtwork = PersonalMediaLibraryStore.loadArtwork(appContext, track)
            publishedArtworkUrl = TrackArtworkResolver.cachedArtworkUrl(artworkFile)
            val metadata = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, track.id)
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, cleanOptionalTrackMetadata(track.album).orEmpty())
                .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs.coerceAtLeast(0L))
                .apply {
                    publishedArtwork?.let { putBitmap(MediaMetadata.METADATA_KEY_ART, it) }
                    publishedArtworkUrl?.let { putString(MediaMetadata.METADATA_KEY_ART_URI, it) }
                }
                .build()
            mediaSession.setMetadata(metadata)
            publishedMetadataKey = metadataKey
        }
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    positionMs.coerceAtLeast(0L),
                    if (isPlaying) 1f else 0f,
                    android.os.SystemClock.elapsedRealtime()
                )
                .build()
        )
        MusicSessionState.publish(
            MusicTrack(
                title = track.title,
                artist = track.artist,
                album = cleanOptionalTrackMetadata(track.album).orEmpty(),
                packageName = appContext.packageName,
                sourceAppName = appContext.applicationInfo.loadLabel(appContext.packageManager).toString(),
                isPlaying = isPlaying,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                artwork = publishedArtwork,
                artworkUrl = publishedArtworkUrl
            )
        )
    }

    private fun requestFocus(): Boolean {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusListener)
            .setWillPauseWhenDucked(true)
            .build()
        val result = audioManager.requestAudioFocus(request)
        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focusRequest = null
            return false
        }
        focusRequest = request
        return true
    }

    private fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun stopInternal() {
        progressJob?.cancel()
        progressJob = null
        mediaSession.isActive = false
        PersonalLibraryMediaNotificationService.stop(appContext)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        prepared = false
        abandonFocus()
    }

    companion object {
        @Volatile
        private var activeController: WeakReference<PersonalLibraryPlaybackController>? = null

        /** Stop the local player as soon as another app becomes the active music source. */
        fun skipNext() { activeController?.get()?.nextTrack() }
        fun skipPrevious() { activeController?.get()?.previousTrack() }
        fun swipePreviousTrack() { activeController?.get()?.previousTrack() }
        fun swipeNextTrack() { activeController?.get()?.nextTrack() }
        fun cycleRepeatMode() { activeController?.get()?.cycleRepeatMode() }
        fun toggleShuffle() { activeController?.get()?.toggleShuffle() }
        fun isBuiltInPlaybackActive(): Boolean = activeController?.get()?._state?.value?.isPlaying == true

        fun stopForExternalPlayback() {
            activeController?.get()?.let { controller ->
                if (controller._state.value != null || controller.player != null) {
                    controller.stop()
                }
            }
        }
    }
}

@Composable
internal fun PersonalLibraryMiniPlayer(
    state: PersonalLibraryPlaybackState,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val artwork = remember(state.track.id) { PersonalMediaLibraryStore.loadArtwork(context, state.track) }
    val unknownArtist = stringResource(ru.rbarty.ymusence.R.string.library_unknown_artist)
    Row(
        Modifier.fillMaxWidth()
            .dismissOnHorizontalSwipe(onDismiss)
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceGradient(listOf(Glass, Deep, Glass)))
            .border(1.dp, standardThemeOutline(), RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = state.track,
                transitionSpec = {
                    (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(220, easing = FastOutSlowInEasing)))
                        .togetherWith(fadeOut(tween(140, easing = FastOutSlowInEasing)))
                },
                label = "mini_player_artwork"
            ) { track ->
                val trackArtwork = remember(track.id) {
                    PersonalMediaLibraryStore.loadArtwork(context, track)
                }
                if (trackArtwork != null) {
                    Image(trackArtwork.asImageBitmap(), contentDescription = track.title, modifier = Modifier.size(42.dp), contentScale = ContentScale.Crop)
                } else {
                    MusicArtworkPlaceholder(Modifier.size(42.dp))
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AnimatedContent(
                targetState = state.track.title,
                transitionSpec = {
                    fadeIn(tween(180, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(120, easing = FastOutSlowInEasing)))
                },
                label = "mini_player_title"
            ) { title ->
                Text(title, color = Foreground, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 2)
            }
            AnimatedContent(
                targetState = state.track.artist.ifBlank { unknownArtist },
                transitionSpec = {
                    fadeIn(tween(180, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(120, easing = FastOutSlowInEasing)))
                },
                label = "mini_player_artist"
            ) { artist ->
                Text(artist, color = Muted, fontSize = 10.sp, maxLines = 1)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LibraryTransportButton("previous", Foreground) { PersonalLibraryPlaybackController.skipPrevious() }
            LibraryTransportButton(if (state.isPlaying) "pause" else "play", Foreground, onToggle)
            LibraryTransportButton("next", Foreground) { PersonalLibraryPlaybackController.skipNext() }
        }
    }
}

@Composable
internal fun PersonalLibraryFullPlayerScreen(
    state: PersonalLibraryPlaybackState?,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onCollapse: () -> Unit,
    onStop: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state == null) return
    val context = LocalContext.current
    val artwork = remember(state.track.id) { PersonalMediaLibraryStore.loadArtwork(context, state.track) }
    val artworkTint = remember(artwork) { artwork?.let(::dominantArtworkColor) } ?: MaterialTheme.colorScheme.primary
    val waveform = rememberPersonalLibraryWaveform(state.track, state.durationMs)
    val progressFraction = if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    var menuExpanded by remember(state.track.id) { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsFullscreen by remember { mutableStateOf(false) }
    val unknownArtist = stringResource(ru.rbarty.ymusence.R.string.library_unknown_artist)
    val collapseDescription = stringResource(ru.rbarty.ymusence.R.string.ui_player_collapse)
    val artworkScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.94f,
        animationSpec = tween(380, easing = FastOutSlowInEasing),
        label = "player_artwork_pause_zoom"
    )
    BoxWithConstraints(
        modifier.fillMaxSize()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Deep, artworkTint.copy(alpha = .22f), Glass)))
            .border(1.dp, standardThemeOutline(), RoundedCornerShape(26.dp))
            .pointerInput(state.track.id) {
                var dragDistance = 0f
                val threshold = 64.dp.toPx()
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, amount ->
                        dragDistance += amount
                        change.consume()
                    },
                    onDragEnd = {
                        when {
                            dragDistance >= threshold -> PersonalLibraryPlaybackController.swipePreviousTrack()
                            dragDistance <= -threshold -> PersonalLibraryPlaybackController.swipeNextTrack()
                        }
                        dragDistance = 0f
                    },
                    onDragCancel = { dragDistance = 0f }
                )
            }
    ) {
        if (lyricsFullscreen && showLyrics) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f))
                            .clickable(onClick = onCollapse)
                            .semantics { contentDescription = collapseDescription },
                        contentAlignment = Alignment.Center
                    ) { LibraryHeaderIcon("collapse", Muted) }
                    Text(
                        state.track.title,
                        color = Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    LibraryCloseButton(onClick = onStop)
                }
                PersonalLibraryLyricsPanel(
                    track = state.track,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    isPlaying = state.isPlaying,
                    fullScreen = true,
                    waveform = waveform,
                    audioSessionId = state.audioSessionId,
                    onToggleFullscreen = { lyricsFullscreen = false },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                PersonalLibraryMiniPlayer(
                    state = state,
                    onOpen = { lyricsFullscreen = false },
                    onToggle = onToggle,
                    onDismiss = onStop
                )
            }
        } else {
        val artworkSize = minOf(maxWidth - 56.dp, maxHeight * 0.42f).coerceAtLeast(180.dp)
        Column(
            Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f))
                        .clickable(onClick = onCollapse)
                            .semantics { contentDescription = collapseDescription },
                    contentAlignment = Alignment.Center
                ) { LibraryHeaderIcon("collapse", Muted) }
                Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_player_now), color = Foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                LibraryCloseButton(onClick = onStop)
            }

            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            androidx.compose.foundation.layout.Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .size(artworkSize)
                    .graphicsLayer {
                        scaleX = artworkScale
                        scaleY = artworkScale
                    }
                    .clip(RoundedCornerShape(25.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
,
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    // Include the track ID so artwork and lyrics crossfade when
                    // the queue advances, not only when the lyrics toggle changes.
                    targetState = state.track to showLyrics,
                    label = "player_artwork_lyrics_transition",
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(320, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(360, easing = FastOutSlowInEasing)))
                            .togetherWith(
                                fadeOut(animationSpec = tween(240, easing = FastOutSlowInEasing)) +
                                    scaleOut(targetScale = 0.992f, animationSpec = tween(260, easing = FastOutSlowInEasing))
                            )
                    }
                ) { (displayTrack, lyricsVisible) ->
                    val displayArtwork = remember(displayTrack.id) {
                        PersonalMediaLibraryStore.loadArtwork(context, displayTrack)
                    }
                    if (lyricsVisible) {
                        PersonalLibraryLyricsPanel(
                            track = displayTrack,
                            positionMs = state.positionMs,
                            durationMs = state.durationMs,
                            isPlaying = state.isPlaying,
                            waveform = waveform,
                            audioSessionId = state.audioSessionId,
                    onToggleFullscreen = { lyricsFullscreen = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (LocalPlayerVisualizerEnabled.current) {
                        PersonalLibraryVisualizer(Modifier.fillMaxSize().padding(24.dp), isPlaying = state.isPlaying, waveform = waveform, progressFraction = progressFraction, audioSessionId = state.audioSessionId)
                    } else if (displayArtwork != null) {
                        Image(displayArtwork.asImageBitmap(), contentDescription = displayTrack.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        MusicArtworkPlaceholder(Modifier.fillMaxSize())
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (artwork != null) Image(artwork.asImageBitmap(), contentDescription = null, modifier = Modifier.size(48.dp), contentScale = ContentScale.Crop)
                    else MusicArtworkPlaceholder(Modifier.size(48.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    AnimatedContent(
                        targetState = state.track.title,
                        transitionSpec = {
                            (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                                androidx.compose.animation.slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 5 })
                                .togetherWith(
                                    fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                        androidx.compose.animation.slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -it / 6 }
                                )
                        },
                        label = "player_track_title"
                    ) { title ->
                        Text(title, color = Foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    }
                    AnimatedContent(
                        targetState = state.track.artist.ifBlank { unknownArtist },
                        transitionSpec = {
                            fadeIn(tween(190, easing = FastOutSlowInEasing))
                                .togetherWith(fadeOut(tween(130, easing = FastOutSlowInEasing)))
                        },
                        label = "player_track_artist"
                    ) { artist ->
                        Text(artist, color = Muted, fontSize = 12.sp, maxLines = 1)
                    }
                }
                androidx.compose.foundation.layout.Box {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                            .clickable { menuExpanded = true },
                        contentAlignment = Alignment.Center
                    ) { Text("⋮", color = Foreground, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                    androidx.compose.material3.DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier
                            .widthIn(min = 190.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(surfaceGradient(listOf(Glass, Deep, Glass)))
                            .border(1.dp, standardThemeOutline(), RoundedCornerShape(16.dp)),
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp,
                        shadowElevation = 14.dp
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("⌫", color = MaterialTheme.colorScheme.error, fontSize = 18.sp)
                                    Text(
                                        androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_player_remove),
                                        color = MaterialTheme.colorScheme.error,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                            modifier = Modifier.padding(horizontal = 4.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 10.dp,
                                vertical = 4.dp
                            )
                        )
                    }
                }
            }

            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                LibraryTrackProgress(positionMs = state.positionMs, durationMs = state.durationMs, onSeek = onSeek)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatLibraryTime(state.positionMs), color = Muted, fontSize = 11.sp)
                    Text(if (state.durationMs > 0L) formatLibraryTime(state.durationMs) else "—:—", color = Muted, fontSize = 11.sp)
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LibraryTransportButton("previous", Foreground) { PersonalLibraryPlaybackController.skipPrevious() }
                androidx.compose.foundation.layout.Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onToggle),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = state.isPlaying,
                        transitionSpec = {
                            (fadeIn(tween(150, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.78f, animationSpec = tween(190, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(tween(110, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.82f, animationSpec = tween(150, easing = FastOutSlowInEasing))
                                )
                        },
                        label = "player_play_pause_icon"
                    ) { playing ->
                        LibraryTransportIcon(if (playing) "pause" else "play", MaterialTheme.colorScheme.onPrimary)
                    }
                }
                LibraryTransportButton("next", Foreground) { PersonalLibraryPlaybackController.skipNext() }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LibraryPlayerModeButton(
                    modifier = Modifier.weight(1f),
                    kind = "repeat",
                    selected = state.repeatMode != 0,
                    badge = if (state.repeatMode == 2) "1" else null,
                    description = when (state.repeatMode) {
                        1 -> androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_player_repeat_all)
                        2 -> androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_player_repeat_one)
                        else -> androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_player_repeat_off)
                    },
                    onClick = { PersonalLibraryPlaybackController.cycleRepeatMode() }
                )
                LibraryPlayerModeButton(
                    modifier = Modifier.weight(1f),
                    kind = "lyrics",
                    selected = showLyrics,
                    description = androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_player_lyrics),
                    onClick = { showLyrics = !showLyrics }
                )
                LibraryPlayerModeButton(
                    modifier = Modifier.weight(1f),
                    kind = "shuffle",
                    selected = state.shuffle,
                    description = androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_player_shuffle),
                    onClick = { PersonalLibraryPlaybackController.toggleShuffle() }
                )
            }
        }
        }
    }
}

@Composable
private fun LibraryTrackProgress(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit
) {
    val seekDescription = androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_player_seek)
    val duration = durationMs.coerceAtLeast(1L)
    val progress = if (durationMs > 0L) (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
    // Playback position is refreshed twice per second; keep interpolation short
    // so the thumb follows the audio without accumulating animation lag.
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = 90,
            easing = androidx.compose.animation.core.LinearEasing
        ),
        label = "track_progress"
    )
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = .16f)
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    val latestSeek by androidx.compose.runtime.rememberUpdatedState(onSeek)
    Canvas(
        Modifier.fillMaxWidth().height(30.dp)
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var target = down.position.x
                    dragProgress = (target / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    try {
                    var released = false
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        target = change.position.x
                        dragProgress = (target / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        change.consume()
                        released = !change.pressed
                    } while (!released)
                    if (released) latestSeek((target / size.width.coerceAtLeast(1) * durationMs.toFloat()).toLong().coerceIn(0L, durationMs))
                    } finally { dragProgress = null }
                }
            }
            .semantics { contentDescription = seekDescription }
    ) {
        val centerY = size.height / 2f
        val thumbX = (size.width * (dragProgress ?: animatedProgress)).coerceIn(0f, size.width)
        val trackHeight = 4.dp.toPx()
        val thumbRadius = 6.dp.toPx()
        drawRoundRect(
            color = inactive,
            topLeft = Offset(0f, centerY - trackHeight / 2f),
            size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackHeight, trackHeight)
        )
        if (thumbX > 0f) drawRoundRect(
            brush = Brush.horizontalGradient(listOf(active.copy(alpha = .72f), active), startX = 0f, endX = size.width.coerceAtLeast(1f)),
            topLeft = Offset(0f, centerY - trackHeight / 2f),
            size = androidx.compose.ui.geometry.Size(thumbX, trackHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackHeight, trackHeight)
        )
        drawCircle(active.copy(alpha = .18f), radius = thumbRadius * 1.8f, center = Offset(thumbX, centerY))
        drawCircle(active, radius = thumbRadius, center = Offset(thumbX, centerY))
        drawCircle(Color.White.copy(alpha = .9f), radius = thumbRadius * .42f, center = Offset(thumbX, centerY))
    }
}

@Composable
private fun LibraryHeaderIcon(kind: String, tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val s = size.width / 24f
        val stroke = 2.2f * s
        if (kind == "collapse") {
            drawLine(tint, Offset(5f*s, 9f*s), Offset(12f*s, 16f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(tint, Offset(12f*s, 16f*s), Offset(19f*s, 9f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        } else if (kind == "expand") {
            drawLine(tint, Offset(5f*s, 10f*s), Offset(5f*s, 5f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(tint, Offset(5f*s, 5f*s), Offset(10f*s, 5f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(tint, Offset(14f*s, 5f*s), Offset(19f*s, 5f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(tint, Offset(19f*s, 5f*s), Offset(19f*s, 10f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(tint, Offset(5f*s, 14f*s), Offset(5f*s, 19f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(tint, Offset(5f*s, 19f*s), Offset(10f*s, 19f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(tint, Offset(14f*s, 19f*s), Offset(19f*s, 19f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(tint, Offset(19f*s, 19f*s), Offset(19f*s, 14f*s), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

@Composable
private fun LibraryPlayerModeButton(
    modifier: Modifier = Modifier,
    kind: String,
    selected: Boolean,
    badge: String? = null,
    description: String,
    onClick: () -> Unit
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else Muted
    androidx.compose.foundation.layout.Box(
        modifier.height(48.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .42f))
            .border(1.dp, if (selected) SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = .45f)) else standardThemeOutline(), RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(23.dp)) {
            val u = size.width / 48f
            val stroke = 2.8f * u
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                drawLine(tint, Offset(x1*u, y1*u), Offset(x2*u, y2*u), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            fun path(points: List<Offset>) {
                val p = Path().apply {
                    moveTo(points.first().x*u, points.first().y*u)
                    points.drop(1).forEach { lineTo(it.x*u, it.y*u) }
                }
                drawPath(p, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            when (kind) {
                "lyrics" -> {
                    line(7f, 17f, 21f, 17f)
                    line(7f, 27f, 21f, 27f)
                    line(7f, 37f, 40f, 37f)
                    line(26f, 12f, 43f, 12f)
                    line(34.5f, 12f, 34.5f, 28f)
                }
                "shuffle" -> {
                    path(listOf(Offset(5f, 13f), Offset(10f, 13f), Offset(38f, 35f), Offset(43f, 35f)))
                    path(listOf(Offset(5f, 35f), Offset(10f, 35f), Offset(38f, 13f), Offset(43f, 13f)))
                    path(listOf(Offset(35f, 7f), Offset(43f, 13f), Offset(35f, 19f)))
                    path(listOf(Offset(35f, 29f), Offset(43f, 35f), Offset(35f, 41f)))
                }
                else -> {
                    path(listOf(Offset(11f, 18f), Offset(11f, 11f), Offset(18f, 11f)))
                    path(listOf(Offset(37f, 30f), Offset(37f, 37f), Offset(30f, 37f)))
                    path(listOf(Offset(11f, 11f), Offset(17f, 7f), Offset(27f, 6f), Offset(37f, 11f), Offset(41f, 20f)))
                    path(listOf(Offset(37f, 37f), Offset(31f, 41f), Offset(21f, 42f), Offset(11f, 37f), Offset(7f, 28f)))
                }
            }
        }
        if (badge != null) {
            Text(badge, modifier = Modifier.align(Alignment.Center).offset(x = 15.dp, y = 6.dp), color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun formatLibraryTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0L) / 1000L
    return "%d:%02d".format(seconds / 60L, seconds % 60L)
}


private fun Modifier.dismissOnHorizontalSwipe(onDismiss: () -> Unit): Modifier = composed {
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val animationScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThreshold = with(density) { 100.dp.toPx() }

    this.graphicsLayer { translationX = dragOffset }
        .pointerInput(onDismiss, dismissThreshold) {
            val containerWidth = size.width.toFloat()
            var accumulatedDrag = 0f

            fun animateBack() {
                val start = dragOffset
                animationScope.launch {
                    androidx.compose.animation.core.animate(
                        initialValue = start,
                        targetValue = 0f,
                        animationSpec = androidx.compose.animation.core.spring()
                    ) { value, _ -> dragOffset = value }
                }
            }

            detectHorizontalDragGestures(
                onHorizontalDrag = { change, dragAmount ->
                    accumulatedDrag += dragAmount
                    dragOffset = accumulatedDrag
                    change.consume()
                },
                onDragEnd = {
                    val finalOffset = dragOffset
                    if (kotlin.math.abs(finalOffset) >= dismissThreshold) {
                        val direction = if (finalOffset >= 0f) 1f else -1f
                        val target = direction * containerWidth
                        animationScope.launch {
                            androidx.compose.animation.core.animate(
                                initialValue = finalOffset,
                                targetValue = target,
                                animationSpec = androidx.compose.animation.core.tween(durationMillis = 180)
                            ) { value, _ -> dragOffset = value }
                            onDismiss()
                            dragOffset = 0f
                        }
                    } else {
                        animateBack()
                    }
                    accumulatedDrag = 0f
                },
                onDragCancel = {
                    animateBack()
                    accumulatedDrag = 0f
                }
            )
        }
}

@Composable
private fun LibraryTransportButton(kind: String, color: Color, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (kind == "play" || kind == "pause") {
            AnimatedContent(
                targetState = kind,
                transitionSpec = {
                    (fadeIn(tween(140, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.82f, animationSpec = tween(180, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            fadeOut(tween(100, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.86f, animationSpec = tween(140, easing = FastOutSlowInEasing))
                        )
                },
                label = "transport_play_pause"
            ) { currentKind -> LibraryTransportIcon(currentKind, color) }
        } else {
            LibraryTransportIcon(kind, color)
        }
    }
}

@Composable
private fun LibraryCloseButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val closeDescription = stringResource(ru.rbarty.ymusence.R.string.ui_player_close)
    androidx.compose.foundation.layout.Box(
        modifier.size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = closeDescription },
        contentAlignment = Alignment.Center
    ) {
        val closeTint = Muted
        Canvas(Modifier.size(18.dp)) {
            val stroke = 2.dp.toPx()
            drawLine(closeTint, Offset(4.dp.toPx(), 4.dp.toPx()), Offset(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(closeTint, Offset(size.width - 4.dp.toPx(), 4.dp.toPx()), Offset(4.dp.toPx(), size.height - 4.dp.toPx()), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

@Composable
private fun LibraryModeButton(
    kind: String,
    selected: Boolean,
    description: String,
    onClick: () -> Unit
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else Muted
    androidx.compose.foundation.layout.Box(
        Modifier.size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(22.dp)) {
            val u = size.width / 24f
            val stroke = 2f * u
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                drawLine(tint, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            fun arrow(points: List<Offset>) {
                val path = Path().apply {
                    moveTo(points.first().x * u, points.first().y * u)
                    points.drop(1).forEach { lineTo(it.x * u, it.y * u) }
                }
                drawPath(path, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            if (kind == "shuffle") {
                line(3f, 6f, 6f, 6f)
                line(6f, 6f, 18f, 18f)
                line(3f, 18f, 6f, 18f)
                line(6f, 18f, 18f, 6f)
                arrow(listOf(Offset(15f, 3f), Offset(20f, 3f), Offset(20f, 8f)))
                arrow(listOf(Offset(15f, 21f), Offset(20f, 21f), Offset(20f, 16f)))
            } else {
                drawArc(tint, 205f, 250f, false, Offset(3f * u, 3f * u), androidx.compose.ui.geometry.Size(18f * u, 18f * u), style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                arrow(listOf(Offset(3f, 8f), Offset(3f, 3f), Offset(8f, 3f)))
                arrow(listOf(Offset(21f, 16f), Offset(21f, 21f), Offset(16f, 21f)))

            }
        }
        if (kind == "repeat") {
            Text(
                "1",
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp),
                color = tint,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LibraryTransportIcon(kind: String, color: Color) {
    val transportDescription = androidx.compose.ui.res.stringResource(
        when (kind) {
            "pause" -> ru.rbarty.ymusence.R.string.ui_player_pause
            "previous" -> ru.rbarty.ymusence.R.string.ui_player_previous
            "next" -> ru.rbarty.ymusence.R.string.ui_player_next
            else -> ru.rbarty.ymusence.R.string.ui_player_play
        }
    )
    Canvas(Modifier.size(24.dp).semantics { contentDescription = transportDescription }) {
        val u = size.width / 24f
        fun bar(x: Float, width: Float) {
            drawRect(color, Offset(x * u, 5f * u), Size(width * u, 14f * u))
        }
        fun triangle(left: Float, right: Float) {
            drawPath(Path().apply {
                moveTo(left * u, 5f * u)
                lineTo(right * u, 12f * u)
                lineTo(left * u, 19f * u)
                close()
            }, color)
        }
        when (kind) {
            "pause" -> { bar(6f, 4f); bar(14f, 4f) }
            "previous" -> { bar(4f, 3f); triangle(19f, 7f) }
            "next" -> { triangle(5f, 17f); bar(17f, 3f) }
            else -> triangle(7f, 19f)
        }
    }
}


@Composable
internal fun MusicArtworkPlaceholder(modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF211039), Color(0xFF57228B), Color(0xFF913B79))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) * .34f
            drawCircle(Color.White.copy(alpha = .08f), radius = radius * 1.3f, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = .12f), radius = radius, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()))
        }
        Text("♫", color = Color(0xFFE9D5FF), fontSize = (maxWidth.value * .42f).sp)
    }
}



private fun dominantArtworkColor(bitmap: android.graphics.Bitmap): Color {
    val stepX = (bitmap.width / 24).coerceAtLeast(1)
    val stepY = (bitmap.height / 24).coerceAtLeast(1)
    var red = 0.0
    var green = 0.0
    var blue = 0.0
    var totalWeight = 0.0
    var x = 0
    while (x < bitmap.width) {
        var y = 0
        while (y < bitmap.height) {
            val pixel = bitmap.getPixel(x, y)
            val r = android.graphics.Color.red(pixel)
            val g = android.graphics.Color.green(pixel)
            val b = android.graphics.Color.blue(pixel)
            val maximum = maxOf(r, g, b)
            val minimum = minOf(r, g, b)
            val saturation = if (maximum == 0) 0.0 else (maximum - minimum).toDouble() / maximum
            val weight = 1.0 + saturation * 1.8
            red += r * weight
            green += g * weight
            blue += b * weight
            totalWeight += weight
            y += stepY
        }
        x += stepX
    }
    if (totalWeight <= 0.0) return Color(0xFF7135C8)
    return Color(
        red = (red / totalWeight / 255.0).toFloat().coerceIn(0f, 1f),
        green = (green / totalWeight / 255.0).toFloat().coerceIn(0f, 1f),
        blue = (blue / totalWeight / 255.0).toFloat().coerceIn(0f, 1f),
        alpha = 1f
    )
}
