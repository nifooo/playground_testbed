package de.playground.rezepte.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.playground.rezepte.data.RecipeStore
import de.playground.rezepte.model.Recipe
import de.playground.rezepte.parse.RecipeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface Screen {
    data object List : Screen
    data object Import : Screen
    /** Bildauswahl – für einen neuen Entwurf (recipeId == null) oder ein gespeichertes Rezept. */
    data class PickImage(val recipeId: String?) : Screen
    data class Detail(val recipeId: String) : Screen
}

sealed interface ImportState {
    data object Idle : ImportState
    data object Loading : ImportState
    data class Error(val message: String) : ImportState
}

class RecipeViewModel(app: Application) : AndroidViewModel(app) {

    private val store = RecipeStore(app)

    var recipes by mutableStateOf<List<Recipe>>(emptyList())
        private set

    private val backStack = mutableStateListOf<Screen>(Screen.List)
    val screen: Screen get() = backStack.last()

    var urlInput by mutableStateOf("")
    var importState by mutableStateOf<ImportState>(ImportState.Idle)
        private set

    /** Frisch geholtes, noch nicht gespeichertes Rezept. */
    var draft by mutableStateOf<Recipe?>(null)
        private set

    var busy by mutableStateOf(false)
        private set

    private var importJob: Job? = null

    /** Ein einzelner Schreib-Thread, damit Speichervorgänge nicht durcheinander geraten. */
    private val writer = Dispatchers.IO.limitedParallelism(1)

    init {
        viewModelScope.launch {
            recipes = withContext(Dispatchers.IO) { store.load() }.sortedByDescending { it.createdAt }
        }
    }

    // ------------------------------------------------------------ Navigation

    fun navigate(s: Screen) {
        backStack.add(s)
    }

    fun back(): Boolean {
        if (backStack.size <= 1) return false
        val leaving = backStack.removeAt(backStack.lastIndex)
        if (leaving is Screen.Import) cancelImport()
        return true
    }

    fun recipe(id: String) = recipes.firstOrNull { it.id == id }

    // ------------------------------------------------------------ Import

    /** Von außen geteilter Text (z. B. "Teilen → Rezepte" im Browser). */
    fun onShared(text: String) {
        val url = RecipeStore.extractUrl(text) ?: return
        urlInput = url
        backStack.clear()
        backStack.add(Screen.List)
        backStack.add(Screen.Import)
        startImport()
    }

    fun startImport() {
        val url = RecipeStore.extractUrl(urlInput)
        if (url == null) {
            importState = ImportState.Error("Bitte eine gültige Adresse (URL) eingeben.")
            return
        }
        urlInput = url
        importState = ImportState.Loading
        importJob?.cancel()
        importJob = viewModelScope.launch {
            try {
                val r = withContext(Dispatchers.IO) { store.fetchRecipe(url) }
                draft = r
                importState = ImportState.Idle
                if (screen is Screen.Import) navigate(Screen.PickImage(null))
            } catch (e: RecipeParser.NoRecipeFound) {
                importState = ImportState.Error(e.message ?: "Kein Rezept gefunden.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                importState = ImportState.Error(e.message ?: "Die Seite konnte nicht geladen werden.")
            }
        }
    }

    private fun cancelImport() {
        importJob?.cancel()
        importState = ImportState.Idle
    }

    // ------------------------------------------------------------ Bilder

    fun candidatesFor(recipeId: String?): List<String> =
        (if (recipeId == null) draft else recipe(recipeId))?.imageCandidates.orEmpty()

    fun selectedImageFor(recipeId: String?): String? =
        (if (recipeId == null) draft else recipe(recipeId))?.imageUrl

    /** Bild aus der Webseite gewählt (url) bzw. "kein Bild" (url == null). */
    fun chooseWebImage(recipeId: String?, url: String?) = applyImage(recipeId) { r, id ->
        if (url == null) r.copy(imageUrl = null, imageFile = null)
        else r.copy(imageUrl = url, imageFile = store.downloadImage(url, r.sourceUrl, id))
    }

    fun chooseOwnImage(recipeId: String?, uri: Uri) = applyImage(recipeId) { r, id ->
        r.copy(imageUrl = null, imageFile = store.copyImage(uri, id))
    }

    private fun applyImage(recipeId: String?, change: (Recipe, String) -> Recipe) {
        if (busy) return
        val base = (if (recipeId == null) draft else recipe(recipeId)) ?: return
        busy = true
        viewModelScope.launch {
            val id = recipeId ?: UUID.randomUUID().toString()
            val updated = withContext(Dispatchers.IO) {
                val oldFile = base.imageFile
                change(base, id).copy(id = id).also { if (oldFile != it.imageFile) store.deleteImage(oldFile) }
            }
            if (recipeId == null) {
                // Neues Rezept speichern und anzeigen
                val saved = updated.copy(createdAt = System.currentTimeMillis())
                persist(listOf(saved) + recipes)
                draft = null
                urlInput = ""
                backStack.retainAll { it == Screen.List }
                backStack.add(Screen.Detail(id))
            } else {
                persist(recipes.map { if (it.id == id) updated else it })
                back()
            }
            busy = false
        }
    }

    // ------------------------------------------------------------ PDF

    /** Kurze Meldung für die Snackbar (z. B. "PDF gespeichert"). */
    var message by mutableStateOf<String?>(null)

    /** Erstellt das PDF im Hintergrund und reicht die Datei an [then] weiter (im Haupt-Thread). */
    fun createPdf(id: String, then: (java.io.File) -> Unit) {
        val r = recipe(id) ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val f = withContext(Dispatchers.IO) { store.exportPdf(r) }
                then(f)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "PDF konnte nicht erstellt werden."
            } finally {
                busy = false
            }
        }
    }

    /** Speichert das PDF an den vom Nutzer gewählten Ort (Ergebnis von "Datei erstellen"). */
    fun savePdf(id: String, target: Uri) = createPdf(id) { f ->
        viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(target)?.use { out ->
                        f.inputStream().use { it.copyTo(out) }
                    } ?: error("kein Ziel")
                }
                "PDF gespeichert"
            } catch (e: Exception) {
                "PDF konnte nicht gespeichert werden."
            }
        }
    }

    // ------------------------------------------------------------ Verwalten

    fun delete(id: String) {
        val r = recipe(id) ?: return
        persist(recipes.filterNot { it.id == id })
        viewModelScope.launch(Dispatchers.IO) { store.deleteImage(r.imageFile) }
        back()
    }

    private fun persist(list: List<Recipe>) {
        recipes = list
        viewModelScope.launch(writer) { store.saveAll(list) }
    }
}
