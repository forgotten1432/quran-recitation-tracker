package com.whispercppdemo.recorder

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

data class AudioSegmentEvent(
    val samples: FloatArray,
    val isSegmentFinal: Boolean,
)

/**
 * Low-latency 16 kHz mono recorder with adaptive energy-based utterance segmentation.
 *
 * - Emits live partial snapshots every ~750 ms while speech is active so UI words reveal quickly.
 * - Finalizes and resets the active audio buffer after ~800 ms of silence (pause between ayahs
 *   or breaths), keeping inference fast (<100 ms) even across long multi-ayah recitations.
 * - Caps any uninterrupted breath at 14 s by splitting at the quietest recent frame.
 */
data class RecorderConfig(
    val pauseFrames: Int = 12,
    val preferVoiceRecognition: Boolean = false,
)

class Recorder {
    private val scope: CoroutineScope = CoroutineScope(
        Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    )
    private var thread: AudioRecordThread? = null

    suspend fun startRecording(
        config: RecorderConfig = RecorderConfig(),
        onSegment: (AudioSegmentEvent) -> Unit,
        onLevel: (Float) -> Unit,
        onError: (Exception) -> Unit,
    ) = withContext(scope.coroutineContext) {
        thread?.stopRecording()
        thread?.join(500)
        val newThread = AudioRecordThread(config, onSegment, onLevel, onError)
        thread = newThread
        newThread.start()
    }

    suspend fun stopRecording() = withContext(scope.coroutineContext) {
        thread?.stopRecording()
        @Suppress("BlockingMethodInNonBlockingContext")
        thread?.join(2000)
        thread = null
    }
}

private class AudioRecordThread(
    private val config: RecorderConfig,
    private val onSegment: (AudioSegmentEvent) -> Unit,
    private val onLevel: (Float) -> Unit,
    private val onError: (Exception) -> Unit,
) : Thread("QuranAudioRecorder") {

    private val quit = AtomicBoolean(false)

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(bufferSize: Int): AudioRecord {
        val sources = if (config.preferVoiceRecognition) {
            intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
        } else {
            intArrayOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION)
        }
        for (source in sources) {
            val candidate = AudioRecord(
                source,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
            if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            candidate.release()
        }
        throw IllegalStateException("Mikrofon başlatılamadı (AudioRecord hazırlanamadı).")
    }

    override fun run() {
        var audioRecord: AudioRecord? = null
        try {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) {
                throw IllegalStateException("Cihaz 16 kHz mono ses kaydını desteklemiyor.")
            }
            val bufferSize = maxOf(minBuf * 4, FRAME_SAMPLES * 8)
            audioRecord = createAudioRecord(bufferSize)
            audioRecord.startRecording()

            val readBuf = ShortArray(FRAME_SAMPLES)
            var active = FloatArray(SAMPLE_RATE * 16)
            var activeLen = 0
            val frameRmsHistory = ArrayList<Float>(180)

            var noiseFloor = 0.006f
            var voicedFrames = 0
            var silentFramesAfterVoice = 0
            var framesSinceLiveEmit = 0

            fun appendToActive(samples: FloatArray, count: Int) {
                if (activeLen + count > active.size) {
                    active = active.copyOf(maxOf(active.size * 2, activeLen + count))
                }
                System.arraycopy(samples, 0, active, activeLen, count)
                activeLen += count
            }

            fun resetWithPreRoll() {
                val keep = minOf(activeLen, PRE_ROLL_SAMPLES)
                if (keep > 0 && activeLen > keep) {
                    System.arraycopy(active, activeLen - keep, active, 0, keep)
                }
                activeLen = keep
                frameRmsHistory.clear()
                voicedFrames = 0
                silentFramesAfterVoice = 0
                framesSinceLiveEmit = 0
            }

            val floatFrame = FloatArray(FRAME_SAMPLES)

            while (!quit.get()) {
                val read = audioRecord.read(readBuf, 0, FRAME_SAMPLES)
                if (read < 0) {
                    throw IllegalStateException("Mikrofon okuma hatası: $read")
                }
                if (read == 0) continue

                var sumSq = 0.0
                for (i in 0 until read) {
                    val v = (readBuf[i] / 32768.0f).coerceIn(-1f, 1f)
                    floatFrame[i] = v
                    sumSq += v * v
                }
                val rms = sqrt(sumSq / read).toFloat()
                // Smooth normalized UI meter in 0..1
                onLevel((rms * 7.5f).coerceIn(0f, 1f))

                val voiceThreshold = maxOf(0.010f, noiseFloor * 2.0f)
                val isVoiced = rms >= voiceThreshold

                if (!isVoiced) {
                    noiseFloor = (noiseFloor * 0.96f + rms * 0.04f).coerceIn(0.003f, 0.035f)
                }

                appendToActive(floatFrame, read)
                frameRmsHistory.add(rms)

                if (isVoiced) {
                    voicedFrames++
                    silentFramesAfterVoice = 0
                    framesSinceLiveEmit++
                } else if (voicedFrames > 0) {
                    silentFramesAfterVoice++
                    framesSinceLiveEmit++
                } else {
                    // Pure silence before speech started: trim to pre-roll so the first syllable
                    // is preserved without accumulating dead air.
                    if (activeLen > PRE_ROLL_SAMPLES * 2) {
                        resetWithPreRoll()
                    }
                }

                // 1) Pause detected after meaningful speech -> finalize this utterance segment.
                if (voicedFrames >= MIN_VOICED_FRAMES && silentFramesAfterVoice >= config.pauseFrames.coerceIn(6, 25)) {
                    onSegment(AudioSegmentEvent(active.copyOf(activeLen), isSegmentFinal = true))
                    activeLen = 0
                    frameRmsHistory.clear()
                    voicedFrames = 0
                    silentFramesAfterVoice = 0
                    framesSinceLiveEmit = 0
                    continue
                }

                // 2) Uninterrupted long breath safety cap -> split at quietest frame in last 3 s.
                if (activeLen >= MAX_SEGMENT_SAMPLES && voicedFrames >= MIN_VOICED_FRAMES) {
                    val totalFrames = frameRmsHistory.size
                    val lookback = minOf(30, totalFrames / 2)
                    var quietOffset = 1
                    var quietVal = Float.MAX_VALUE
                    for (offset in 1..lookback) {
                        val energy = frameRmsHistory[totalFrames - offset]
                        if (energy < quietVal) {
                            quietVal = energy
                            quietOffset = offset
                        }
                    }
                    val tailSamples = minOf(activeLen, quietOffset * FRAME_SAMPLES)
                    val splitPoint = (activeLen - tailSamples).coerceAtLeast(FRAME_SAMPLES)
                    onSegment(AudioSegmentEvent(active.copyOf(splitPoint), isSegmentFinal = true))

                    if (tailSamples > 0) {
                        System.arraycopy(active, splitPoint, active, 0, tailSamples)
                    }
                    activeLen = tailSamples
                    val dropCount = (totalFrames - quietOffset).coerceAtMost(frameRmsHistory.size)
                    if (dropCount > 0) {
                        frameRmsHistory.subList(0, dropCount).clear()
                    }
                    voicedFrames = minOf(voicedFrames, quietOffset)
                    silentFramesAfterVoice = 0
                    framesSinceLiveEmit = 0
                    continue
                }

                // 3) Live partial emission while speaking (~800 ms cadence).
                if (voicedFrames >= LIVE_MIN_VOICED_FRAMES && framesSinceLiveEmit >= LIVE_EMIT_FRAMES) {
                    framesSinceLiveEmit = 0
                    onSegment(AudioSegmentEvent(active.copyOf(activeLen), isSegmentFinal = false))
                }
            }

            audioRecord.stop()
            onLevel(0f)
            if (voicedFrames >= MIN_STOP_VOICED_FRAMES && activeLen >= FRAME_SAMPLES * 2) {
                onSegment(AudioSegmentEvent(active.copyOf(activeLen), isSegmentFinal = true))
            }
        } catch (e: Exception) {
            onLevel(0f)
            onError(e)
        } finally {
            runCatching { audioRecord?.release() }
        }
    }

    fun stopRecording() {
        quit.set(true)
    }

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val FRAME_MS = 100
        private const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000 // 1600 samples
        private const val PRE_ROLL_SAMPLES = SAMPLE_RATE * 300 / 1000 // 300 ms
        private const val MAX_SEGMENT_SAMPLES = SAMPLE_RATE * 16 // 16 s
        private const val MIN_VOICED_FRAMES = 3 // 300 ms
        private const val MIN_STOP_VOICED_FRAMES = 2 // 200 ms
        private const val LIVE_MIN_VOICED_FRAMES = 3 // 300 ms
        private const val LIVE_EMIT_FRAMES = 8 // ~800 ms
        private const val PAUSE_FRAMES = 12 // ~1.2 s pause ends segment
    }
}
