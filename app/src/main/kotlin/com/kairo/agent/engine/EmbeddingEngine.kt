package com.kairo.agent.engine

import android.content.Context
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.text.textembedder.TextEmbedder
import com.google.mediapipe.tasks.text.textembedder.TextEmbedder.TextEmbedderOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import kotlin.math.sqrt

class EmbeddingEngine(private val context: Context) {

    private var embedder: TextEmbedder? = null

    // We use a small universal sentence encoder from MediaPipe, or a downloaded MiniLM.
    // For simplicity, we will download a known mediapipe compatible TFLite text embedder model.
    private val modelUrl = "https://storage.googleapis.com/mediapipe-models/text_embedder/universal_sentence_encoder/float32/1/universal_sentence_encoder.tflite"
    private val modelFile = File(context.filesDir, "universal_sentence_encoder.tflite")

    suspend fun initialize() {
        if (embedder != null) return
        withContext(Dispatchers.IO) {
            if (!modelFile.exists()) {
                downloadModel()
            }
            val baseOptions = BaseOptions.builder().setModelAssetPath(modelFile.absolutePath).build()
            val options = TextEmbedderOptions.builder().setBaseOptions(baseOptions).build()
            embedder = TextEmbedder.createFromOptions(context, options)
        }
    }

    private fun downloadModel() {
        try {
            val connection = URL(modelUrl).openConnection()
            connection.connect()
            connection.getInputStream().use { input ->
                modelFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } catch (e: Exception) {
            if (modelFile.exists()) {
                modelFile.delete()
            }
            throw e
        }
    }

    suspend fun getEmbedding(text: String): FloatArray? = withContext(Dispatchers.Default) {
        if (embedder == null) {
            initialize()
        }
        val result = embedder?.embed(text)
        val floatArray = result?.embeddingResult()?.embeddings()?.firstOrNull()?.floatEmbedding()
        return@withContext floatArray
    }

    fun close() {
        embedder?.close()
        embedder = null
    }

    companion object {
        fun cosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
            if (v1.size != v2.size) return 0f
            var dotProduct = 0f
            var normA = 0f
            var normB = 0f
            for (i in v1.indices) {
                dotProduct += v1[i] * v2[i]
                normA += v1[i] * v1[i]
                normB += v2[i] * v2[i]
            }
            if (normA == 0f || normB == 0f) return 0f
            return dotProduct / (sqrt(normA) * sqrt(normB))
        }

        fun floatArrayToByteArray(array: FloatArray): ByteArray {
            val buffer = java.nio.ByteBuffer.allocate(array.size * 4)
            for (value in array) {
                buffer.putFloat(value)
            }
            return buffer.array()
        }

        fun byteArrayToFloatArray(array: ByteArray): FloatArray {
            val buffer = java.nio.ByteBuffer.wrap(array)
            val floatArray = FloatArray(array.size / 4)
            for (i in floatArray.indices) {
                floatArray[i] = buffer.float
            }
            return floatArray
        }
    }
}
