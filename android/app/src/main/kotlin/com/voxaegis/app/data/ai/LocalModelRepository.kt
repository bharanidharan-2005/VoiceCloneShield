package com.voxaegis.app.data.ai

import com.voxaegis.app.domain.audio.ModelInferenceEngine
import com.voxaegis.app.domain.audio.ModelRepository
import com.voxaegis.app.domain.model.ModelDescriptor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalModelRepository @Inject constructor(
    private val inferenceEngine: ModelInferenceEngine
) : ModelRepository {

    override suspend fun getLocalModelDescriptor(): ModelDescriptor {
        inferenceEngine.isReady()
        return inferenceEngine.descriptor
    }
}
