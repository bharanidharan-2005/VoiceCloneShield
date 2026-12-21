package com.voxaegis.app.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.voxaegis.app.domain.audio.ModelInferenceEngine
import com.voxaegis.app.domain.model.ModelDescriptor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OnnxAasistInferenceEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : ModelInferenceEngine {

    private val sessionMutex = Mutex()
    @Volatile
    private var env: OrtEnvironment? = null
    @Volatile
    private var session: OrtSession? = null
    @Volatile
    private var cachedAssetBytes: Long = 0L

    override val descriptor: ModelDescriptor
        get() = ModelDescriptor(
            id = MODEL_ID,
            name = MODEL_NAME,
            version = MODEL_VERSION,
            architecture = MODEL_ARCH,
            expectedSampleRate = 16_000,
            expectedWindowSamples = WINDOW_SAMPLES,
            expectedHopSamples = 16_000,
            isBundledAssetReady = hasBundledAsset(),
            runtimeName = "ONNX Runtime Mobile (CPU)",
            fileSizeBytes = cachedAssetBytes
        )

    private fun hasBundledAsset(): Boolean {
        return runCatching {
            context.assets.open(MODEL_ASSET_PATH).use { stream ->
                val available = stream.available().toLong()
                if (available > 0L) cachedAssetBytes = available
            }
            true
        }.getOrDefault(false)
    }

    private suspend fun ensureSession(): OrtSession = sessionMutex.withLock {
        session?.let { return it }
        val ortEnv = env ?: OrtEnvironment.getEnvironment().also { env = it }
        val modelBytes = context.assets.open(MODEL_ASSET_PATH).use { it.readBytes() }
        cachedAssetBytes = modelBytes.size.toLong()
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        return ortEnv.createSession(modelBytes, opts).also { session = it }
    }

    override suspend fun isReady(): Boolean = withContext(Dispatchers.IO) {
        hasBundledAsset() && runCatching { ensureSession(); true }.getOrDefault(false)
    }

    override suspend fun runWindowInference(windowSamples64600: FloatArray): Pair<Float, Float> =
        withContext(Dispatchers.Default) {
            require(windowSamples64600.size == WINDOW_SAMPLES) {
                "AASIST ONNX expects exactly $WINDOW_SAMPLES samples, got ${windowSamples64600.size}."
            }
            val activeSession = ensureSession()
            val ortEnv = env ?: OrtEnvironment.getEnvironment()

            val shape = longArrayOf(1L, WINDOW_SAMPLES.toLong())
            val floatBuf = FloatBuffer.wrap(windowSamples64600)
            OnnxTensor.createTensor(ortEnv, floatBuf, shape).use { inputTensor ->
                activeSession.run(mapOf(INPUT_NAME to inputTensor)).use { outputs ->
                    val logitsValue = outputs[OUTPUT_LOGITS_NAME]
                        .orElseThrow { IllegalStateException("Missing '$OUTPUT_LOGITS_NAME' output from AASIST ONNX.") }
                    @Suppress("UNCHECKED_CAST")
                    val logitsArray = logitsValue.value as Array<FloatArray>
                    val row = logitsArray.firstOrNull()
                        ?: throw IllegalStateException("Empty logits returned from AASIST ONNX.")
                    val spoofLogit = row[0]
                    val bonafideLogit = row[1]
                    spoofLogit to bonafideLogit
                }
            }
        }

    companion object {
        const val MODEL_ASSET_PATH = "models/aasist.onnx"
        const val MODEL_ID = "aasist-onnx-v1"
        const val MODEL_NAME = "AASIST (clovaai/aasist ONNX Opset 17)"
        const val MODEL_VERSION = "aasist-asvspoof2019-la-v1"
        const val MODEL_ARCH = "SincNet + RawNet2 + Heterogeneous Spectro-Temporal GAT"
        const val INPUT_NAME = "waveform_16k"
        const val OUTPUT_LOGITS_NAME = "logits"
        const val WINDOW_SAMPLES = 64_600
    }
}
