package ru.rbarty.ymusence.media

import ru.rbarty.ymusence.ui.AccentText
import ru.rbarty.ymusence.ui.Deep
import ru.rbarty.ymusence.ui.Foreground
import ru.rbarty.ymusence.ui.Glass
import ru.rbarty.ymusence.ui.Muted
import ru.rbarty.ymusence.ui.standardThemeOutline
import ru.rbarty.ymusence.ui.surfaceGradient

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
    val repeatOne: Boolean = false,
    val shuffle: Boolean = false
)

internal class PersonalLibraryPlaybackController(context: Context) {
    init {
        activeController = WeakReference(this)
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: MediaPlayer? = null
    private var prepared = false
    private var progressJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null
    private var repeatOne = false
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

    fun play(track: PersonalLibraryTrack) {
        stopInternal()
        val file = File(File(appContext.filesDir, "personal_media_library"), track.localFileName)
        require(file.isFile) { "The audio file is not available on this device." }
        requestFocus()
        // Audio focus asks well-behaved players to yield. Explicitly pause any
        // remaining active music sessions as a fallback for players that ignore it.
        MusicSessionListener.pauseExternalSessionsForBuiltInPlayback()
        mediaSession.isActive = true
        // Promote playback to a foreground media service while the user is still
        // in the app; async preparation may finish after the Activity is backgrounded.
        PersonalLibraryMediaNotificationService.start(appContext, mediaSession.sessionToken)
        val next = MediaPlayer()
        player = next
        prepared = false
        _state.value = PersonalLibraryPlaybackState(track, false, 0L, 0L)
        next.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        next.setOnPreparedListener { media ->
            prepared = true
            media.start()
            _state.value = PersonalLibraryPlaybackState(track, true, 0L, media.duration.toLong(), repeatOne, shuffle)
            publishMediaSession(track, isPlaying = true, positionMs = 0L, durationMs = media.duration.toLong())
            startProgressUpdates()
        }
        next.setOnCompletionListener { media ->
            progressJob?.cancel()
            val completed = _state.value?.track ?: track
            // Completion is a queue transition, not a stopped-player state.
            if (repeatOne) {
                play(completed)
            } else {
                val tracks = PersonalMediaLibraryStore.load(appContext)
                val nextTrack = if (shuffle) {
                    tracks.filterNot { it.id == completed.id }.randomOrNull()
                        ?: tracks.firstOrNull { it.id == completed.id }
                } else {
                    val index = tracks.indexOfFirst { it.id == completed.id }
                    tracks.getOrNull(index + 1)
                }
                if (nextTrack != null) play(nextTrack) else stop()
            }
        }
        next.setOnErrorListener { _, _, _ ->
            stop()
            true
        }
        try {
            next.setDataSource(file.absolutePath)
            next.prepareAsync()
        } catch (error: Exception) {
            stop()
            throw error
        }
    }

    fun nextTrack() = skipTrack(1)

    fun previousTrack() {
        val position = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: _state.value?.positionMs ?: 0L
        if (position >= 5000L) seekTo(0L) else skipTrack(-1)
    }

    private fun skipTrack(offset: Int) {
        val current = _state.value ?: return
        val tracks = PersonalMediaLibraryStore.load(appContext)
        val index = tracks.indexOfFirst { it.id == current.track.id }
        if (index < 0 || tracks.isEmpty()) return
        val target = if (shuffle) tracks.filterNot { it.id == current.track.id }.randomOrNull()
            else tracks.getOrNull(index + offset)
        target?.let(::play)
    }

    private fun publishModeState() {
        _state.value = _state.value?.copy(repeatOne = repeatOne, shuffle = shuffle)
    }

    fun toggleRepeatOne() {
        repeatOne = !repeatOne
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
        requestFocus()
        media.start()
        _state.value = current.copy(isPlaying = true)
        publishMediaSession(current.track, true, current.positionMs, current.durationMs)
        startProgressUpdates()
    }

    fun seekTo(positionMs: Long) {
        val media = player ?: return
        if (!prepared) return
        val target = positionMs.coerceIn(0L, media.duration.toLong())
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
        mediaSession.isActive = false
        MusicSessionState.publish(null)
    }

    fun release() {
        stopInternal()
        mediaSession.isActive = false
        mediaSession.release()
        scope.coroutineContext[Job]?.cancel()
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
                val position = runCatching { media.currentPosition.toLong() }.getOrDefault(current.positionMs)
                val duration = runCatching { media.duration.toLong() }.getOrDefault(current.durationMs)
                _state.value = current.copy(positionMs = position, durationMs = duration)
                publishMediaSession(current.track, current.isPlaying, position, duration)
                delay(500)
            }
        }
    }


    private fun publishMediaSession(track: PersonalLibraryTrack, isPlaying: Boolean, positionMs: Long, durationMs: Long) {
        val artwork = PersonalMediaLibraryStore.loadArtwork(appContext, track)
        val artworkUrl = TrackArtworkResolver.cachedArtworkUrl(File(File(appContext.filesDir, "personal_media_library"), "${track.id}.jpg"))
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, track.id)
            .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, cleanOptionalTrackMetadata(track.album).orEmpty())
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs.coerceAtLeast(0L))
            .apply {
                if (artwork != null) putBitmap(MediaMetadata.METADATA_KEY_ART, artwork)
                artworkUrl?.let { putString(MediaMetadata.METADATA_KEY_ART_URI, it) }
            }
            .build()
        mediaSession.setMetadata(metadata)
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
                artwork = artwork,
                artworkUrl = artworkUrl
            )
        )
    }

    private fun requestFocus() {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusListener)
            .setWillPauseWhenDucked(true)
            .build()
        focusRequest = request
        val result = audioManager.requestAudioFocus(request)
        check(result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { "Audio focus is currently unavailable." }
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
        fun toggleRepeatOne() { activeController?.get()?.toggleRepeatOne() }
        fun toggleShuffle() { activeController?.get()?.toggleShuffle() }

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
            if (artwork != null) {
                Image(artwork.asImageBitmap(), contentDescription = state.track.title, modifier = Modifier.size(42.dp), contentScale = ContentScale.Crop)
            } else {
                MusicArtworkPlaceholder(Modifier.size(42.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(state.track.title, color = Foreground, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 2)
            Text(state.track.artist.ifBlank { unknownArtist }, color = Muted, fontSize = 10.sp, maxLines = 1)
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
    onStop: () -> Unit
) {
    if (state == null) return
    val context = LocalContext.current
    val artwork = remember(state.track.id) { PersonalMediaLibraryStore.loadArtwork(context, state.track) }
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(surfaceGradient(listOf(Glass, Deep, Glass)))
            .border(1.dp, standardThemeOutline(), RoundedCornerShape(26.dp))
    ) {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(210.dp)
                .dismissOnHorizontalSwipe(onStop)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (artwork != null) {
                Image(artwork.asImageBitmap(), contentDescription = state.track.title, modifier = Modifier.size(210.dp), contentScale = ContentScale.Crop)
            } else {
                MusicArtworkPlaceholder(Modifier.size(210.dp))
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(state.track.title, color = Foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(state.track.artist.ifBlank { stringResource(ru.rbarty.ymusence.R.string.library_unknown_artist) }, color = Muted, fontSize = 14.sp)
            cleanOptionalTrackMetadata(state.track.album)?.let { Text(it, color = Muted, fontSize = 11.sp) }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Slider(
                value = state.positionMs.coerceAtMost(state.durationMs.coerceAtLeast(1L)).toFloat(),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatLibraryTime(state.positionMs), color = Muted, fontSize = 10.sp)
                Text(formatLibraryTime(state.durationMs), color = Muted, fontSize = 10.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LibraryModeButton(
                kind = "shuffle",
                selected = state.shuffle,
                description = "Shuffle",
                onClick = { PersonalLibraryPlaybackController.toggleShuffle() }
            )
            Button(onClick = { PersonalLibraryPlaybackController.skipPrevious() }) {
                LibraryTransportIcon("previous", MaterialTheme.colorScheme.onPrimary)
            }
            Button(
                onClick = onToggle,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                LibraryTransportIcon(if (state.isPlaying) "pause" else "play", MaterialTheme.colorScheme.onPrimary)
            }
            Button(onClick = { PersonalLibraryPlaybackController.skipNext() }) {
                LibraryTransportIcon("next", MaterialTheme.colorScheme.onPrimary)
            }
            LibraryModeButton(
                kind = "repeat",
                selected = state.repeatOne,
                description = "Repeat one",
                onClick = { PersonalLibraryPlaybackController.toggleRepeatOne() }
            )
        }
        }
        LibraryCloseButton(
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            onClick = onStop
        )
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
                        animationSpec = spring()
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
                                animationSpec = tween(durationMillis = 180)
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
    ) { LibraryTransportIcon(kind, color) }
}

@Composable
private fun LibraryCloseButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        modifier.size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Close player" },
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
    Canvas(Modifier.size(24.dp).semantics { contentDescription = kind }) {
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

