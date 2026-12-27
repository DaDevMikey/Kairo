package com.kairo.agent.engine

import android.content.Context
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure-Kotlin, 100% offline lightweight text embedder using L2-normalized
 * hashed word + character trigram feature vectors. Avoids network downloads
 * and unaligned native `.so` libraries while keeping semantic similarity fast.
 */
class EmbeddingEngine(@Suppress("UNUSED_PARAMETER") context: Context) {

    suspend fun initialize() = Unit

    suspend fun getEmbedding(text: String): FloatArray? {
        val cleaned = text.trim().lowercase(Locale.ROOT)
        if (cleaned.isEmpty()) return null
        val vector = FloatArray(VECTOR_DIM)
        val tokens = WORD_REGEX.findAll(cleaned).map { it.value }.toList()
        if (tokens.isEmpty()) return null

        for (token in tokens) {
            val wordIdx = positiveHash("w:$token") % VECTOR_DIM
            vector[wordIdx] += 1.0f
            if (token.length >= 3) {
                for (i in 0..token.length - 3) {
                    val tri = token.substring(i, i + 3)
                    val triIdx = positiveHash("t:$tri") % VECTOR_DIM
                    vector[triIdx] += 0.35f
                }
            }
        }

        var normSq = 0f
        for (v in vector) normSq += v * v
        if (normSq <= 0f) return null
        val invNorm = 1f / sqrt(normSq)
        for (i in vector.indices) vector[i] *= invNorm
        return vector
    }

    fun close() = Unit

    private fun positiveHash(value: String): Int =
        abs(value.hashCode().let { if (it == Int.MIN_VALUE) 0 else it })

    companion object {
        private const val VECTOR_DIM = 256
        private val WORD_REGEX = Regex("""[\p{L}\p{N}]+""")

        fun cosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
            if (v1.size != v2.size || v1.isEmpty()) return 0f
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
            val buffer = ByteBuffer.allocate(array.size * 4)
            for (value in array) buffer.putFloat(value)
            return buffer.array()
        }

        fun byteArrayToFloatArray(array: ByteArray): FloatArray {
            if (array.isEmpty()) return FloatArray(0)
            val buffer = ByteBuffer.wrap(array)
            val floatArray = FloatArray(array.size / 4)
            for (i in floatArray.indices) floatArray[i] = buffer.float
            return floatArray
        }
    }
}
