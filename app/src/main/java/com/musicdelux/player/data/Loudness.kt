package com.musicdelux.player.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.musicdelux.player.data.db.AppDatabase
import com.musicdelux.player.data.db.LoudnessEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/**
 * Normalización de volumen sin conexión: decodifica cada canción una vez y mide su sonoridad
 * (LUFS integrados según ITU-R BS.1770, con filtro K y compuertas). Con eso, el reproductor
 * baja las canciones más fuertes para que todas suenen parecido.
 */
class LoudnessManager(
    private val context: Context,
    db: AppDatabase,
    private val repo: MusicRepository,
    private val scope: CoroutineScope,
) {
    private val dao = db.dao()
    private val mutex = Mutex()

    val lufs: StateFlow<Map<Long, Float>> = dao.loudness().map { l -> l.associate { it.songId to it.lufs } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Progreso del análisis de la biblioteca (null = sin análisis en curso). */
    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    val progress: StateFlow<Pair<Int, Int>?> = _progress.asStateFlow()
    private var libraryJob: Job? = null

    /** Factor de volumen 0..1 para la canción (1 si aún no se ha medido). */
    fun volumeFactor(songId: Long): Float {
        val l = lufs.value[songId] ?: return 1f
        val gainDb = (TARGET_LUFS - l).coerceIn(-15f, 0f)
        return 10f.pow(gainDb / 20f)
    }

    fun isAnalyzed(songId: Long) = songId in lufs.value

    /** Mide una canción si aún no se ha hecho (en segundo plano). */
    fun ensure(songId: Long) {
        if (isAnalyzed(songId)) return
        val song = repo.song(songId) ?: return
        scope.launch { analyzeAndStore(song) }
    }

    fun analyzeLibrary() {
        if (libraryJob?.isActive == true) return
        libraryJob = scope.launch {
            val pending = repo.songs.value.filter { !isAnalyzed(it.id) }
            _progress.value = 0 to pending.size
            pending.forEachIndexed { i, s ->
                if (!isActive) return@forEachIndexed
                analyzeAndStore(s)
                _progress.value = (i + 1) to pending.size
            }
            _progress.value = null
        }
    }

    fun cancelLibrary() {
        libraryJob?.cancel(); _progress.value = null
    }

    private suspend fun analyzeAndStore(song: Song) = mutex.withLock {
        if (isAnalyzed(song.id)) return@withLock
        val value = withContext(Dispatchers.Default) { runCatching { measure(context, song) }.getOrNull() } ?: return@withLock
        dao.upsertLoudness(LoudnessEntity(song.id, value, System.currentTimeMillis()))
    }

    companion object {
        /** Nivel objetivo (como los servicios de streaming). */
        const val TARGET_LUFS = -14f

        /** Decodifica el audio y devuelve sus LUFS integrados. */
        suspend fun measure(context: Context, song: Song): Float? {
            val ex = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                ex.setDataSource(context, song.uri, null)
                val track = (0 until ex.trackCount).firstOrNull {
                    ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return null
                ex.selectTrack(track)
                val fmt = ex.getTrackFormat(track)
                val c = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
                codec = c
                c.configure(fmt, null, null, 0)
                c.start()

                var meter: Meter? = null
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                while (!outputDone) {
                    if (!coroutineContext.isActive) return null
                    if (!inputDone) {
                        val i = c.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val buf = c.getInputBuffer(i)!!
                            val n = ex.readSampleData(buf, 0)
                            if (n < 0) {
                                c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true
                            } else {
                                c.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance()
                            }
                        }
                    }
                    val o = c.dequeueOutputBuffer(info, 10_000)
                    if (o >= 0) {
                        if (meter == null) meter = Meter.from(c.outputFormat)
                        val buf = c.getOutputBuffer(o)
                        if (buf != null && info.size > 0) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            meter.feed(buf.slice().order(ByteOrder.nativeOrder()))
                        }
                        c.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
                return meter?.result()
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                ex.release()
            }
        }
    }

    /** Medidor BS.1770: filtro K por canal, bloques de 400 ms con 75 % de solape, compuertas. */
    private class Meter(private val rate: Int, private val channels: Int, private val float: Boolean) {
        private val shelf = Array(channels) { Biquad.shelf(rate) }
        private val hp = Array(channels) { Biquad.highPass(rate) }
        private val sub = rate / 10 // 100 ms
        private var acc = 0.0
        private var count = 0
        private val subBlocks = ArrayList<Double>()

        fun feed(buf: java.nio.ByteBuffer) {
            if (float) {
                val f = buf.asFloatBuffer()
                while (f.remaining() >= channels) frame { f.get().toDouble() }
            } else {
                val s = buf.asShortBuffer()
                while (s.remaining() >= channels) frame { s.get() / 32768.0 }
            }
        }

        private inline fun frame(read: (Int) -> Double) {
            var sum = 0.0
            for (ch in 0 until channels) {
                val y = hp[ch].process(shelf[ch].process(read(ch)))
                sum += y * y
            }
            acc += sum
            if (++count == sub) {
                subBlocks += acc / sub; acc = 0.0; count = 0
            }
        }

        fun result(): Float? {
            if (subBlocks.size < 4) return null
            val blocks = (0..subBlocks.size - 4).map { i -> (subBlocks[i] + subBlocks[i + 1] + subBlocks[i + 2] + subBlocks[i + 3]) / 4 }
            fun lufs(ms: Double) = -0.691 + 10 * log10(ms.coerceAtLeast(1e-12))
            val abs = blocks.filter { lufs(it) > -70 }
            if (abs.isEmpty()) return null
            val relGate = lufs(abs.average()) - 10
            val gated = abs.filter { lufs(it) > relGate }
            return lufs(gated.ifEmpty { abs }.average()).toFloat()
        }

        companion object {
            fun from(f: MediaFormat): Meter {
                val rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                val enc = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                return Meter(rate, ch, enc == AudioFormat.ENCODING_PCM_FLOAT)
            }
        }
    }

    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            return y
        }

        companion object {
            fun shelf(fs: Int): Biquad {
                val f0 = 1681.974450955533; val g = 3.999843853973347; val q = 0.7071752369554196
                val k = tan(PI * f0 / fs)
                val vh = 10.0.pow(g / 20); val vb = vh.pow(0.4996667741545416)
                val a0 = 1 + k / q + k * k
                return Biquad(
                    (vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0,
                    2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0,
                )
            }

            fun highPass(fs: Int): Biquad {
                val f0 = 38.13547087602444; val q = 0.5003270373238773
                val k = tan(PI * f0 / fs)
                val d = 1 + k / q + k * k
                return Biquad(1.0, -2.0, 1.0, 2 * (k * k - 1) / d, (1 - k / q + k * k) / d)
            }
        }
    }
}
