package ru.rbarty.ymusence.media

import android.content.Context
import ru.rbarty.ymusence.presence.AppDiagnostics
import android.net.Uri
import androidx.media3.common.*
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.File
import kotlin.math.*

internal object PersonalPcmSpectrum {
    private val idleLevels = List(32) { 0.035f }
    private val history = ArrayDeque<Pair<Long, List<Float>>>()
    @Volatile var lastUpdateElapsedMs: Long = 0L
    @Volatile private var outputPositionUs = Long.MIN_VALUE
    @Synchronized fun publish(positionUs: Long, value: List<Float>) {
        lastUpdateElapsedMs = android.os.SystemClock.elapsedRealtime()
        history.addLast(positionUs to value)
        while (history.size > 4096) history.removeFirst()
    }
    fun updateOutputPosition(positionUs: Long) { outputPositionUs = positionUs }
    @Synchronized fun levelsAlignedToOutput(): List<Float> {
        val position = outputPositionUs
        if (position == Long.MIN_VALUE) return idleLevels
        while (history.size > 1 && history[1].first <= position) history.removeFirst()
        return history.firstOrNull()?.takeIf { it.first <= position && position - it.first < 100000L }?.second ?: idleLevels
    }
    @Synchronized fun clear() {
        history.clear()
        outputPositionUs = Long.MIN_VALUE
        lastUpdateElapsedMs = 0L
    }
}

internal class FrequencyAnalyzer {
    // 2048 samples reduce analysis-window latency to ~46 ms at 44.1 kHz.
    private val n = 2048
    private val samples = DoubleArray(n)
    private val real = DoubleArray(n)
    private val imag = DoubleArray(n)
    private val window = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / (n - 1)) }
    private var count = 0
    private var frames = 0L
    fun reset() { count = 0; frames = 0L }
    fun feed(buffer: ByteBuffer, channels: Int, rate: Int, floatPcm: Boolean, publish: (Long, List<Float>) -> Unit) {
        val copy = buffer.duplicate().order(ByteOrder.nativeOrder())
        val bytes = if (floatPcm) 4 else 2
        while (copy.remaining() >= channels * bytes) {
            var sample = 0.0
            repeat(channels) { sample += if (floatPcm) copy.float.toDouble() else copy.short / 32768.0 }
            samples[count++] = sample / channels
            frames++
            if (count == n) {
                for (i in 0 until n) { real[i] = samples[i] * window[i]; imag[i] = 0.0 }
                var j = 0
                for (i in 1 until n) {
                    var bit = n shr 1
                    while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                    j = j xor bit
                    if (i < j) { val t = real[i]; real[i] = real[j]; real[j] = t }
                }
                var len = 2
                while (len <= n) {
                    for (k in 0 until len / 2) {
                        val angle = -2 * PI * k / len
                        val c = cos(angle)
                        val d = sin(angle)
                        for (a in k until n step len) {
                            val b = a + len / 2
                            val r = real[b] * c - imag[b] * d
                            val q = real[b] * d + imag[b] * c
                            real[b] = real[a] - r; imag[b] = imag[a] - q
                            real[a] += r; imag[a] += q
                        }
                    }
                    len *= 2
                }
                val top = min(16000.0, rate / 2.0)
                publish((frames - n / 2) * 1000000L / rate, List(32) { index ->
                    val lo = (40.0 * (top / 40.0).pow(index / 32.0) * n / rate).toInt().coerceIn(1, n / 2 - 1)
                    val hi = ceil(40.0 * (top / 40.0).pow((index + 1) / 32.0) * n / rate).toInt().coerceIn(lo + 1, n / 2)
                    val peak = (lo until hi).maxOf { hypot(real[it], imag[it]) * 4 / n }
                    val db = 20 * log10(peak.coerceAtLeast(1e-8))
                    ((db + 65) / 60).toFloat().coerceIn(0.035f, 0.95f)
                })
                samples.copyInto(samples, 0, n / 2, n)
                count = n / 2
            }
        }
    }
}

@UnstableApi
private class SpectrumProcessor : BaseAudioProcessor() {
    private val analyzer = FrequencyAnalyzer()
    private var receivedPcm = false
    private var originUs: Long? = null
    fun anchor(timestampUs: Long) { if (originUs == null) originUs = timestampUs }
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        android.util.Log.i("PersonalPcmPlayer", "Spectrum format: $inputAudioFormat, supported=$supported")
        AppDiagnostics.record("visualizer", "pcm_format", "state=${if (supported) "supported" else "unsupported"}")
        return if (supported) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }
    override fun queueInput(inputBuffer: ByteBuffer) {
        try {
            if (!receivedPcm && inputBuffer.hasRemaining()) {
                receivedPcm = true
                AppDiagnostics.record("visualizer", "pcm_received")
                android.util.Log.i("PersonalPcmPlayer", "Visualizer PCM active: ${inputAudioFormat.sampleRate} Hz, ${inputAudioFormat.channelCount} channels")
            }
            analyzer.feed(inputBuffer, inputAudioFormat.channelCount.coerceAtLeast(1),
                inputAudioFormat.sampleRate.coerceAtLeast(1),
                inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) { offset, levels -> originUs?.let { PersonalPcmSpectrum.publish(it + offset, levels) } }
        } catch (error: Exception) {
            analyzer.reset()
            AppDiagnostics.recordFailure("visualizer", "analysis_failed", error)
            android.util.Log.w("PersonalPcmPlayer", "Spectrum analysis failed", error)
        }
        // Use a distinct view so ByteBuffer.put never receives its own destination.
        val source = inputBuffer.duplicate()
        val output = replaceOutputBuffer(source.remaining())
        output.put(source)
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }
    override fun onFlush() { receivedPcm = false; originUs = null; analyzer.reset(); PersonalPcmSpectrum.clear() }
}

@UnstableApi
internal class PersonalPcmPlayer(context: Context) {
    private val processor = SpectrumProcessor()
    private val engine = ExoPlayer.Builder(context, object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            object : androidx.media3.exoplayer.audio.ForwardingAudioSink(DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setAudioCapabilities(androidx.media3.exoplayer.audio.AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                .setAudioProcessors(arrayOf(processor))
                .build()) {
                override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
                    processor.anchor(presentationTimeUs)
                    return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
                }
                override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
                    return super.getCurrentPositionUs(sourceEnded).also { PersonalPcmSpectrum.updateOutputPosition(it) }
                }
            }
    }).setMediaSourceFactory(
        androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context,
            androidx.media3.extractor.DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .setMp3ExtractorFlags(androidx.media3.extractor.mp3.Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING))
    ).build()
    private var localDurationMs = 0
    private var ready = false
    private var fallback: android.media.MediaPlayer? = null
    private var sourceUri: Uri? = null
    private var released = false
    // Keep the user's playback intent separate from ExoPlayer's transient state during fallback.
    private var playRequested = false
    private val appContext = context.applicationContext
    private var nativeAttributes: android.media.AudioAttributes? = null
    private var preparedListener: ((PersonalPcmPlayer) -> Unit)? = null
    private var completionListener: ((PersonalPcmPlayer) -> Unit)? = null
    private var errorListener: ((PersonalPcmPlayer, Int, Int) -> Boolean)? = null
    init {
        engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                    .build()
            ).build()
        engine.setAudioAttributes(AudioAttributes.DEFAULT, false)
        engine.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (released || fallback != null) return
                if (state == Player.STATE_READY && !ready) {
                    ready = true
                    preparedListener?.invoke(this@PersonalPcmPlayer)
                } else if (state == Player.STATE_ENDED) completionListener?.invoke(this@PersonalPcmPlayer)
            }
            override fun onPlayerError(error: PlaybackException) {
                if (released || fallback != null) return
                android.util.Log.e("PersonalPcmPlayer", "Media3 playback failed: code=${error.errorCode}, pcmTimestamp=${PersonalPcmSpectrum.lastUpdateElapsedMs}", error)
                val rootCause = generateSequence(error as Throwable?) { cause ->
                    cause.cause?.takeIf { it !== cause }
                }.take(8).lastOrNull() ?: error
                val firstFrame = rootCause.stackTrace.firstOrNull()
                val frameName = firstFrame?.let {
                    "${it.className.substringAfterLast('.')}_${it.methodName}"
                        .replace(Regex("[^A-Za-z0-9_.-]"), "_")
                        .take(100)
                } ?: "unknown"
                AppDiagnostics.record(
                    "visualizer",
                    "media3_error",
                    "state=code_${error.errorCode}; exception=${rootCause.javaClass.simpleName}; frame=$frameName; line=${firstFrame?.lineNumber?.coerceAtLeast(0) ?: 0}"
                )
                val uri = sourceUri
                if (uri == null) {
                    errorListener?.invoke(this@PersonalPcmPlayer, error.errorCode, 0)
                    return
                }
                val position = engine.currentPosition.coerceAtLeast(0L)
                val wasPlaying = engine.playWhenReady
                val native = android.media.MediaPlayer()
                fallback = native
                AppDiagnostics.record("visualizer", "native_fallback")
                android.util.Log.w("PersonalPcmPlayer", "Native fallback has no PCM spectrum tap")
                engine.stop()
                PersonalPcmSpectrum.clear()
                try {
                    nativeAttributes?.let { native.setAudioAttributes(it) }
                    native.setOnPreparedListener {
                        if (!released && fallback === native) {
                            if (position > 0) native.seekTo(position.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                            if (!ready) {
                                ready = true
                                preparedListener?.invoke(this@PersonalPcmPlayer)
                            } else if (playRequested || wasPlaying) native.start()
                        }
                    }
                    native.setOnCompletionListener { if (!released) completionListener?.invoke(this@PersonalPcmPlayer) }
                    native.setOnErrorListener { _, what, extra ->
                        android.util.Log.e("PersonalPcmPlayer", "Native playback failed: $what/$extra")
                        errorListener?.invoke(this@PersonalPcmPlayer, what, extra) ?: true
                    }
                    native.setDataSource(appContext, uri)
                    native.prepareAsync()
                } catch (failure: Exception) {
                    android.util.Log.e("PersonalPcmPlayer", "Fallback failed", failure)
                    errorListener?.invoke(this@PersonalPcmPlayer, error.errorCode, 0)
                }
            }
        })
    }
    val audioSessionId get() = fallback?.audioSessionId ?: engine.audioSessionId
    val duration get() = fallback?.let { runCatching { it.duration }.getOrDefault(0) } ?: engine.duration.takeIf { it > 0L }?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: localDurationMs
    val currentPosition get() = fallback?.let { runCatching { it.currentPosition }.getOrDefault(0) } ?: engine.currentPosition.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    val isPlaying get() = fallback?.let { runCatching { it.isPlaying }.getOrDefault(false) } ?: (engine.playWhenReady && engine.playbackState != Player.STATE_ENDED)
    fun setAudioAttributes(attributes: android.media.AudioAttributes) {
        nativeAttributes = attributes
        engine.setAudioAttributes(AudioAttributes.Builder().setUsage(attributes.usage).setContentType(attributes.contentType).build(), false)
    }
    fun setOnPreparedListener(listener: (PersonalPcmPlayer) -> Unit) { preparedListener = listener }
    fun setOnCompletionListener(listener: (PersonalPcmPlayer) -> Unit) { completionListener = listener }
    fun setOnErrorListener(listener: (PersonalPcmPlayer, Int, Int) -> Boolean) { errorListener = listener }
    fun setDataSource(source: String) {
        val uri = if (source.startsWith("/")) Uri.fromFile(File(source)) else Uri.parse(source)
        sourceUri = uri
        localDurationMs = 0
        if (uri.scheme == "file") {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                retriever.setDataSource(uri.path ?: source)
                localDurationMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt() ?: 0
            } catch (_: Exception) {
                // Media3 may still determine duration from the timeline.
            } finally {
                runCatching { retriever.release() }
            }
        }
        engine.setMediaItem(MediaItem.fromUri(uri))
    }
    fun prepareAsync() = engine.prepare()
    fun start() { playRequested = true; fallback?.let { it.start(); return }; engine.play() }
    fun pause() { playRequested = false; fallback?.let { it.pause(); return }; engine.pause() }
    fun seekTo(position: Int) { fallback?.let { it.seekTo(position); return }; engine.seekTo(position.toLong()) }
    fun stop() { playRequested = false; fallback?.let { runCatching { it.stop() }; return }; engine.stop() }
    fun release() { playRequested = false; released = true; fallback?.release(); fallback = null; engine.release(); PersonalPcmSpectrum.clear() }
}
