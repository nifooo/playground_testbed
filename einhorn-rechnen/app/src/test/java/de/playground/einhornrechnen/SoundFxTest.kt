package de.playground.einhornrechnen

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Prüft, dass alle Sounds als gültige, nicht übersteuerte WAV-Dateien erzeugt werden. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SoundFxTest {
    @Test
    fun wavsAreGenerated() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        SoundFx(ctx).release()
        val files = File(ctx.cacheDir, "sfx_v1").listFiles()!!.sortedBy { it.name }
        assertTrue(files.size == 17)
        val out = File(System.getProperty("shotDir") ?: "build/shots").apply { mkdirs() }
        for (f in files) {
            val b = f.readBytes()
            assertTrue(String(b, 0, 4) == "RIFF" && b.size > 44 + 1000)
            var peak = 0
            var i = 44
            while (i + 1 < b.size) {
                val v = (b[i].toInt() and 0xFF) or (b[i + 1].toInt() shl 8)
                peak = maxOf(peak, kotlin.math.abs(v.toShort().toInt())); i += 2
            }
            println("${f.name}: ${(b.size - 44) / 2 / 22.05} ms, peak ${peak * 100 / 32767}%")
            assertTrue("${f.name} übersteuert", peak < 32767)
            f.copyTo(File(out, f.name), overwrite = true)
        }
    }
}
