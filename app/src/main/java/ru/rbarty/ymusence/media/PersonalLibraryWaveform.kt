package ru.rbarty.ymusence.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import ru.rbarty.ymusence.ui.LocalPlayerVisualizerEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.sqrt

internal object PersonalLibraryWaveformCache {
    private const val BAR_COUNT = 42
    private val cache = ConcurrentHashMap<String, List<Float>>()

    suspend fun load(context: Context, track: PersonalLibraryTrack, durationMs: Long): List<Float> =
        withContext(Dispatchers.IO) {
            cache[track.id]?.let { return@withContext it }
            val file = File(File(context.applicationContext.filesDir, "personal_media_library"), track.localFileName)
            if (!file.isFile) return@withContext emptyList()

            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            try {
                extractor.setDataSource(file.absolutePath)
                val audioTrack = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return@withContext emptyList()
                extractor.selectTrack(audioTrack)
                val inputFormat = extractor.getTrackFormat(audioTrack)
                val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext emptyList()
                val durationUs = (if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                    inputFormat.getLong(MediaFormat.KEY_DURATION)
                } else durationMs * 1_000L).coerceAtLeast(1L)

                val codec = MediaCodec.createDecoderByType(mime)
                decoder = codec
                codec.configure(inputFormat, null, null, 0)
                codec.start()

                val energy = DoubleArray(BAR_COUNT)
                val samples = LongArray(BAR_COUNT)
                val info = MediaCodec.BufferInfo()
                var inputFinished = false
                var outputFinished = false
                var outputFormat = inputFormat

                while (!outputFinished) {
                    currentCoroutineContext().ensureActive()
                    if (!inputFinished) {
                        val inputIndex = codec.dequeueInputBuffer(10_000)
                        if (inputIndex >= 0) {
                            val inputBuffer = codec.getInputBuffer(inputIndex)
                            if (inputBuffer == null) {
                                codec.queueInputBuffer(inputIndex, 0, 0, 0L, 0)
                            } else {
                                inputBuffer.clear()
                                val size = extractor.readSampleData(inputBuffer, 0)
                                if (size < 0) {
                                    codec.queueInputBuffer(
                                        inputIndex, 0, 0, 0L,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputFinished = true
                                } else {
                                    val timestamp = extractor.sampleTime.coerceAtLeast(0L)
                                    codec.queueInputBuffer(inputIndex, 0, size, timestamp, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    when (val outputIndex = codec.dequeueOutputBuffer(info, 10_000)) {
                        MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outputFormat = codec.outputFormat
                        else -> if (outputIndex >= 0) {
                            if (info.size > 0) {
                                val output = codec.getOutputBuffer(outputIndex)
                                if (output != null) {
                                    output.order(ByteOrder.nativeOrder())
                                    output.position(info.offset)
                                    output.limit(info.offset + info.size)
                                    val floatPcm = outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                        outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                                    val bytesPerSample = if (floatPcm) 4 else 2
                                    val channels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                                    val sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
                                    val frameBytes = bytesPerSample * channels
                                    val frameCount = info.size / frameBytes
                                    for (frame in 0 until frameCount) {
                                        val timeUs = info.presentationTimeUs + frame * 1_000_000L / sampleRate
                                        val bucket = ((timeUs.coerceAtLeast(0L) * BAR_COUNT) / durationUs)
                                            .toInt().coerceIn(0, BAR_COUNT - 1)
                                        var frameEnergy = 0.0
                                        repeat(channels) {
                                            val value = if (floatPcm) {
                                                abs(output.float).toDouble()
                                            } else {
                                                abs(output.short.toInt()).toDouble() / Short.MAX_VALUE
                                            }
                                            frameEnergy += value * value
                                        }
                                        energy[bucket] += frameEnergy / channels
                                        samples[bucket]++
                                    }
                                }
                            }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputFinished = true
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }

                val raw = energy.indices.map { index ->
                    if (samples[index] == 0L) 0f else sqrt(energy[index] / samples[index]).toFloat()
                }
                val peak = raw.maxOrNull() ?: 0f
                if (peak <= 0.0001f) return@withContext emptyList()
                val result = raw.map { (0.12f + (it / peak) * 0.88f).coerceIn(0.12f, 1f) }
                cache[track.id] = result
                result
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            } finally {
                runCatching { decoder?.stop() }
                runCatching { decoder?.release() }
                runCatching { extractor.release() }
            }
        }
}

@Composable
internal fun rememberPersonalLibraryWaveform(track: PersonalLibraryTrack, durationMs: Long): List<Float> {
    val context = LocalContext.current
    val enabled = LocalPlayerVisualizerEnabled.current
    var waveform by remember(track.id) { mutableStateOf(emptyList<Float>()) }
    LaunchedEffect(track.id, durationMs, enabled) {
        waveform = if (enabled) PersonalLibraryWaveformCache.load(context, track, durationMs) else emptyList()
    }
    return waveform
}
