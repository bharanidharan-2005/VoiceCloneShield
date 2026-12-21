package com.voxaegis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voxaegis.app.data.ai.OnnxAasistInferenceEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class AasistOnnxInstrumentationTest {

    @Test
    fun bundledAasistOnnxModel_loadsAndProducesFiniteLogitsOnDevice() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = OnnxAasistInferenceEngine(context)

        assertTrue("Bundled aasist.onnx asset should initialize on device", engine.isReady())
        assertTrue(engine.descriptor.fileSizeBytes > 1_000_000L)

        val window = FloatArray(64_600) { i ->
            (0.25 * sin(2.0 * PI * 330.0 * i / 16_000.0)).toFloat()
        }
        val t0 = System.currentTimeMillis()
        val (spoofLogit, bonafideLogit) = engine.runWindowInference(window)
        val latencyMs = System.currentTimeMillis() - t0

        assertTrue(spoofLogit.isFinite())
        assertTrue(bonafideLogit.isFinite())
        assertTrue(latencyMs >= 0L)
    }
}
