package com.musicdelux.player.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Espectro de la música para el visualizador. Recibe el audio decodificado del propio
 * reproductor (no necesita permiso de micrófono) y calcula las bandas con una FFT.
 */
object AudioSpectrum {
    const val BANDS = 40
    private const val N = 1024

    private val _bands = MutableStateFlow(FloatArray(BANDS))
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    /** Cuántas pantallas lo están mostrando; si es 0 no se calcula nada. */
    @Volatile var watchers = 0
    /** Solo publica el reproductor activo (durante un fundido hay dos). */
    @Volatile var activeSink: Any? = null

    private val window = FloatArray(N) { (0.5 - 0.5 * cos(2 * Math.PI * it / (N - 1))).toFloat() }
    private val smooth = FloatArray(BANDS)

    fun reset() {
        smooth.fill(0f); _bands.value = FloatArray(BANDS)
    }

    @OptIn(UnstableApi::class)
    class Sink : TeeAudioProcessor.AudioBufferSink {
        private var rate = 44100
        private var channels = 2
        private var encoding = C.ENCODING_PCM_16BIT
        private val samples = FloatArray(N)
        private var filled = 0
        private var lastPublish = 0L

        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            rate = sampleRateHz; channels = max(1, channelCount); this.encoding = encoding; filled = 0
        }

        override fun handleBuffer(buffer: ByteBuffer) {
            if (watchers <= 0 || activeSink !== this) return
            val b = buffer.duplicate().order(ByteOrder.nativeOrder())
            val bytes = when (encoding) {
                C.ENCODING_PCM_FLOAT -> 4
                C.ENCODING_PCM_16BIT -> 2
                else -> return
            }
            val frameBytes = bytes * channels
            while (b.remaining() >= frameBytes) {
                var sum = 0f
                for (ch in 0 until channels) {
                    sum += if (bytes == 4) b.float else b.short / 32768f
                }
                samples[filled++] = sum / channels
                if (filled == N) {
                    filled = 0
                    val now = SystemClock.uptimeMillis()
                    if (now - lastPublish >= 30) {
                        lastPublish = now
                        publish(samples, rate)
                    }
                }
            }
        }
    }

    private fun publish(input: FloatArray, rate: Int) {
        val re = FloatArray(N) { input[it] * window[it] }
        val im = FloatArray(N)
        fft(re, im)
        val out = FloatArray(BANDS)
        val minF = 40f
        val maxF = minOf(16000f, rate / 2f)
        for (b in 0 until BANDS) {
            val f0 = minF * Math.pow((maxF / minF).toDouble(), b / BANDS.toDouble()).toFloat()
            val f1 = minF * Math.pow((maxF / minF).toDouble(), (b + 1) / BANDS.toDouble()).toFloat()
            val i0 = (f0 * N / rate).toInt().coerceIn(1, N / 2 - 1)
            val i1 = (f1 * N / rate).toInt().coerceIn(i0 + 1, N / 2)
            var peak = 0f
            for (i in i0 until i1) peak = max(peak, sqrt(re[i] * re[i] + im[i] * im[i]))
            // dB normalizado a 0..1 (aprox. -60 dB … 0 dB)
            val db = 20f * (ln(peak / (N / 4f) + 1e-6f) / ln(10f))
            val v = ((db + 60f) / 60f).coerceIn(0f, 1f)
            smooth[b] = if (v > smooth[b]) v * 0.7f + smooth[b] * 0.3f else smooth[b] * 0.82f + v * 0.18f
            out[b] = smooth[b]
        }
        _bands.value = out
    }

    /** FFT radix-2 en el sitio. */
    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * Math.PI / len
            val wr = cos(ang).toFloat(); val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f; var ci = 0f
                for (k in 0 until len / 2) {
                    val ur = re[i + k]; val ui = im[i + k]
                    val xr = re[i + k + len / 2]; val xi = im[i + k + len / 2]
                    val vr = xr * cr - xi * ci; val vi = xr * ci + xi * cr
                    re[i + k] = ur + vr; im[i + k] = ui + vi
                    re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr; cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
