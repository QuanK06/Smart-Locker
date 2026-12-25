package vn.edu.smartlocker.util

import kotlin.math.sqrt

object FaceMath {
    const val DEFAULT_THRESHOLD = 0.42f // Hiệu chỉnh ưu tiên giảm FAR
    const val EMBEDDING_DIM = 128

    fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) sumSq += (v * v).toDouble()
        val norm = sqrt(sumSq).toFloat().coerceAtLeast(1e-6f)
        return FloatArray(vec.size) { i -> vec[i] / norm }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size && a.isNotEmpty()) { "Kích thước vector không khớp" }
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += (a[i] * b[i]).toDouble()
            normA += (a[i] * a[i]).toDouble()
            normB += (b[i] * b[i]).toDouble()
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0.0) 0f else (dot / denom).toFloat()
    }

    fun averageAndNormalize(samples: List<FloatArray>): FloatArray {
        require(samples.isNotEmpty()) { "Cần ít nhất 1 vector mẫu" }
        val dim = samples.first().size
        val sum = FloatArray(dim)
        for (s in samples) {
            require(s.size == dim) { "Vector mẫu không đồng nhất kích thước" }
            val n = l2Normalize(s)
            for (i in 0 until dim) sum[i] += n[i]
        }
        return l2Normalize(sum)
    }

    fun isMatch(probe: FloatArray, enrolled: List<Float>, threshold: Float = DEFAULT_THRESHOLD): Boolean {
        if (probe.size != EMBEDDING_DIM || enrolled.size != EMBEDDING_DIM) return false
        return cosineSimilarity(probe, enrolled.toFloatArray()) >= threshold
    }
}
