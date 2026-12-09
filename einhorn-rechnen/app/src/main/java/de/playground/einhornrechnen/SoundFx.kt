package de.playground.einhornrechnen

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Soundeffekte, komplett im Code synthetisiert (keine Audiodateien im Projekt).
 * Beim Start werden kleine WAV-Dateien in den Cache geschrieben und in einen SoundPool geladen.
 */
class SoundFx(context: Context) {

    var enabled = true

    private val pool = SoundPool.Builder()
        .setMaxStreams(10)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()

    private val ids = HashMap<String, Int>()

    init {
        val dir = File(context.cacheDir, "sfx_v1").apply { mkdirs() }
        fun add(name: String, samples: () -> FloatArray) {
            val f = File(dir, "$name.wav")
            if (!f.exists()) writeWav(f, samples())
            ids[name] = pool.load(f.absolutePath, 1)
        }
        add("tap") { tone(0.05, { 880.0 }, decay = 60.0, volume = 0.35) }
        add("pickup") { tone(0.14, { t -> 480.0 + 2800.0 * t }, decay = 12.0, volume = 0.5, harmonics = 0.3) }
        add("drop") { plop() }
        add("back") { tone(0.25, { t -> 640.0 - 1500.0 * t + 25 * sin(2 * PI * 30 * t) }, decay = 8.0, volume = 0.4) }
        add("land") { tone(0.12, { t -> 300.0 - 600.0 * t }, decay = 30.0, volume = 0.35) }
        // C-Dur-Tonleiter ab c'' – jedes Einhorn in Feld 3 klingt einen Ton höher (Mitzählen!)
        val scale = intArrayOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16)
        for (i in scale.indices) {
            val f = 523.25 * 2.0.pow(scale[i] / 12.0)
            add("note$i") { bell(f, 0.45) }
        }
        add("success") { fanfare() }
        add("fail") { uhOh() }
    }

    fun tap() = play("tap")
    fun pickup() = play("pickup")
    fun drop() = play("drop")
    fun back() = play("back")
    fun land() = play("land", 0.6f)
    fun note(i: Int) = play("note${i.coerceIn(0, 9)}")
    fun success() = play("success")
    fun fail() = play("fail")

    private fun play(name: String, volume: Float = 1f) {
        if (!enabled) return
        val id = ids[name] ?: return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun release() = pool.release()

    // ------------------------------------------------------------------ Synthese

    private companion object {
        const val RATE = 22050

        /** Sinuston mit Frequenzverlauf f(t), kurzem Einschwingen und exponentiellem Ausklingen. */
        fun tone(
            seconds: Double, freq: (Double) -> Double, decay: Double, volume: Double,
            harmonics: Double = 0.0,
        ): FloatArray {
            val n = (seconds * RATE).toInt()
            val out = FloatArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / RATE
                phase += 2 * PI * freq(t) / RATE
                val attack = min(1.0, t / 0.004)
                val release = min(1.0, (seconds - t) / 0.01)
                val env = attack * release * exp(-decay * t)
                out[i] = ((sin(phase) + harmonics * sin(2 * phase)) / (1 + harmonics) * env * volume).toFloat()
            }
            return out
        }

        /** Glockenartiger Ton (Grundton + leise Obertöne). */
        fun bell(f: Double, seconds: Double): FloatArray {
            val n = (seconds * RATE).toInt()
            return FloatArray(n) { i ->
                val t = i.toDouble() / RATE
                val attack = min(1.0, t / 0.003)
                val release = min(1.0, (seconds - t) / 0.02)
                val s = sin(2 * PI * f * t) * exp(-6 * t) +
                        0.35 * sin(2 * PI * 2 * f * t) * exp(-10 * t) +
                        0.15 * sin(2 * PI * 3.01 * f * t) * exp(-16 * t)
                (s * attack * release * 0.45).toFloat()
            }
        }

        /** Weiches „Plopp“ beim Absetzen in Feld 2. */
        fun plop(): FloatArray = tone(0.16, { t -> 900.0 * exp(-18 * t) + 180 }, decay = 18.0, volume = 0.6)

        fun mix(len: Double, vararg parts: Pair<Double, FloatArray>): FloatArray {
            val out = FloatArray((len * RATE).toInt())
            for ((start, p) in parts) {
                val o = (start * RATE).toInt()
                for (i in p.indices) if (o + i < out.size) out[o + i] += p[i]
            }
            // Auf max. 0.8 normalisieren statt hart zu begrenzen (kein Knacksen)
            val peak = out.maxOf { kotlin.math.abs(it) }
            if (peak > 0.8f) for (i in out.indices) out[i] *= 0.8f / peak
            return out
        }

        /** Kleine Fanfare: aufsteigender Dur-Dreiklang + Glitzern. */
        fun fanfare(): FloatArray {
            val c = 523.25; val e = 659.25; val g = 783.99; val c2 = 1046.5
            val sparkle = (0 until 8).map { k ->
                (0.55 + k * 0.07) to bell(1568.0 * 2.0.pow((k % 4) * 4 / 12.0), 0.25).also { a ->
                    for (i in a.indices) a[i] *= 0.35f
                }
            }
            return mix(1.5,
                0.00 to bell(c, 0.4), 0.12 to bell(e, 0.4), 0.24 to bell(g, 0.4),
                0.38 to bell(c2, 0.9), 0.38 to bell(g, 0.9).also { a -> for (i in a.indices) a[i] *= 0.5f },
                *sparkle.toTypedArray())
        }

        /** Freundliches „Oh-oh“ (zwei weiche, absteigende Töne). */
        fun uhOh(): FloatArray {
            fun soft(f0: Double, f1: Double) =
                tone(0.28, { t -> f0 + (f1 - f0) * (t / 0.28) }, decay = 4.0, volume = 0.45, harmonics = 0.5)
            return mix(0.65, 0.0 to soft(440.0, 430.0), 0.3 to soft(349.0, 300.0))
        }

        fun writeWav(file: File, samples: FloatArray) {
            val data = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) data.putShort((s.coerceIn(-1f, 1f) * 32767).toInt().toShort())
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt(36 + data.capacity()); put("WAVE".toByteArray())
                put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
                putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
                put("data".toByteArray()); putInt(data.capacity())
            }
            FileOutputStream(file).use { it.write(header.array()); it.write(data.array()) }
        }
    }
}
