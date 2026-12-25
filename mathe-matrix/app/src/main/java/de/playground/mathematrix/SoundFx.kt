package de.playground.mathematrix

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Soundeffekte, komplett im Code synthetisiert (keine Audiodateien im Projekt).
 * Beim ersten Start werden kleine WAV-Dateien in den Cache geschrieben und in einen SoundPool geladen.
 */
class SoundFx(context: Context) {

    var enabled = true

    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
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
            if (!f.exists()) {
                // Erst vollständig schreiben, dann umbenennen: so bleibt nie eine halbe Datei liegen.
                val tmp = File(dir, "$name.tmp")
                tmp.writeBytes(wav(samples()))
                tmp.renameTo(f)
            }
            ids[name] = pool.load(f.absolutePath, 1)
        }
        add("tap") { tone(0.05, { 880.0 }, decay = 60.0, volume = 0.35) }
        add("slide") { tone(0.09, { t -> 260.0 - 900.0 * t }, decay = 30.0, volume = 0.35) }
        // Pentatonik ab c': je größer die neue Kachel, desto höher der Ton
        for (i in 0 until NOTES) {
            val semitones = PENTATONIC[i % PENTATONIC.size] + 12 * (i / PENTATONIC.size)
            add("merge$i") { bell(261.63 * 2.0.pow(semitones / 12.0), 0.35) }
        }
        add("won") {
            mix(1.4, 0.00 to bell(523.25, 0.4), 0.12 to bell(659.25, 0.4),
                0.24 to bell(783.99, 0.4), 0.38 to bell(1046.5, 1.0))
        }
        add("over") {
            fun soft(f0: Double, f1: Double) =
                tone(0.32, { t -> f0 + (f1 - f0) * (t / 0.32) }, decay = 4.0, volume = 0.45)
            mix(1.0, 0.0 to soft(392.0, 385.0), 0.3 to soft(329.6, 322.0), 0.6 to soft(261.6, 235.0))
        }
    }

    fun tap() = play("tap")
    fun slide() = play("slide")
    fun won() = play("won")
    fun over() = play("over")

    /** Verschmelzen; [value] ist der Wert der neuen Kachel (4, 8, 16, …). */
    fun merge(value: Int) =
        play("merge${(Integer.numberOfTrailingZeros(value) - 2).coerceIn(0, NOTES - 1)}")

    fun release() = pool.release()

    private fun play(name: String) {
        if (enabled) ids[name]?.let { pool.play(it, 1f, 1f, 1, 0, 1f) }
    }

    // ------------------------------------------------------------------ Synthese

    private companion object {
        const val RATE = 22050
        const val NOTES = 12
        val PENTATONIC = intArrayOf(0, 2, 4, 7, 9)

        /** Sinuston mit Frequenzverlauf f(t), kurzem Einschwingen und exponentiellem Ausklingen. */
        fun tone(seconds: Double, freq: (Double) -> Double, decay: Double, volume: Double): FloatArray {
            var phase = 0.0
            return FloatArray((seconds * RATE).toInt()) { i ->
                val t = i.toDouble() / RATE
                phase += 2 * PI * freq(t) / RATE
                val env = min(1.0, t / 0.004) * min(1.0, (seconds - t) / 0.01) * exp(-decay * t)
                (sin(phase) * env * volume).toFloat()
            }
        }

        /** Glockenartiger Ton (Grundton + leise Obertöne). */
        fun bell(f: Double, seconds: Double) = FloatArray((seconds * RATE).toInt()) { i ->
            val t = i.toDouble() / RATE
            val s = sin(2 * PI * f * t) * exp(-7 * t) +
                    0.35 * sin(2 * PI * 2 * f * t) * exp(-11 * t) +
                    0.15 * sin(2 * PI * 3.01 * f * t) * exp(-17 * t)
            (s * min(1.0, t / 0.003) * min(1.0, (seconds - t) / 0.02) * 0.45).toFloat()
        }

        /** Mischt Klänge mit Startzeit (Sekunden) und normalisiert, damit nichts übersteuert. */
        fun mix(seconds: Double, vararg parts: Pair<Double, FloatArray>): FloatArray {
            val out = FloatArray((seconds * RATE).toInt())
            for ((start, p) in parts) {
                val o = (start * RATE).toInt()
                for (i in p.indices) if (o + i < out.size) out[o + i] += p[i]
            }
            val peak = out.maxOf { abs(it) }
            if (peak > 0.8f) for (i in out.indices) out[i] *= 0.8f / peak
            return out
        }

        fun wav(samples: FloatArray): ByteArray {
            val size = samples.size * 2
            return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt(36 + size); put("WAVE".toByteArray())
                put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
                putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
                put("data".toByteArray()); putInt(size)
                for (s in samples) putShort((s.coerceIn(-1f, 1f) * 32767).toInt().toShort())
            }.array()
        }
    }
}
