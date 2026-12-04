package com.musicdelux.player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // ---- Biblioteca ----
    private val _hidden = MutableStateFlow(sp.getStringSet("hidden_folders", emptySet())!!.toSet())
    val hiddenFolders: StateFlow<Set<String>> = _hidden.asStateFlow()
    fun setFolderHidden(path: String, hidden: Boolean) {
        val next = if (hidden) _hidden.value + path else _hidden.value - path
        _hidden.value = next
        sp.edit().putStringSet("hidden_folders", next).apply()
    }

    private val _minDuration = MutableStateFlow(sp.getInt("min_duration", 30))
    val minDurationSec: StateFlow<Int> = _minDuration.asStateFlow()
    fun setMinDuration(sec: Int) {
        _minDuration.value = sec; sp.edit().putInt("min_duration", sec).apply()
    }

    // ---- Reproductor ----
    /** Mantener el color del tema en el reproductor en lugar del color de la portada. */
    private val _solidPlayer = MutableStateFlow(sp.getBoolean("solid_player", false))
    val solidPlayer: StateFlow<Boolean> = _solidPlayer.asStateFlow()
    fun setSolidPlayer(v: Boolean) { _solidPlayer.value = v; sp.edit().putBoolean("solid_player", v).apply() }

    private val _vinyl = MutableStateFlow(sp.getBoolean("vinyl", false))
    val vinylMode: StateFlow<Boolean> = _vinyl.asStateFlow()
    fun setVinyl(v: Boolean) {
        _vinyl.value = v; sp.edit().putBoolean("vinyl", v).apply()
    }

    /** Segundos de fundido cruzado entre canciones (0 = desactivado). */
    private val _crossfade = MutableStateFlow(sp.getInt("crossfade", 6))
    val crossfadeSec: StateFlow<Int> = _crossfade.asStateFlow()
    fun setCrossfade(sec: Int) {
        _crossfade.value = sec; sp.edit().putInt("crossfade", sec).apply()
    }

    private fun boolFlow(key: String, def: Boolean) = MutableStateFlow(sp.getBoolean(key, def))
    private fun setBool(flow: MutableStateFlow<Boolean>, key: String, v: Boolean) {
        flow.value = v; sp.edit().putBoolean(key, v).apply()
    }

    /** Iguala el volumen entre canciones (analiza cada una una vez). */
    private val _normalize = boolFlow("normalize", false)
    val normalizeVolume: StateFlow<Boolean> = _normalize.asStateFlow()
    fun setNormalize(v: Boolean) = setBool(_normalize, "normalize", v)

    /** Sin fundido entre pistas seguidas del mismo álbum (discos en vivo, mezclas). */
    private val _gaplessAlbums = boolFlow("gapless_albums", true)
    val gaplessAlbums: StateFlow<Boolean> = _gaplessAlbums.asStateFlow()
    fun setGaplessAlbums(v: Boolean) = setBool(_gaplessAlbums, "gapless_albums", v)

    private val _skipSilence = boolFlow("skip_silence", false)
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()
    fun setSkipSilence(v: Boolean) = setBool(_skipSilence, "skip_silence", v)

    // ---- Apariencia ----
    /** Color de acento: clave de [com.musicdelux.player.ui.theme.AccentOptions] o "auto" (según la portada). */
    private val _accent = MutableStateFlow(sp.getString("accent", "orange")!!)
    val accent: StateFlow<String> = _accent.asStateFlow()
    fun setAccent(v: String) {
        _accent.value = v; sp.edit().putString("accent", v).apply()
    }

    /** Tema sólido de la app (fondo, superficies y textos). Ver [com.musicdelux.player.ui.theme.AppThemes]. */
    private val _theme = MutableStateFlow(sp.getString("theme", null) ?: if (sp.getBoolean("amoled", false)) "amoled" else "dark")
    val theme: StateFlow<String> = _theme.asStateFlow()
    /** Reproducción sin fin: al llegar a la última canción se añaden otras parecidas. */
    private val _endless = MutableStateFlow(sp.getBoolean("endless", false))
    val endless: StateFlow<Boolean> = _endless.asStateFlow()
    fun setEndless(v: Boolean) { _endless.value = v; sp.edit().putBoolean("endless", v).apply() }

    /** Ecualizador automático: cada canción usa el preset de su género (sin cambiar el que elegiste). */
    private val _eqByGenre = MutableStateFlow(sp.getBoolean("eq_by_genre", false))
    val eqByGenre: StateFlow<Boolean> = _eqByGenre.asStateFlow()
    fun setEqByGenre(v: Boolean) { _eqByGenre.value = v; sp.edit().putBoolean("eq_by_genre", v).apply() }

    /** Pantalla de bloqueo propia (portada grande y letra) al apagar la pantalla mientras suena música. */
    private val _lockScreen = MutableStateFlow(sp.getBoolean("lock_screen", false))
    val lockScreen: StateFlow<Boolean> = _lockScreen.asStateFlow()
    fun setLockScreen(v: Boolean) { _lockScreen.value = v; sp.edit().putBoolean("lock_screen", v).apply() }

    /** Tema automático: "fixed" (el elegido), "system" (claro/oscuro del teléfono) o "schedule" (por hora). */
    private val _themeMode = MutableStateFlow(sp.getString("theme_mode", "fixed")!!)
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()
    fun setThemeMode(v: String) { _themeMode.value = v; sp.edit().putString("theme_mode", v).apply() }
    /** Temas que usa el modo automático de día (claro) y de noche (oscuro). */
    private val _themeLight = MutableStateFlow(sp.getString("theme_light", "light")!!)
    val themeLight: StateFlow<String> = _themeLight.asStateFlow()
    fun setThemeLight(v: String) { _themeLight.value = v; sp.edit().putString("theme_light", v).apply() }
    private val _themeDark = MutableStateFlow(sp.getString("theme_dark", "dark")!!)
    val themeDark: StateFlow<String> = _themeDark.asStateFlow()
    fun setThemeDark(v: String) { _themeDark.value = v; sp.edit().putString("theme_dark", v).apply() }
    /** Horario del modo "por hora": claro desde [dayStart] hasta [dayEnd] (horas 0..23). */
    private val _dayStart = MutableStateFlow(sp.getInt("theme_day_start", 7))
    val dayStart: StateFlow<Int> = _dayStart.asStateFlow()
    private val _dayEnd = MutableStateFlow(sp.getInt("theme_day_end", 19))
    val dayEnd: StateFlow<Int> = _dayEnd.asStateFlow()
    fun setDayHours(start: Int, end: Int) {
        _dayStart.value = start; _dayEnd.value = end
        sp.edit().putInt("theme_day_start", start).putInt("theme_day_end", end).apply()
    }

    fun setTheme(v: String) {
        _theme.value = v; sp.edit().putString("theme", v).apply()
    }

    private val _amoled = boolFlow("amoled", false)
    val amoled: StateFlow<Boolean> = _amoled.asStateFlow()
    fun setAmoled(v: Boolean) = setBool(_amoled, "amoled", v)

    /** Widgets con la portada de fondo (false = fondo transparente). */
    private val _widgetCover = boolFlow("widget_cover", true)
    val widgetCover: StateFlow<Boolean> = _widgetCover.asStateFlow()
    fun setWidgetCover(v: Boolean) = setBool(_widgetCover, "widget_cover", v)

    // ---- En línea (letras) ----
    /** Buscar en LRCLIB la letra de las canciones que no tienen (se guarda en el teléfono). */
    private val _onlineLyrics = boolFlow("online_lyrics", true)
    val onlineLyrics: StateFlow<Boolean> = _onlineLyrics.asStateFlow()
    fun setOnlineLyrics(v: Boolean) = setBool(_onlineLyrics, "online_lyrics", v)

    // ---- En línea (portadas) ----
    /** Buscar portadas en iTunes/Deezer y permitir el navegador. Solo se conecta cuando hace falta. */
    private val _onlineCovers = boolFlow("online_covers", true)
    val onlineCovers: StateFlow<Boolean> = _onlineCovers.asStateFlow()
    fun setOnlineCovers(v: Boolean) = setBool(_onlineCovers, "online_covers", v)

    /** "Arreglar portadas de todo" solo con Wi‑Fi (para no gastar datos). */
    private val _coversWifiOnly = boolFlow("covers_wifi_only", true)
    val coversWifiOnly: StateFlow<Boolean> = _coversWifiOnly.asStateFlow()
    fun setCoversWifiOnly(v: Boolean) = setBool(_coversWifiOnly, "covers_wifi_only", v)

    /** Hasta cuándo no volver a avisar de portadas mejorables (botón "Después"). */
    var coversNoticeSnoozeUntil: Long
        get() = sp.getLong("covers_snooze", 0)
        set(v) = sp.edit().putLong("covers_snooze", v).apply()

    // ---- Actualizaciones ----
    private val _autoUpdate = boolFlow("auto_update", true)
    val autoUpdateCheck: StateFlow<Boolean> = _autoUpdate.asStateFlow()
    fun setAutoUpdate(v: Boolean) = setBool(_autoUpdate, "auto_update", v)
    var lastUpdateCheck: Long
        get() = sp.getLong("last_update_check", 0)
        set(v) = sp.edit().putLong("last_update_check", v).apply()
    /** Última versión encontrada en GitHub (JSON), para mostrarla sin volver a consultar. */
    var latestRelease: String?
        get() = sp.getString("latest_release", null)
        set(v) = sp.edit().putString("latest_release", v).apply()
    var skippedVersion: String?
        get() = sp.getString("skipped_version", null)
        set(v) = sp.edit().putString("skipped_version", v).apply()

    // ---- Respaldo ----
    fun exportAll(): Map<String, *> = sp.all.filterKeys { !it.startsWith("queue_") && it !in setOf("latest_release", "last_update_check", "skipped_version") }

    fun importAll(values: Map<String, Any?>) {
        val e = sp.edit()
        values.forEach { (k, v) ->
            when (v) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Long -> e.putLong(k, v)
                is Float -> e.putFloat(k, v)
                is String -> e.putString(k, v)
                is Set<*> -> e.putStringSet(k, v.filterIsInstance<String>().toSet())
            }
        }
        e.commit()
    }

    // ---- Cola guardada ----
    fun saveQueue(ids: List<Long>, index: Int, position: Long) {
        sp.edit()
            .putString("queue_ids", ids.joinToString(","))
            .putInt("queue_index", index)
            .putLong("queue_pos", position)
            .apply()
    }

    fun loadQueue(): Triple<List<Long>, Int, Long>? {
        val ids = sp.getString("queue_ids", null)?.split(',')?.mapNotNull { it.toLongOrNull() }
        if (ids.isNullOrEmpty()) return null
        return Triple(ids, sp.getInt("queue_index", 0), sp.getLong("queue_pos", 0))
    }

    /** Aleatorio: la cola se revuelve de verdad y aquí se guarda el orden original para volver a él. */
    var shuffleOn: Boolean
        get() = sp.getBoolean("queue_shuffle", false)
        set(v) = sp.edit().putBoolean("queue_shuffle", v).apply()
    var shuffleOriginal: List<Long>
        get() = sp.getString("queue_original", "")!!.split(',').mapNotNull { it.toLongOrNull() }
        set(v) = sp.edit().putString("queue_original", v.joinToString(",")).apply()

    // ---- Ecualizador ----
    var eqEnabled: Boolean
        get() = sp.getBoolean("eq_enabled", false)
        set(v) = sp.edit().putBoolean("eq_enabled", v).apply()
    /** Preset elegido ("custom" = Personalizado). */
    var eqPresetKey: String
        get() = sp.getString("eq_preset_key", "flat")!!
        set(v) = sp.edit().putString("eq_preset_key", v).apply()
    /** 5 o 10 bandas. */
    var eqBandMode: Int
        get() = sp.getInt("eq_band_mode", 10)
        set(v) = sp.edit().putInt("eq_band_mode", v).apply()
    /** Ganancias en centésimas de dB (-1500..1500) para el modo indicado. */
    fun eqGains(key: String): List<Int> =
        sp.getString("eq_gains_$key", "")!!.split(',').mapNotNull { it.toIntOrNull() }
    fun setEqGains(key: String, v: List<Int>) = sp.edit().putString("eq_gains_$key", v.joinToString(",")).apply()
    var bassStrength: Int
        get() = sp.getInt("bass", 0)
        set(v) = sp.edit().putInt("bass", v).apply()
    var virtualizerStrength: Int
        get() = sp.getInt("virt", 0)
        set(v) = sp.edit().putInt("virt", v).apply()
    var reverbPreset: Int
        get() = sp.getInt("reverb", 0)
        set(v) = sp.edit().putInt("reverb", v).apply()
    var loudnessGain: Int
        get() = sp.getInt("loudness", 0)
        set(v) = sp.edit().putInt("loudness", v).apply()
}
