package com.cyberav3s.core.media

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class EqPreset { Flat, Bass, Vocal, Rock, Custom }

data class EqState(
    val available: Boolean = false,
    val preset: EqPreset = EqPreset.Flat,
    val levels: List<Int> = emptyList(),
    val minLevel: Int = -1500,
    val maxLevel: Int = 1500,
    val labels: List<String> = emptyList(),
    val bassBoost: Boolean = false,
)

@Singleton
class AudioEffects @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("audio_effects", Context.MODE_PRIVATE)
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null

    private val _state = MutableStateFlow(
        EqState(
            preset = runCatching { EqPreset.valueOf(prefs.getString("preset", null).orEmpty()) }.getOrDefault(EqPreset.Flat),
            bassBoost = prefs.getBoolean("bass", false),
        ),
    )
    val state: StateFlow<EqState> = _state.asStateFlow()

    fun attach(sessionId: Int) {
        release()
        if (sessionId == 0 || sessionId == -1) return
        try {
            val e = Equalizer(0, sessionId).apply { enabled = true }
            eq = e
            bass = runCatching { BassBoost(0, sessionId).apply { enabled = true } }.getOrNull()
            val range = e.bandLevelRange
            val n = e.numberOfBands.toInt()
            val labels = (0 until n).map { label(e.getCenterFreq(it.toShort()) / 1000) }
            val st = _state.value
            val levels = if (st.preset == EqPreset.Custom) savedCustom(n) else presetLevels(st.preset, n, range[0].toInt(), range[1].toInt())
            _state.value = st.copy(available = true, levels = levels, minLevel = range[0].toInt(), maxLevel = range[1].toInt(), labels = labels)
            push()
        } catch (_: Exception) {
            _state.update { it.copy(available = false) }
        }
    }

    fun setPreset(preset: EqPreset) {
        _state.update { st ->
            if (!st.available) return@update st
            val levels = if (preset == EqPreset.Custom) savedCustom(st.levels.size) else presetLevels(preset, st.levels.size, st.minLevel, st.maxLevel)
            st.copy(preset = preset, levels = levels)
        }
        prefs.edit().putString("preset", _state.value.preset.name).apply()
        push()
    }

    fun setBandLevel(band: Int, level: Int) {
        _state.update { st ->
            if (band !in st.levels.indices) st
            else st.copy(preset = EqPreset.Custom, levels = st.levels.toMutableList().also { it[band] = level.coerceIn(st.minLevel, st.maxLevel) })
        }
        prefs.edit().putString("preset", EqPreset.Custom.name).putString("custom", _state.value.levels.joinToString(",")).apply()
        push()
    }

    fun setBassBoost(on: Boolean) {
        _state.update { it.copy(bassBoost = on) }
        prefs.edit().putBoolean("bass", on).apply()
        push()
    }

    private fun push() {
        val st = _state.value
        runCatching { eq?.let { e -> st.levels.forEachIndexed { i, l -> e.setBandLevel(i.toShort(), l.toShort()) } } }
        runCatching { bass?.setStrength(if (st.bassBoost) 800 else 0) }
    }

    private fun release() {
        runCatching { eq?.release() }; runCatching { bass?.release() }
        eq = null; bass = null
    }

    private fun savedCustom(n: Int): List<Int> {
        val saved = prefs.getString("custom", null)?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty()
        return if (saved.size == n) saved else List(n) { 0 }
    }

    private fun label(hz: Int): String = if (hz >= 1000) "%s%s".format((hz / 100) / 10.0, "k").replace(".0k", "k") else hz.toString()

    internal companion object {
        private val shapes = mapOf(
            EqPreset.Flat to floatArrayOf(0f, 0f, 0f, 0f, 0f),
            EqPreset.Bass to floatArrayOf(0.55f, 0.35f, 0f, 0f, 0f),
            EqPreset.Vocal to floatArrayOf(-0.2f, 0f, 0.35f, 0.3f, 0f),
            EqPreset.Rock to floatArrayOf(0.4f, 0.2f, -0.2f, 0.25f, 0.4f),
        )

        fun presetLevels(preset: EqPreset, bands: Int, min: Int, max: Int): List<Int> {
            val shape = shapes[preset] ?: return List(bands) { 0 }
            return List(bands) { i ->
                val src = if (bands <= 1) 0 else (i * (shape.size - 1).toFloat() / (bands - 1)).roundToInt()
                val g = shape[src]
                (if (g >= 0) g * max else -g * min).roundToInt().coerceIn(min, max)
            }
        }
    }
}
