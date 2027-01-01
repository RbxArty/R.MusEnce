package ru.rbarty.ymusence.media

import android.content.Context
import ru.rbarty.ymusence.ui.LocalPlayerVisualizerEnabled
import ru.rbarty.ymusence.ui.LocalAppearance
import android.util.Log
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.sqrt
import kotlin.math.pow
import kotlin.math.log10
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

internal data class LyricsLine(val timeMs: Long?, val text: String)
internal data class LyricsDocument(val lines: List<LyricsLine>, val isSynced: Boolean, val source: String = "LRCLIB")

internal object LyricsRepository {
    private const val PREFS = "lyrics_cache"
    private const val USER_AGENT = "R.MusEnce Android v0.12 (https://github.com/RbxArty/R.MusEnce)"

    suspend fun load(context: Context, track: PersonalLibraryTrack, durationMs: Long): LyricsDocument? =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val key = cacheKey(track)
            prefs.getString(key, null)?.let { cached ->
                runCatching { decodeDocument(JSONObject(cached)) }.getOrNull()?.let { return@withContext it }
            }
            val record = requestRecord(track, durationMs) ?: return@withContext null
            val synced = record.optString("syncedLyrics").takeUnless { it.isBlank() || it == "null" }
            val plain = record.optString("plainLyrics").takeUnless { it.isBlank() || it == "null" }
            val syncedLines = synced?.let(::parseLrc).orEmpty()
            val document = when {
                syncedLines.isNotEmpty() -> LyricsDocument(syncedLines, true)
                !plain.isNullOrBlank() -> LyricsDocument(plain.lines().map { LyricsLine(null, it.trim()) }.filter { it.text.isNotEmpty() }, false)
                else -> null
            }
            if (document != null) prefs.edit().putString(key, encodeDocument(document).toString()).apply()
            document
        }

    private suspend fun requestRecord(track: PersonalLibraryTrack, durationMs: Long): JSONObject? {
        val exactParams = linkedMapOf("track_name" to track.title, "artist_name" to track.artist)
        track.album?.takeIf { it.isNotBlank() }?.let { exactParams["album_name"] = it }
        if (durationMs > 0L) exactParams["duration"] = (durationMs / 1000L).coerceAtLeast(1L).toString()
        val exactUrl = "https://lrclib.net/api/get?" + exactParams.entries.joinToString("&") {
            "${encode(it.key)}=${encode(it.value)}"
        }
        requestJson(exactUrl)?.let { return it }
        // LRCLIB asks clients to space sequential fallback requests.
        delay(250L)

        val searchParams = linkedMapOf("track_name" to track.title)
        track.artist.takeIf { it.isNotBlank() }?.let { searchParams["artist_name"] = it }
        val searchUrl = "https://lrclib.net/api/search?" + searchParams.entries.joinToString("&") {
            "${encode(it.key)}=${encode(it.value)}"
        }
        val results = requestArray(searchUrl) ?: return null
        if (results.length() == 0) return null
        val targetTitle = normalize(track.title)
        val targetArtist = normalize(track.artist)
        val targetDuration = durationMs / 1000.0
        val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
        val best = candidates.maxByOrNull { candidate ->
            var score = 0
            if (normalize(candidate.optString("trackName")) == targetTitle) score += 100
            if (targetArtist.isNotBlank() && normalize(candidate.optString("artistName")) == targetArtist) score += 80
            val candidateDuration = candidate.optDouble("duration", -1.0)
            if (targetDuration > 0 && candidateDuration > 0) {
                val difference = kotlin.math.abs(candidateDuration - targetDuration)
                score += when {
                    difference <= 2.0 -> 60
                    difference <= 5.0 -> 30
                    difference <= 15.0 -> 10
                    else -> -40
                }
            }
            score
        } ?: return null
        if (normalize(best.optString("trackName")) != targetTitle) return null
        if (targetArtist.isNotBlank() && normalize(best.optString("artistName")) != targetArtist) return null
        return best
    }

    private fun requestJson(address: String): JSONObject? {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val status = connection.responseCode
            if (status == 429 || status == 503) {
                val retryAfter = connection.getHeaderField("Retry-After")
                throw java.io.IOException("LRCLIB temporarily throttled this client (Retry-After: $retryAfter)")
            }
            if (status != HttpURLConnection.HTTP_OK) return null
            JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally { connection.disconnect() }
    }

    private fun requestArray(address: String): JSONArray? {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val status = connection.responseCode
            if (status == 429 || status == 503) {
                val retryAfter = connection.getHeaderField("Retry-After")
                throw java.io.IOException("LRCLIB temporarily throttled this client (Retry-After: $retryAfter)")
            }
            if (status != HttpURLConnection.HTTP_OK) return null
            JSONArray(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally { connection.disconnect() }
    }

    private fun parseLrc(raw: String): List<LyricsLine> {
        val timestamp = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")
        return raw.lineSequence().flatMap { rawLine ->
            val matches = timestamp.findAll(rawLine).toList()
            if (matches.isEmpty()) emptySequence() else {
                val text = timestamp.replace(rawLine, "").trim()
                matches.asSequence().map { match ->
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fraction = match.groupValues[3]
                    val millis = when (fraction.length) {
                        1 -> (fraction.toLongOrNull() ?: 0L) * 100L
                        2 -> (fraction.toLongOrNull() ?: 0L) * 10L
                        3 -> fraction.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    LyricsLine((minutes * 60L + seconds) * 1000L + millis, text)
                }
            }
        }.filter { it.text.isNotEmpty() }.sortedBy { it.timeMs }.toList()
    }

    private fun normalize(value: String): String =
        value.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim().replace(Regex("""\s+"""), " ")
    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun cacheKey(track: PersonalLibraryTrack): String {
        val raw = "${track.id}|${track.title}|${track.artist}|${track.album.orEmpty()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return "track_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun encodeDocument(document: LyricsDocument) = JSONObject().apply {
        put("isSynced", document.isSynced)
        put("source", document.source)
        put("lines", JSONArray().apply {
            document.lines.forEach { line ->
                put(JSONObject().apply {
                    put("timeMs", line.timeMs ?: JSONObject.NULL)
                    put("text", line.text)
                })
            }
        })
    }

    private fun decodeDocument(json: JSONObject): LyricsDocument {
        val array = json.optJSONArray("lines") ?: JSONArray()
        val lines = (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { item ->
                LyricsLine(if (item.isNull("timeMs")) null else item.optLong("timeMs"), item.optString("text"))
            }
        }
        return LyricsDocument(lines, json.optBoolean("isSynced"), json.optString("source", "LRCLIB"))
    }
}

private sealed interface LyricsUiState {
    data object Loading : LyricsUiState
    data object Missing : LyricsUiState
    data class Ready(val document: LyricsDocument) : LyricsUiState
    data object Failed : LyricsUiState
}

@Composable
internal fun PersonalLibraryLyricsPanel(
    track: PersonalLibraryTrack,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    fullScreen: Boolean = false,
    waveform: List<Float>? = null,
    onToggleFullscreen: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    audioSessionId: Int = 0
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val waveformData = waveform ?: rememberPersonalLibraryWaveform(track, durationMs)
    val progressFraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    var uiState by remember(track.id) { mutableStateOf<LyricsUiState>(LyricsUiState.Loading) }
    val listState = rememberLazyListState()
    var manualScroll by remember(track.id) { mutableStateOf(false) }
    var autoScrolling by remember(track.id) { mutableStateOf(false) }

    LaunchedEffect(track.id, durationMs) {
        if (durationMs <= 0L) return@LaunchedEffect
        uiState = LyricsUiState.Loading
        uiState = try {
            LyricsRepository.load(context.applicationContext, track, durationMs)?.let { LyricsUiState.Ready(it) }
                ?: LyricsUiState.Missing
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            LyricsUiState.Failed
        }
    }

    val document = (uiState as? LyricsUiState.Ready)?.document
    val scrollScope = rememberCoroutineScope()
    // Interpolate playback time in a coroutine and only invalidate Compose
    // when the active lyric line changes. This avoids repainting the full list
    // every 50 ms while preserving accurate line transitions.
    var currentIndex by remember(track.id) { mutableIntStateOf(-1) }
    LaunchedEffect(track.id, document, positionMs, isPlaying) {
        val lines = document?.takeIf { it.isSynced }?.lines
        if (lines.isNullOrEmpty()) {
            currentIndex = -1
            return@LaunchedEffect
        }
        val anchorPositionMs = positionMs
        val anchorElapsedMs = SystemClock.elapsedRealtime()
        while (true) {
            val elapsed = if (isPlaying) (SystemClock.elapsedRealtime() - anchorElapsedMs).coerceAtLeast(0L) else 0L
            val syncPositionMs = anchorPositionMs + elapsed + 250L
            val nextIndex = lines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= syncPositionMs }
            if (nextIndex != currentIndex) currentIndex = nextIndex
            if (!isPlaying) break
            kotlinx.coroutines.delay(50L)
        }
    }

    // The countdown only needs the player's coarse progress samples; line tracking
    // above stays interpolated independently to avoid repainting the lyrics list.
    val syncPositionMs = positionMs + 250L

    // A backward seek must leave manual-scroll mode so the lyrics follow the
    // newly selected playback position instead of remaining on an old line.
    var previousPositionMs by remember(track.id) { mutableLongStateOf(positionMs) }
    LaunchedEffect(track.id, positionMs) {
        if (positionMs + 300L < previousPositionMs) {
            manualScroll = false
        }
        previousPositionMs = positionMs
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !autoScrolling) manualScroll = true
        }
    }
    LaunchedEffect(currentIndex, manualScroll, document?.lines?.size, fullScreen) {
        if (!manualScroll && currentIndex >= 0) {
            autoScrolling = true
            kotlinx.coroutines.delay(24L)
            val viewportHeight = listState.layoutInfo.viewportSize.height
            val currentItemHeight = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == currentIndex }?.size ?: 0
            val centerOffset = (viewportHeight / 2 - currentItemHeight / 2).coerceAtLeast(0)
            try {
                listState.animateScrollToItem(currentIndex, scrollOffset = if (viewportHeight > 0) -centerOffset else -70)
            } finally {
                autoScrolling = false
            }
        }
    }

    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = .94f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_lyrics_heading), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (manualScroll && document?.isSynced == true) {
                Text(
                    androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_lyrics_current),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            val targetIndex = currentIndex
                            manualScroll = false
                            if (targetIndex >= 0) scrollScope.launch {
                                kotlinx.coroutines.delay(32L)
                                val viewportHeight = listState.layoutInfo.viewportSize.height
                                val itemHeight = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }?.size ?: 0
                                val centerOffset = (viewportHeight / 2 - itemHeight / 2).coerceAtLeast(0)
                                autoScrolling = true
                                try {
                                    listState.animateScrollToItem(targetIndex)
                                    val measuredHeight = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == targetIndex }?.size ?: itemHeight
                                    val centeredOffset = (viewportHeight / 2 - measuredHeight / 2).coerceAtLeast(0)
                                    listState.animateScrollToItem(targetIndex, if (viewportHeight > 0) -centeredOffset else -70)
                                } finally { autoScrolling = false }
                            }
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
            if (onToggleFullscreen != null) {
                val fullscreenDescription = androidx.compose.ui.res.stringResource(
                    if (fullScreen) ru.rbarty.ymusence.R.string.ui_lyrics_collapse
                    else ru.rbarty.ymusence.R.string.ui_lyrics_expand
                )
                Text(
                    if (fullScreen) "↙" else "⛶",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                        .clickable(onClick = onToggleFullscreen)
                        .semantics { contentDescription = fullscreenDescription }
                        .padding(3.dp)
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        when (val state = uiState) {
            LyricsUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(34.dp), strokeWidth = 2.5.dp)
                    Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_lyrics_loading), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
            LyricsUiState.Missing -> {
                if (LocalPlayerVisualizerEnabled.current) PersonalLibraryVisualizer(Modifier.fillMaxSize(), isPlaying = isPlaying, waveform = waveformData, progressFraction = progressFraction, audioSessionId = audioSessionId)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_lyrics_missing), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
            LyricsUiState.Failed -> {
                if (LocalPlayerVisualizerEnabled.current) PersonalLibraryVisualizer(Modifier.fillMaxSize(), isPlaying = isPlaying, waveform = waveformData, progressFraction = progressFraction, audioSessionId = audioSessionId)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_lyrics_failed), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, textAlign = TextAlign.Center)
                }
            }
            is LyricsUiState.Ready -> {
                val lines = state.document.lines
                val nextLine = if (currentIndex >= 0) lines.getOrNull(currentIndex + 1) else lines.firstOrNull()
                val remaining = (nextLine?.timeMs ?: 0L) - syncPositionMs
                val currentLineTime = lines.getOrNull(currentIndex)?.timeMs
                val isTrackIntro = currentIndex < 0 && nextLine != null
                // A short gap between adjacent lyric lines is normal line timing,
                // not a pause that should introduce a separate countdown.
                val isLongPause = currentLineTime != null &&
                    nextLine?.timeMs != null &&
                    nextLine.timeMs - currentLineTime > 10_000L
                val countdown = if (
                    state.document.isSynced &&
                    (isTrackIntro || isLongPause) &&
                    remaining in 1L..3_000L
                ) ((remaining + 999L) / 1_000L).toInt() else null

                // Keep the countdown slot reserved so the lyric list never jumps
                // when the timed hook enters or leaves the final three seconds.
                Box(
                    modifier = Modifier.fillMaxWidth().height(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (countdown != null) {
                        AnimatedContent(
                            targetState = countdown,
                            transitionSpec = {
                                (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                                    androidx.compose.animation.scaleIn(initialScale = 0.82f, animationSpec = tween(190, easing = FastOutSlowInEasing)))
                                    .togetherWith(
                                        fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                                            androidx.compose.animation.scaleOut(targetScale = 0.9f, animationSpec = tween(150, easing = FastOutSlowInEasing))
                                    )
                            },
                            label = "lyrics_line_countdown"
                        ) { digit ->
                            Text(
                                digit.toString(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = maxHeight / 2),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (fullScreen) 18.dp else 10.dp)
                    ) {
                    itemsIndexed(lines) { index, line ->
                        val active = state.document.isSynced && !manualScroll && index == currentIndex
                        val targetColor = when {
                            active -> MaterialTheme.colorScheme.onSurface
                            manualScroll -> MaterialTheme.colorScheme.onSurface.copy(alpha = .82f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .72f)
                        }
                        val animatedColor by animateColorAsState(
                            targetValue = targetColor,
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            label = "lyrics_line_color"
                        )
                        val animatedSize by animateFloatAsState(
                            targetValue = if (active) (if (fullScreen) 23f else 17f) else (if (fullScreen) 17f else 13f),
                            animationSpec = tween(240, easing = FastOutSlowInEasing),
                            label = "lyrics_line_size"
                        )
                        val animatedAlpha by animateFloatAsState(
                            targetValue = if (manualScroll || index >= currentIndex.coerceAtLeast(0)) 1f else 0f,
                            animationSpec = tween(420, easing = FastOutSlowInEasing),
                            label = "lyrics_previous_line_fade"
                        )
                        Text(
                            line.text,
                            color = animatedColor,
                            fontSize = animatedSize.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            lineHeight = if (active) (if (fullScreen) 30.sp else 22.sp) else (if (fullScreen) 24.sp else 18.sp),
                            modifier = Modifier.fillMaxWidth()
                                .alpha(animatedAlpha)
                                .padding(horizontal = if (fullScreen) 18.dp else 4.dp)
                        )
                    }
                    }
                }
                if (LocalPlayerVisualizerEnabled.current) PersonalLibraryVisualizer(Modifier.fillMaxWidth().height(30.dp), isPlaying = isPlaying, waveform = waveformData, progressFraction = progressFraction, audioSessionId = audioSessionId)
            }
        }
    }
}



@Composable
internal fun PersonalLibraryVisualizer(
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    waveform: List<Float> = emptyList(),
    progressFraction: Float = 0f,
    audioSessionId: Int = 0
) {
    val idleLevels = remember { List(32) { 0.035f } }
    var spectrum by remember { mutableStateOf(idleLevels) }
    var fallbackSpectrum by remember { mutableStateOf(idleLevels) }

    // AudioEffect.Visualizer reads the selected playback session, not the microphone.
    // It is a fallback for devices/codecs where Media3's PCM processor receives no data.
    DisposableEffect(audioSessionId, isPlaying) {
        var effect: android.media.audiofx.Visualizer? = null
        if (isPlaying && audioSessionId > 0) {
            runCatching {
                android.media.audiofx.Visualizer(audioSessionId).also { visualizer ->
                    effect = visualizer
                    val range = android.media.audiofx.Visualizer.getCaptureSizeRange()
                    visualizer.captureSize = range[1].coerceAtMost(1024).coerceAtLeast(range[0])
                    visualizer.setScalingMode(android.media.audiofx.Visualizer.SCALING_MODE_NORMALIZED)
                    visualizer.setDataCaptureListener(
                        object : android.media.audiofx.Visualizer.OnDataCaptureListener {
                            override fun onWaveFormDataCapture(
                                visualizer: android.media.audiofx.Visualizer?,
                                waveform: ByteArray?,
                                samplingRate: Int
                            ) = Unit

                            override fun onFftDataCapture(
                                visualizer: android.media.audiofx.Visualizer?,
                                fft: ByteArray?,
                                samplingRate: Int
                            ) {
                                if (fft == null || fft.size < 8) return
                                val binCount = fft.size / 2
                                val next = List(32) { index ->
                                    val lower = (2.0 * (binCount / 2.0).pow(index / 32.0))
                                        .toInt().coerceIn(1, binCount - 2)
                                    val upper = (2.0 * (binCount / 2.0).pow((index + 1) / 32.0))
                                        .toInt().coerceIn(lower + 1, binCount - 1)
                                    var peak = 0.0
                                    for (bin in lower until upper) {
                                        val real = fft[bin * 2].toInt()
                                        val imaginary = fft[bin * 2 + 1].toInt()
                                        peak = maxOf(peak, kotlin.math.hypot(real.toDouble(), imaginary.toDouble()))
                                    }
                                    val db = 20.0 * log10((peak / 128.0).coerceAtLeast(1e-5))
                                    ((db + 55.0) / 55.0).toFloat().coerceIn(0.035f, 0.95f)
                                }
                                fallbackSpectrum = next
                            }
                        },
                        android.media.audiofx.Visualizer.getMaxCaptureRate(),
                        false,
                        true
                    )
                    visualizer.enabled = true
                }
            }.onFailure { error ->
                Log.w("PersonalLibraryVisualizer", "Playback-session Visualizer unavailable", error)
                fallbackSpectrum = idleLevels
            }
        } else {
            fallbackSpectrum = idleLevels
        }
        onDispose {
            effect?.let { visualizer ->
                runCatching { visualizer.enabled = false }
                runCatching { visualizer.setDataCaptureListener(null, 0, false, false) }
                runCatching { visualizer.release() }
            }
        }
    }

    LaunchedEffect(audioSessionId, isPlaying) {
        while (isActive) {
            val pcmIsFresh = PersonalPcmSpectrum.lastUpdateElapsedMs > 0L &&
                SystemClock.elapsedRealtime() - PersonalPcmSpectrum.lastUpdateElapsedMs < 500L
            val target = when {
                !isPlaying -> idleLevels
                pcmIsFresh -> PersonalPcmSpectrum.levels
                else -> fallbackSpectrum
            }
            spectrum = spectrum.zip(target) { current, value ->
                current + (value - current) * (if (value > current) 0.58f else 0.20f)
            }
            delay(24L)
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val isRMusEnceTheme = LocalAppearance.current == "cosmic"
    val gradient = Brush.horizontalGradient(
        if (isRMusEnceTheme) {
            listOf(Color(0xFF9857FF), Color(0xFFED4BC9), Color(0xFFFF496C))
        } else {
            listOf(primary, secondary)
        }
    )
    Canvas(modifier = modifier) {
        val bars = 32
        val slot = size.width / bars
        val barWidth = slot * .58f
        val centerY = size.height / 2f
        for (index in 0 until bars) {
            val level = spectrum.getOrNull(index) ?: 0.035f
            val barHeight = (size.height * .88f * level).coerceIn(0f, size.height)
            val x = index * slot + (slot - barWidth) / 2f
            drawRoundRect(
                brush = gradient,
                topLeft = Offset(x, centerY - barHeight / 2f),
                size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth, barWidth),
                alpha = 1f
            )
        }
    }
}
