package com.whispercppdemo.asr

import android.content.res.AssetManager
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineZipformerCtcModelConfig
import com.whispercpp.whisper.WhisperCpuConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

private const val TAG = "QuranRecognizer"

/**
 * Thread-safe wrapper around sherpa-onnx OfflineRecognizer configured for
 * Abdou/quran-asr-small (33M Conformer-CTC INT8 ONNX, Uthmani Arabic letters).
 */
class QuranRecognizer private constructor(
    private var recognizer: OfflineRecognizer?,
) {
    private val executor = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(executor.asCoroutineDispatcher())

    suspend fun transcribe(samples: FloatArray, sampleRate: Int = 16000): String =
        withContext(scope.coroutineContext) {
            val rec = recognizer ?: return@withContext ""
            if (samples.isEmpty()) return@withContext ""
            val stream = rec.createStream()
            try {
                stream.acceptWaveform(samples, sampleRate)
                rec.decode(stream)
                val raw = rec.getResult(stream).text
                raw.replace("▁", " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
            } finally {
                stream.release()
            }
        }

    suspend fun release() = withContext(scope.coroutineContext) {
        recognizer?.release()
        recognizer = null
        executor.shutdown()
    }

    companion object {
        private const val MODEL_ASSET = "models/quran-asr-small.int8.onnx"
        private const val TOKENS_ASSET = "models/tokens.txt"

        fun createFromAssets(assetManager: AssetManager): QuranRecognizer {
            val numThreads = WhisperCpuConfig.preferredThreadCount.coerceIn(2, 4)
            Log.i(TAG, "Initializing sherpa-onnx quran-asr-small with $numThreads threads")
            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(
                    sampleRate = 16000,
                    featureDim = 80,
                ),
                modelConfig = OfflineModelConfig(
                    zipformerCtc = OfflineZipformerCtcModelConfig(model = MODEL_ASSET),
                    tokens = TOKENS_ASSET,
                    numThreads = numThreads,
                    debug = false,
                    provider = "cpu",
                ),
                decodingMethod = "greedy_search",
            )
            val recognizer = OfflineRecognizer(assetManager = assetManager, config = config)
            return QuranRecognizer(recognizer)
        }
    }
}
