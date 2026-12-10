package de.playground.rezepte.data

import de.playground.rezepte.model.Recipe
import de.playground.rezepte.model.ShoppingItem
import de.playground.rezepte.model.WeekPlan
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Inhalt einer Sicherung: alle Rezepte, Wochenplan und Einkaufsliste. */
@Serializable
data class BackupData(
    val version: Int = 1,
    val createdAt: Long = 0L,
    val recipes: List<Recipe> = emptyList(),
    val weekPlan: WeekPlan = WeekPlan(),
    val shopping: List<ShoppingItem> = emptyList(),
)

/**
 * Sicherung als ZIP-Datei:
 *   backup.json      – Rezepte, Wochenplan, Einkaufsliste
 *   images/<name>    – die lokal gespeicherten Rezeptbilder
 */
object Backup {

    class InvalidBackup(msg: String) : Exception(msg)

    private const val DATA = "backup.json"
    private const val IMAGES = "images/"
    private const val MAX_ENTRY = 30L * 1024 * 1024
    private val SAFE_NAME = Regex("^[A-Za-z0-9._-]{1,120}$")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun write(out: OutputStream, data: BackupData) {
        ZipOutputStream(out.buffered()).use { zip ->
            val written = mutableSetOf<String>()
            val recipes = data.recipes.map { r ->
                val f = r.imageFile?.let(::File)?.takeIf { it.isFile }
                if (f == null || !SAFE_NAME.matches(f.name)) r.copy(imageFile = null)
                else {
                    if (written.add(f.name)) {
                        zip.putNextEntry(ZipEntry(IMAGES + f.name))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                    r.copy(imageFile = IMAGES + f.name) // relativ in der Sicherung
                }
            }
            zip.putNextEntry(ZipEntry(DATA))
            zip.write(json.encodeToString(BackupData.serializer(), data.copy(recipes = recipes)).toByteArray())
            zip.closeEntry()
        }
    }

    /** Liest eine Sicherung; Bilder werden nach [imageDir] entpackt (mit neuem Namen). */
    fun read(input: InputStream, imageDir: File): BackupData {
        var data: BackupData? = null
        val images = mutableMapOf<String, File>()
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                when {
                    e.isDirectory -> {}
                    e.name == DATA -> {
                        val text = readLimited(zip).toString(Charsets.UTF_8)
                        data = try {
                            json.decodeFromString(BackupData.serializer(), text)
                        } catch (ex: Exception) {
                            throw InvalidBackup("Die Sicherung ist beschädigt.")
                        }
                    }
                    e.name.startsWith(IMAGES) -> {
                        val name = e.name.removePrefix(IMAGES)
                        // Nur einfache Dateinamen – kein "../" o. ä.
                        if (SAFE_NAME.matches(name)) {
                            val target = File(imageDir, "imp-${System.nanoTime()}-$name")
                            target.writeBytes(readLimited(zip))
                            images[IMAGES + name] = target
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        val d = data ?: throw InvalidBackup("Das ist keine Sicherung dieser App.")
        return d.copy(recipes = d.recipes.map { r -> r.copy(imageFile = r.imageFile?.let { images[it]?.absolutePath }) })
    }

    private fun readLimited(input: InputStream): ByteArray {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            total += n
            if (total > MAX_ENTRY) throw InvalidBackup("Die Sicherung enthält eine zu große Datei.")
            buf.write(chunk, 0, n)
        }
        return buf.toByteArray()
    }
}
