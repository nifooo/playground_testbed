package de.playground.rezepte.data

import android.content.Context
import android.net.Uri
import de.playground.rezepte.model.Recipe
import de.playground.rezepte.model.ShoppingItem
import de.playground.rezepte.model.WeekPlan
import de.playground.rezepte.parse.RecipeParser
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jsoup.Connection
import org.jsoup.HttpStatusException
import org.jsoup.Jsoup
import java.io.File
import java.io.IOException
import java.net.UnknownHostException

/** Speichert Rezepte als JSON-Datei und gewählte Bilder als Dateien im App-Speicher. */
class RecipeStore(private val context: Context) {

    private val file = File(context.filesDir, "recipes.json")
    private val imageDir = File(context.filesDir, "images").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val serializer = ListSerializer(Recipe.serializer())

    fun load(): List<Recipe> = try {
        if (file.exists()) {
            // Ältere Rezepte nachträglich bereinigen ("Für den Blumenkohl:" → Abschnitts-Titel)
            json.decodeFromString(serializer, file.readText()).map { r ->
                r.copy(
                    ingredients = RecipeParser.regroup(r.ingredients, stripSymbols = true),
                    steps = RecipeParser.regroup(r.steps),
                )
            }
        } else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    @Synchronized
    fun saveAll(recipes: List<Recipe>) = writeAtomic(file, json.encodeToString(serializer, recipes))

    /** Lädt die Webseite und liest das Rezept aus. Läuft blockierend – im IO-Thread aufrufen. */
    fun fetchRecipe(url: String): Recipe {
        val doc = try {
            connect(url).get()
        } catch (e: HttpStatusException) {
            throw IOException(
                if (e.statusCode == 403 || e.statusCode == 429) "Die Webseite blockiert den Abruf (Fehler ${e.statusCode})."
                else "Die Webseite antwortet mit Fehler ${e.statusCode}.",
            )
        } catch (e: UnknownHostException) {
            throw IOException("Keine Internetverbindung oder unbekannte Adresse.")
        } catch (e: org.jsoup.UnsupportedMimeTypeException) {
            throw IOException("Unter dieser Adresse liegt keine Webseite.")
        } catch (e: java.net.SocketTimeoutException) {
            throw IOException("Die Webseite antwortet nicht (Zeitüberschreitung).")
        }
        return recipeFrom(doc, doc.location().ifBlank { url })
    }

    /**
     * Rezept aus HTML, das der eingebaute Browser geladen hat (für Seiten, die den direkten Abruf
     * blockieren). Läuft im Hintergrund-Thread.
     */
    fun recipeFromHtml(html: String, url: String): Recipe = recipeFrom(Jsoup.parse(html, url), url)

    private fun recipeFrom(doc: org.jsoup.nodes.Document, location: String): Recipe {
        if (RecipeParser.findJsonLdRecipe(doc) == null) {
            // Druckansicht? Dann den Original-Artikel versuchen – der hat meist das Standardformat.
            for (alt in RecipeParser.originalArticleCandidates(doc, location)) {
                val altDoc = try { connect(alt).get() } catch (e: Exception) { continue }
                if (RecipeParser.findJsonLdRecipe(altDoc) != null) {
                    return RecipeParser.parse(altDoc, altDoc.location().ifBlank { alt })
                }
            }
        }
        return RecipeParser.parse(doc, location)
    }

    /** Speichert ein Bild aus dem Netz lokal. Gibt den Dateipfad zurück oder null. */
    fun downloadImage(url: String, referer: String, id: String): String? = try {
        val bytes = connect(url).referrer(referer).ignoreContentType(true).maxBodySize(15_000_000).execute().bodyAsBytes()
        if (bytes.size < 500) null else writeImage(id, bytes)
    } catch (e: Exception) {
        null
    }

    /** Erstellt das PDF eines Rezepts im Cache und gibt die Datei zurück. */
    fun exportRecipePdf(recipe: Recipe): File {
        val bytes = recipe.imageFile?.let(::File)?.takeIf { it.exists() }?.readBytes()
            ?: recipe.imageUrl?.let { url ->
                try {
                    connect(url).referrer(recipe.sourceUrl).ignoreContentType(true).maxBodySize(15_000_000).execute().bodyAsBytes()
                } catch (e: Exception) {
                    null
                }
            }
        val bitmap = bytes?.let { decodeScaled(it) }
        try {
            return exportPdf(pdfFileName(recipe.title)) { writeRecipePdf(it, recipe, bitmap) }
        } finally {
            bitmap?.recycle()
        }
    }

    /** Schreibt ein PDF in den Cache (alte Exporte werden aufgeräumt). */
    fun exportPdf(fileName: String, write: (java.io.OutputStream) -> Unit): File {
        val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, fileName)
        f.outputStream().use(write)
        return f
    }

    // ------------------------------------------------------------ Wochenplan & Einkaufsliste

    private val planFile = File(context.filesDir, "weekplan.json")
    private val shoppingFile = File(context.filesDir, "shopping.json")
    private val shoppingSerializer = ListSerializer(ShoppingItem.serializer())

    fun loadPlan(): WeekPlan = try {
        if (planFile.exists()) json.decodeFromString(WeekPlan.serializer(), planFile.readText()).normalized()
        else WeekPlan()
    } catch (e: Exception) {
        WeekPlan()
    }

    @Synchronized
    fun savePlan(plan: WeekPlan) = writeAtomic(planFile, json.encodeToString(WeekPlan.serializer(), plan))

    fun loadShopping(): List<ShoppingItem> = try {
        if (shoppingFile.exists()) json.decodeFromString(shoppingSerializer, shoppingFile.readText()) else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    @Synchronized
    fun saveShopping(items: List<ShoppingItem>) = writeAtomic(shoppingFile, json.encodeToString(shoppingSerializer, items))

    private fun writeAtomic(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    // ------------------------------------------------------------ Sicherung

    fun exportBackup(target: Uri, data: BackupData) {
        context.contentResolver.openOutputStream(target)?.use { Backup.write(it, data) }
            ?: throw IOException("Datei konnte nicht geschrieben werden.")
    }

    fun importBackup(source: Uri): BackupData =
        context.contentResolver.openInputStream(source)?.use { Backup.read(it, imageDir) }
            ?: throw IOException("Datei konnte nicht gelesen werden.")

    /** Bilder, die zu keinem Rezept mehr gehören, löschen. */
    fun cleanupImages(recipes: List<Recipe>) {
        val used = recipes.mapNotNull { it.imageFile }.toSet()
        imageDir.listFiles()?.filter { it.absolutePath !in used }?.forEach { it.delete() }
    }

    /** Kopiert ein Foto aus der Galerie in den App-Speicher. */
    fun copyImage(uri: Uri, id: String): String? = try {
        context.contentResolver.openInputStream(uri)?.use { writeImage(id, it.readBytes()) }
    } catch (e: Exception) {
        null
    }

    fun deleteImage(path: String?) {
        path?.let { File(it).takeIf { f -> f.parentFile == imageDir }?.delete() }
    }

    private fun writeImage(id: String, bytes: ByteArray): String {
        // Neuer Dateiname bei jedem Wechsel, damit der Bild-Cache nicht das alte Bild zeigt.
        val f = File(imageDir, "$id-${System.currentTimeMillis()}.img")
        f.writeBytes(bytes)
        return f.absolutePath
    }

    private fun connect(url: String): Connection = Jsoup.connect(url)
        .userAgent(USER_AGENT)
        .header("Accept-Language", "de-DE,de;q=0.9,en;q=0.8")
        .followRedirects(true)
        .timeout(20_000)
        .maxBodySize(10_000_000)

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun pdfFileName(title: String): String {
            val base = title.replace(Regex("[^\\p{L}\\p{N} _-]+"), "").trim().replace(Regex("\\s+"), "_").take(60)
            return (base.ifEmpty { "Rezept" }) + ".pdf"
        }

        /** Holt die erste URL aus einem Text (z. B. "Schau mal: https://… " beim Teilen). */
        fun extractUrl(text: String): String? {
            Regex("https?://[^\\s<>\"]+").find(text)?.let { return it.value.trimEnd('.', ',', ')', '!', '?') }
            val t = text.trim()
            return if (t.isNotEmpty() && !t.contains(' ') && t.contains('.')) "https://$t" else null
        }
    }
}
