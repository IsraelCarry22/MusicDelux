package com.musicdelux.player.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Build
import androidx.annotation.RequiresApi
import com.musicdelux.player.data.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Ecualizador gráfico propio de 5 o 10 bandas (±15 dB) con presets de la app,
 * refuerzo de graves, virtualizador, reverberación y amplificador de volumen.
 *
 * En Android 9+ el ecualizador usa DynamicsProcessing (bandas reales a 31 Hz…16 kHz);
 * en Android 8 se adapta la curva a las bandas que tenga el ecualizador del teléfono.
 */
class AudioEffectsManager(private val prefs: Prefs) {

    data class EqInfo(
        val bassSupported: Boolean,
        val virtualizerSupported: Boolean,
    )

    data class EqPreset(val key: String, val name: String, val gains10: List<Float>)

    private var dp: DynamicsProcessing? = null
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var reverb: PresetReverb? = null
    private var loudness: LoudnessEnhancer? = null
    private var sessionId = 0

    /** Lo asigna el servicio: conecta el efecto auxiliar (reverb) al reproductor. */
    var auxBinder: ((effectId: Int, sendLevel: Float) -> Unit)? = null

    private val _info = MutableStateFlow(EqInfo(bassSupported = true, virtualizerSupported = true))
    val info: StateFlow<EqInfo> = _info.asStateFlow()
    private val _enabled = MutableStateFlow(prefs.eqEnabled)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private val _mode = MutableStateFlow(prefs.eqBandMode.let { if (it == 5) 5 else 10 })
    val bandMode: StateFlow<Int> = _mode.asStateFlow()
    private val _preset = MutableStateFlow(prefs.eqPresetKey)
    val presetKey: StateFlow<String> = _preset.asStateFlow()
    private val _gains = MutableStateFlow(loadGains(_mode.value))
    /** Ganancia de cada banda en centésimas de dB (-1500..1500). */
    val gains: StateFlow<List<Int>> = _gains.asStateFlow()
    private val _bass = MutableStateFlow(prefs.bassStrength)
    val bassStrength: StateFlow<Int> = _bass.asStateFlow()
    private val _virt = MutableStateFlow(prefs.virtualizerStrength)
    val virtualizerStrength: StateFlow<Int> = _virt.asStateFlow()
    private val _reverb = MutableStateFlow(prefs.reverbPreset)
    val reverbPreset: StateFlow<Int> = _reverb.asStateFlow()
    private val _loud = MutableStateFlow(prefs.loudnessGain)
    val loudnessGain: StateFlow<Int> = _loud.asStateFlow()

    val frequencies: List<Int> get() = freqsFor(_mode.value)

    private fun loadGains(mode: Int): List<Int> {
        val saved = prefs.eqGains(mode.toString())
        if (saved.size == mode) return saved
        val p = PRESETS.firstOrNull { it.key == prefs.eqPresetKey } ?: PRESETS.first { it.key == "flat" }
        return presetGains(p, mode)
    }

    fun attach(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == sessionId) return
        release()
        sessionId = audioSessionId
        buildEqualizer()
        bass = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        virt = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        loudness = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
        reverb = runCatching { PresetReverb(0, 0) }.getOrNull()
        _info.value = EqInfo(
            bassSupported = bass?.strengthSupported == true,
            virtualizerSupported = virt?.strengthSupported == true,
        )
        applyAll()
    }

    /** Crea el motor del ecualizador para el número de bandas actual. */
    private fun buildEqualizer() {
        runCatching { dp?.release() }; dp = null
        runCatching { eq?.release() }; eq = null
        if (sessionId == 0) return
        if (Build.VERSION.SDK_INT >= 28) dp = buildDynamics(sessionId, _mode.value)
        if (dp == null) eq = runCatching { Equalizer(0, sessionId) }.getOrNull()
    }

    @RequiresApi(28)
    private fun buildDynamics(session: Int, bands: Int): DynamicsProcessing? = runCatching {
        val cfg = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
            true, bands, false, 0, false, 0, true,
        ).build()
        DynamicsProcessing(0, session, cfg)
    }.getOrNull()

    // ---- Automático por género: se aplica encima sin tocar lo que eligió el usuario ----
    private var autoGains: List<Int>? = null
    private val _autoPreset = MutableStateFlow<String?>(null)
    /** Preset que se está usando por el género de la canción (null = el del usuario). */
    val autoPreset: StateFlow<String?> = _autoPreset.asStateFlow()
    private var lastGenre: String? = null

    /** Llamar al cambiar de canción. */
    fun applyGenre(genre: String?) {
        lastGenre = genre
        val key = if (prefs.eqByGenre.value) presetForGenre(genre) else null
        if (key == _autoPreset.value && (key == null || autoGains?.size == _mode.value)) return
        _autoPreset.value = key
        autoGains = key?.let { k -> PRESETS.firstOrNull { it.key == k }?.let { presetGains(it, _mode.value) } }
        applyEq()
    }

    /** Al activar/desactivar la opción, se aplica a la canción actual. */
    fun refreshGenre() = applyGenre(lastGenre)

    private fun clearAuto() {
        if (autoGains == null) return
        autoGains = null; _autoPreset.value = null
    }

    private fun applyEq() {
        val on = _enabled.value
        val g = autoGains?.takeIf { it.size == _mode.value } ?: _gains.value
        val freqs = frequencies
        if (Build.VERSION.SDK_INT >= 28) dp?.let { d ->
            runCatching {
                val e = DynamicsProcessing.Eq(true, true, g.size)
                g.indices.forEach { i -> e.setBand(i, DynamicsProcessing.EqBand(true, cutoff(freqs, i), g[i] / 100f)) }
                d.setPreEqAllChannelsTo(e)
                // Antes se bajaba todo el volumen a la mitad del realce más alto, y por eso sonaba más bajo
                // que otros reproductores. Ahora no se resta nada y se suma una ganancia limpia
                // (menor cuanto más realce ya tenga la curva). El limitador solo toca los picos que
                // pasarían de 0 dB, así que no hay distorsión por saturación.
                val boost = (g.maxOrNull() ?: 0).coerceAtLeast(0) / 100f
                d.setInputGainAllChannelsTo((MAKEUP_DB - boost * 0.25f).coerceIn(0f, MAKEUP_DB))
                d.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 0.5f, 80f, 12f, -0.3f, 0f))
                d.enabled = on
            }
            return
        }
        eq?.let { e ->
            runCatching {
                val range = e.bandLevelRange
                val n = e.numberOfBands.toInt()
                for (b in 0 until n) {
                    val hz = e.getCenterFreq(b.toShort()) / 1000f
                    val v = curveAt(freqs, g, hz).roundToInt().coerceIn(range[0].toInt(), range[1].toInt())
                    e.setBandLevel(b.toShort(), v.toShort())
                }
                e.enabled = on
            }
        }
    }

    private fun applyAll() {
        val on = _enabled.value
        applyEq()
        runCatching { bass?.apply { if (strengthSupported) setStrength(_bass.value.toShort()); enabled = on && _bass.value > 0 } }
        runCatching { virt?.apply { if (strengthSupported) setStrength(_virt.value.toShort()); enabled = on && _virt.value > 0 } }
        runCatching { loudness?.apply { setTargetGain(_loud.value); enabled = on && _loud.value > 0 } }
        applyReverb()
    }

    private fun applyReverb() {
        val r = reverb ?: return
        val active = _enabled.value && _reverb.value > 0
        runCatching {
            r.preset = _reverb.value.toShort()
            r.enabled = active
        }
        auxBinder?.invoke(if (active) r.id else 0, if (active) 1f else 0f)
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on; prefs.eqEnabled = on; applyAll()
    }

    fun usePreset(key: String) {
        clearAuto()
        val mode = _mode.value
        val g = if (key == CUSTOM) {
            prefs.eqGains("custom$mode").takeIf { it.size == mode } ?: _gains.value
        } else {
            val p = PRESETS.firstOrNull { it.key == key } ?: return
            presetGains(p, mode)
        }
        _preset.value = key; prefs.eqPresetKey = key
        setGains(g)
    }

    fun setBandMode(mode: Int) {
        if (mode != 5 && mode != 10 || mode == _mode.value) return
        val old = frequencies
        val oldGains = _gains.value
        _mode.value = mode; prefs.eqBandMode = mode
        val p = PRESETS.firstOrNull { it.key == _preset.value }
        val g = if (p != null) presetGains(p, mode)
        else freqsFor(mode).map { curveAt(old, oldGains, it.toFloat()).roundToInt() }
        _gains.value = g
        prefs.setEqGains(mode.toString(), g)
        buildEqualizer()
        applyEq()
    }

    fun setBandLevel(band: Int, level: Int) {
        val list = _gains.value.toMutableList()
        if (band !in list.indices) return
        list[band] = level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        _preset.value = CUSTOM; prefs.eqPresetKey = CUSTOM
        prefs.setEqGains("custom${_mode.value}", list)
        setGains(list)
    }

    fun resetBands() = usePreset("flat")

    private fun setGains(g: List<Int>) {
        clearAuto()
        _gains.value = g
        prefs.setEqGains(_mode.value.toString(), g)
        applyEq()
    }

    fun setBass(v: Int) {
        _bass.value = v; prefs.bassStrength = v
        runCatching { bass?.apply { if (strengthSupported) setStrength(v.toShort()); enabled = _enabled.value && v > 0 } }
    }

    fun setVirtualizer(v: Int) {
        _virt.value = v; prefs.virtualizerStrength = v
        runCatching { virt?.apply { if (strengthSupported) setStrength(v.toShort()); enabled = _enabled.value && v > 0 } }
    }

    fun setLoudness(mB: Int) {
        _loud.value = mB; prefs.loudnessGain = mB
        runCatching { loudness?.apply { setTargetGain(mB); enabled = _enabled.value && mB > 0 } }
    }

    fun setReverb(preset: Int) {
        _reverb.value = preset; prefs.reverbPreset = preset; applyReverb()
    }

    /** Vuelve a leer todo de los ajustes (p. ej. tras restaurar un respaldo). */
    fun reloadFromPrefs() {
        _enabled.value = prefs.eqEnabled
        val modeChanged = (if (prefs.eqBandMode == 5) 5 else 10) != _mode.value
        _mode.value = if (prefs.eqBandMode == 5) 5 else 10
        _preset.value = prefs.eqPresetKey
        _gains.value = loadGains(_mode.value)
        _bass.value = prefs.bassStrength
        _virt.value = prefs.virtualizerStrength
        _reverb.value = prefs.reverbPreset
        _loud.value = prefs.loudnessGain
        if (modeChanged) buildEqualizer()
        applyAll()
    }

    fun release() {
        listOf(dp, eq, bass, virt, reverb, loudness).forEach { runCatching { it?.release() } }
        dp = null; eq = null; bass = null; virt = null; reverb = null; loudness = null
        sessionId = 0
    }

    companion object {
        const val CUSTOM = "custom"
        const val MIN_LEVEL = -1500
        const val MAX_LEVEL = 1500
        /** Ganancia extra (dB) que da el ecualizador encendido con la curva plana. */
        private const val MAKEUP_DB = 4f

        val FREQS_10 = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        val FREQS_5 = listOf(60, 230, 910, 3600, 14000)
        fun freqsFor(mode: Int) = if (mode == 5) FREQS_5 else FREQS_10

        /** Presets definidos sobre las 10 bandas (dB): 31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k. */
        val PRESETS = listOf(
            EqPreset("normal", "Normal", listOf(3f, 2f, 1f, 0f, 0f, 0f, 0f, 1f, 2f, 3f)),
            EqPreset("rock", "Rock", listOf(5f, 2f, -3f, -6f, -3f, 3f, 6f, 8f, 8f, 8f)),
            EqPreset("dance", "Baile", listOf(6f, 5f, 2f, 0f, 0f, -2f, -1f, 2f, 4f, 5f)),
            EqPreset("pop", "Pop", listOf(-1f, 1f, 3f, 4f, 4f, 2f, 0f, -1f, -1f, -1f)),
            EqPreset("rnb", "R&B", listOf(3f, 6f, 5f, 1f, -2f, -1f, 2f, 3f, 3f, 4f)),
            EqPreset("bass", "Refuerzo de graves", listOf(8f, 7f, 6f, 4f, 1f, 0f, 0f, 0f, 0f, 0f)),
            EqPreset("electronic", "Electrónico", listOf(5f, 4f, 1f, 0f, -2f, 2f, 1f, 2f, 5f, 6f)),
            EqPreset("flat", "Plano", List(10) { 0f }),
            EqPreset("classical", "Clásico", listOf(5f, 4f, 3f, 2f, -1f, -1f, 0f, 2f, 3f, 4f)),
            EqPreset("jazz", "Jazz", listOf(4f, 3f, 1f, 2f, -2f, -2f, 0f, 1f, 3f, 4f)),
            EqPreset("hiphop", "Hip hop", listOf(5f, 4f, 1f, 3f, -1f, -1f, 1f, -1f, 2f, 3f)),
            EqPreset("vocal", "Vocal", listOf(-2f, -3f, -3f, 1f, 4f, 4f, 3f, 1f, 0f, -2f)),
            EqPreset("metal", "Metal", listOf(4f, 3f, 1f, -1f, 0f, 2f, 4f, 5f, 5f, 4f)),
        )

        /** Preset que mejor le va a un género (texto libre de las etiquetas). */
        fun presetForGenre(genre: String?): String? {
            val g = genre?.lowercase()?.trim().orEmpty()
            if (g.isEmpty()) return null
            fun has(vararg w: String) = w.any { g.contains(it) }
            return when {
                has("metal", "hardcore", "punk") -> "metal"
                has("rock", "grunge", "indie", "alternative", "alternativ") -> "rock"
                has("hip hop", "hip-hop", "hiphop", "rap", "trap") -> "hiphop"
                has("r&b", "rnb", "soul", "funk") -> "rnb"
                has("reggaeton", "reguetón", "urbano", "dembow", "latin trap", "dancehall") -> "bass"
                has("house", "techno", "edm", "electro", "trance", "dubstep", "drum", "electrónic") -> "electronic"
                has("dance", "disco", "cumbia", "salsa", "bachata", "merengue") -> "dance"
                has("jazz", "blues", "swing", "bossa") -> "jazz"
                has("classical", "clásica", "clasica", "orchestra", "orquesta", "piano", "soundtrack", "banda sonora") -> "classical"
                has("folk", "acoustic", "acústic", "singer", "cantautor", "balada", "bolero", "ranchera", "regional") -> "vocal"
                has("pop", "k-pop", "j-pop") -> "pop"
                else -> null
            }
        }

        fun presetGains(p: EqPreset, mode: Int): List<Int> {
            val cb = p.gains10.map { (it * 100).roundToInt() }
            return if (mode == 10) cb else FREQS_5.map { curveAt(FREQS_10, cb, it.toFloat()).roundToInt() }
        }

        /** Valor de la curva en [hz], interpolando en escala logarítmica. */
        fun curveAt(freqs: List<Int>, gains: List<Int>, hz: Float): Float {
            if (gains.isEmpty()) return 0f
            if (hz <= freqs.first()) return gains.first().toFloat()
            if (hz >= freqs.last()) return gains.last().toFloat()
            val i = freqs.indexOfLast { it <= hz }.coerceIn(0, freqs.size - 2)
            val t = (ln(hz / freqs[i]) / ln(freqs[i + 1].toFloat() / freqs[i])).coerceIn(0f, 1f)
            return gains[i] + (gains[i + 1] - gains[i]) * t
        }

        private fun cutoff(freqs: List<Int>, i: Int): Float =
            if (i < freqs.size - 1) sqrt(freqs[i].toFloat() * freqs[i + 1]) else 20000f

        val REVERB_NAMES = listOf(
            "Ninguna", "Habitación pequeña", "Habitación mediana", "Habitación grande",
            "Salón mediano", "Salón grande", "Placa"
        )

    }
}
