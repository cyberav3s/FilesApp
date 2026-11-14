package com.cyberav3s.feature.image.impl

enum class EditFilter { Original, Vivid, Mono, Warm, Cool, Fade }

object ColorMath {
    fun identity() = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

    fun saturation(s: Float): FloatArray {
        val r = 0.213f; val g = 0.715f; val b = 0.072f; val i = 1f - s
        return floatArrayOf(
            r * i + s, g * i, b * i, 0f, 0f,
            r * i, g * i + s, b * i, 0f, 0f,
            r * i, g * i, b * i + s, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    fun contrast(c: Float): FloatArray {
        val t = (1f - c) * 128f
        return floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)
    }

    fun brightness(offset: Float) = floatArrayOf(1f, 0f, 0f, 0f, offset, 0f, 1f, 0f, 0f, offset, 0f, 0f, 1f, 0f, offset, 0f, 0f, 0f, 1f, 0f)

    fun channels(r: Float, g: Float, b: Float, ro: Float = 0f, go: Float = 0f, bo: Float = 0f) =
        floatArrayOf(r, 0f, 0f, 0f, ro, 0f, g, 0f, 0f, go, 0f, 0f, b, 0f, bo, 0f, 0f, 0f, 1f, 0f)

    fun concat(first: FloatArray, then: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (i in 0 until 4) {
            for (j in 0 until 5) {
                var sum = 0f
                for (k in 0 until 4) sum += then[i * 5 + k] * first[k * 5 + j]
                if (j == 4) sum += then[i * 5 + 4]
                out[i * 5 + j] = sum
            }
        }
        return out
    }

    fun forFilter(f: EditFilter): FloatArray = when (f) {
        EditFilter.Original -> identity()
        EditFilter.Vivid -> concat(saturation(1.4f), contrast(1.1f))
        EditFilter.Mono -> saturation(0f)
        EditFilter.Warm -> channels(1.08f, 1.0f, 0.9f, ro = 8f)
        EditFilter.Cool -> channels(0.92f, 1.0f, 1.1f, bo = 8f)
        EditFilter.Fade -> concat(concat(saturation(0.85f), contrast(0.85f)), brightness(18f))
    }

    fun build(brightness01: Float, contrast01: Float, saturation01: Float, filter: EditFilter): FloatArray {
        val adjust = concat(concat(saturation(saturation01 * 2f), contrast(0.5f + contrast01)), brightness((brightness01 - 0.5f) * 2f * 80f))
        return concat(forFilter(filter), adjust)
    }
}
