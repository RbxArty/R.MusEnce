package ru.rbarty.ymusence.media

import android.content.Context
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
    @Volatile var levels = List(32) { 0.035f }
    fun clear() { levels = List(32) { 0.035f } }
}

@UnstableApi
private class SpectrumProcessor : BaseAudioProcessor() {
    private val samples = DoubleArray(1024)
    private var count = 0
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    private var lastAnalysisNs = 0L
    override fun queueInput(inputBuffer: ByteBuffer) {
        // Spectrum analysis must never interrupt the audio pipeline.
        try {
        val now = System.nanoTime()
        if (now - lastAnalysisNs >= 45_000_000L) {
        val copy = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        while (copy.remaining() >= channels * 2) {
            var sample = 0.0
            repeat(channels) { sample += copy.short / 32768.0 }
            samples[count++] = sample / channels
            if (count == samples.size) {
                val n = samples.size
                val real = DoubleArray(n) { samples[it] * (0.5 - 0.5 * cos(2 * PI * it / (n - 1))) }
                val imag = DoubleArray(n)
                var j = 0
                for (i in 1 until n) {
                    var bit = n shr 1
                    while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                    j = j xor bit
                    if (i < j) { val t = real[i]; real[i] = real[j]; real[j] = t }
                }
                var len = 2
                while (len <= n) {
                    for (i in 0 until n step len) {
                        for (k in 0 until len / 2) {
                            val angle = -2 * PI * k / len
                            val a = i + k
                            val b = a + len / 2
                            val r = real[b] * cos(angle) - imag[b] * sin(angle)
                            val q = real[b] * sin(angle) + imag[b] * cos(angle)
                            real[b] = real[a] - r; imag[b] = imag[a] - q
                            real[a] += r; imag[a] += q
                        }
                    }
                    len *= 2
                }
                PersonalPcmSpectrum.levels = List(32) { index ->
                    val low = 511.0.pow(index / 32.0).toInt().coerceIn(1, 511)
                    val high = 511.0.pow((index + 1) / 32.0).toInt().coerceIn(low + 1, 512)
                    val peak = (low until high).maxOf { hypot(real[it], imag[it]) / n }
                    (ln(1 + peak * 150) / ln(25.0)).toFloat().coerceIn(0.035f, 0.95f)
                }
                count = 0
                lastAnalysisNs = now
                break
            }
        }
        }
        } catch (error: Exception) {
            count = 0
            android.util.Log.w("PersonalPcmPlayer", "Spectrum analysis failed", error)
        }
        replaceOutputBuffer(inputBuffer.remaining()).put(inputBuffer).flip()
    }
    override fun onFlush() { count = 0; lastAnalysisNs = 0L; PersonalPcmSpectrum.clear() }
}

@UnstableApi
internal class PersonalPcmPlayer(context: Context) {
    private val processor = SpectrumProcessor()
    private val engine = ExoPlayer.Builder(context, object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(processor)).build()
    }).build()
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
                android.util.Log.e("PersonalPcmPlayer", "Media3 playback failed", error)
                val uri = sourceUri
                if (uri == null) {
                    errorListener?.invoke(this@PersonalPcmPlayer, error.errorCode, 0)
                    return
                }
                val position = engine.currentPosition.coerceAtLeast(0L)
                val wasPlaying = engine.playWhenReady
                val native = android.media.MediaPlayer()
                fallback = native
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
    val duration get() = fallback?.let { runCatching { it.duration }.getOrDefault(0) } ?: engine.duration.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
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
        engine.setMediaItem(MediaItem.fromUri(uri))
    }
    fun prepareAsync() = engine.prepare()
    fun start() { playRequested = true; fallback?.let { it.start(); return }; engine.play() }
    fun pause() { playRequested = false; fallback?.let { it.pause(); return }; engine.pause() }
    fun seekTo(position: Int) { fallback?.let { it.seekTo(position); return }; engine.seekTo(position.toLong()) }
    fun stop() { playRequested = false; fallback?.let { runCatching { it.stop() }; return }; engine.stop() }
    fun release() { playRequested = false; released = true; fallback?.release(); fallback = null; engine.release(); PersonalPcmSpectrum.clear() }
}
