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

class Recorder {
    private val scope: CoroutineScope = CoroutineScope(
        Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    )
    private var recorder: AudioRecordThread? = null

    suspend fun startRecording(onAudioUpdate: (FloatArray) -> Unit, onError: (Exception) -> Unit) = withContext(scope.coroutineContext) {
        recorder = AudioRecordThread(onAudioUpdate, onError)
        recorder?.start()
    }

    suspend fun stopRecording(): FloatArray = withContext(scope.coroutineContext) {
        recorder?.stopRecording()
        @Suppress("BlockingMethodInNonBlockingContext")
        recorder?.join()
        val audio = recorder?.audioSnapshot() ?: FloatArray(0)
        recorder = null
        audio
    }
}

private class AudioRecordThread(
    private val onAudioUpdate: (FloatArray) -> Unit,
    private val onError: (Exception) -> Unit
) :
    Thread("AudioRecorder") {
    private var quit = AtomicBoolean(false)
    private val allData = mutableListOf<Short>()

    @Synchronized
    fun audioSnapshot(): FloatArray = FloatArray(allData.size) { (allData[it] / 32767.0f).coerceIn(-1f, 1f) }

    @SuppressLint("MissingPermission")
    override fun run() {
        try {
            val bufferSize = AudioRecord.getMinBufferSize(
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ) * 4
            val buffer = ShortArray(bufferSize / 2)

            val audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            try {
                audioRecord.startRecording()

                var samplesSinceUpdate = 0
                val updateEverySamples = 16000 * 3

                while (!quit.get()) {
                    val read = audioRecord.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        synchronized(this) {
                            for (i in 0 until read) allData.add(buffer[i])
                        }
                        samplesSinceUpdate += read
                        if (samplesSinceUpdate >= updateEverySamples) {
                            samplesSinceUpdate = 0
                            onAudioUpdate(audioSnapshot())
                        }
                    } else {
                        throw java.lang.RuntimeException("audioRecord.read returned $read")
                    }
                }

                audioRecord.stop()
                onAudioUpdate(audioSnapshot())
            } finally {
                audioRecord.release()
            }
        } catch (e: Exception) {
            onError(e)
        }
    }

    fun stopRecording() {
        quit.set(true)
    }
}
