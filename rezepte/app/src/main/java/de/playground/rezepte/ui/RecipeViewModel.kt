package de.playground.rezepte.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.playground.rezepte.data.Backup
import de.playground.rezepte.data.BackupData
import de.playground.rezepte.data.BringClient
import de.playground.rezepte.data.BringCredentials
import de.playground.rezepte.data.RecipeStore
import de.playground.rezepte.data.writeShoppingPdf
import de.playground.rezepte.data.writeWeekPdf
import de.playground.rezepte.model.Category
import de.playground.rezepte.model.Recipe
import de.playground.rezepte.model.ShoppingItem
import de.playground.rezepte.model.WeekPlan
import de.playground.rezepte.parse.RecipeParser
import de.playground.rezepte.parse.ShoppingCategorizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface Screen {
    /** Startseite mit den Reitern Rezepte / Wochenplan / Einkaufsliste. */
    data object Home : Screen
    data object Import : Screen
    /** Bildauswahl – für einen neuen Entwurf (recipeId == null) oder ein gespeichertes Rezept. */
    data class PickImage(val recipeId: String?) : Screen
    data class Detail(val recipeId: String) : Screen
    /** Eingebauter Browser für Seiten, die den direkten Abruf blockieren. */
    data class Browser(val url: String) : Screen
}

/** Sortierung der Rezeptliste. */
enum class SortOrder(val label: String) {
    NEWEST("Neueste"),
    OLDEST("Älteste"),
    AZ("A–Z"),
    ZA("Z–A"),
    LABEL("Nach Label"),
}

enum class Tab(val label: String) { RECIPES("Rezepte"), WEEK("Wochenplan"), SHOPPING("Einkauf") }

/** Was als PDF exportiert wird. */
sealed interface PdfDoc {
    data class OfRecipe(val recipeId: String) : PdfDoc
    data object Week : PdfDoc
    data object Shopping : PdfDoc
}

/** Schritte beim Senden der Einkaufsliste an Bring!. */
sealed interface BringStep {
    data class Login(val error: String? = null, val working: Boolean = false) : BringStep
    data class ChooseList(val lists: List<BringClient.BringList>) : BringStep
}

sealed interface ImportState {
    data object Idle : ImportState
    data object Loading : ImportState
    /** [canUseBrowser]: Die Seite lässt sich evtl. über den eingebauten Browser holen. */
    data class Error(val message: String, val canUseBrowser: Boolean = false) : ImportState
}

class RecipeViewModel(app: Application) : AndroidViewModel(app) {

    private val store = RecipeStore(app)
    private val bringCreds = BringCredentials(app)

    var recipes by mutableStateOf<List<Recipe>>(emptyList())
        private set

    private val backStack = mutableStateListOf<Screen>(Screen.Home)
    val screen: Screen get() = backStack.last()

    var tab by mutableStateOf(Tab.RECIPES)

    private val prefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    /** Gewählte Sortierung – wird gespeichert. */
    var sortOrder by mutableStateOf(
        prefs.getString("sort", null)?.let { n -> SortOrder.entries.firstOrNull { it.name == n } } ?: SortOrder.NEWEST,
    )
        private set

    fun changeSort(order: SortOrder) {
        sortOrder = order
        prefs.edit().putString("sort", order.name).apply()
    }

    /** Deutsche Sortierung: Groß/klein und Umlaute wie "Ä" = "A". */
    private val collator = java.text.Collator.getInstance(java.util.Locale.GERMANY).apply {
        strength = java.text.Collator.PRIMARY
    }

    fun sorted(list: List<Recipe>): List<Recipe> = when (sortOrder) {
        SortOrder.NEWEST -> list.sortedByDescending { it.createdAt }
        SortOrder.OLDEST -> list.sortedBy { it.createdAt }
        SortOrder.AZ, SortOrder.LABEL -> list.sortedWith { a, b -> collator.compare(a.title, b.title) }
        SortOrder.ZA -> list.sortedWith { a, b -> collator.compare(b.title, a.title) }
    }

    // ------------------------------------------------------------ Labels

    /** Alle vergebenen Labels, alphabetisch. */
    val allLabels: List<String>
        get() = recipes.flatMap { it.labels }.distinct().sortedWith(collator)

    /** Aktiver Label-Filter: nur Rezepte, die ALLE gewählten Labels haben. Wird gespeichert. */
    var labelFilter by mutableStateOf(prefs.getStringSet("labelFilter", emptySet())!!.toSet())
        private set

    fun toggleLabelFilter(label: String) {
        saveLabelFilter(if (label in labelFilter) labelFilter - label else labelFilter + label)
    }

    fun clearLabelFilter() = saveLabelFilter(emptySet())

    private fun saveLabelFilter(f: Set<String>) {
        labelFilter = f
        prefs.edit().putStringSet("labelFilter", f).apply()
    }

    /** Rezepte nach Label-Filter (Labels, die es nicht mehr gibt, werden ignoriert). */
    fun filteredByLabels(list: List<Recipe>): List<Recipe> {
        val active = labelFilter.filter { it in allLabels }
        return if (active.isEmpty()) list else list.filter { r -> active.all { it in r.labels } }
    }

    /** Gruppen für "Nach Label": ein Rezept mit mehreren Labels steht in jeder Gruppe; null = ohne Label. */
    fun groupedByLabel(list: List<Recipe>): List<Pair<String?, List<Recipe>>> {
        val sortedList = sorted(list)
        val groups = allLabels.mapNotNull { l -> sortedList.filter { l in it.labels }.takeIf { it.isNotEmpty() }?.let { l to it } }
        val none = sortedList.filter { it.labels.isEmpty() }
        return groups + (if (none.isEmpty()) emptyList() else listOf(null to none))
    }

    /** Label an einem Rezept setzen oder entfernen. */
    fun setLabel(recipeId: String, label: String, on: Boolean) {
        persist(recipes.map { r ->
            if (r.id != recipeId) r
            else if (on) r.copy(labels = (r.labels + label).distinct().sortedWith(collator))
            else r.copy(labels = r.labels - label)
        })
    }

    /** Neues Label anlegen und dem Rezept geben. Gleich geschriebene Labels (groß/klein) werden zusammengelegt. */
    fun addLabel(recipeId: String, name: String) {
        val clean = name.trim().replace(Regex("\\s+"), " ").take(30)
        if (clean.isEmpty()) return
        val label = allLabels.firstOrNull { it.equals(clean, ignoreCase = true) } ?: clean
        setLabel(recipeId, label, true)
    }

    fun renameLabel(old: String, new: String) {
        val clean = new.trim().replace(Regex("\\s+"), " ").take(30)
        if (clean.isEmpty() || clean == old) return
        val target = allLabels.firstOrNull { it != old && it.equals(clean, ignoreCase = true) } ?: clean
        persist(recipes.map { r ->
            if (old !in r.labels) r else r.copy(labels = (r.labels - old + target).distinct().sortedWith(collator))
        })
        if (old in labelFilter) saveLabelFilter(labelFilter - old + target)
    }

    fun deleteLabel(label: String) {
        persist(recipes.map { r -> if (label in r.labels) r.copy(labels = r.labels - label) else r })
        if (label in labelFilter) saveLabelFilter(labelFilter - label)
    }

    var weekPlan by mutableStateOf(WeekPlan())
        private set

    var shopping by mutableStateOf<List<ShoppingItem>>(emptyList())
        private set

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
            weekPlan = withContext(Dispatchers.IO) { store.loadPlan() }
            val loaded = withContext(Dispatchers.IO) { store.loadShopping() }
            shopping = cleanUp(loaded)
            bringEmail = withContext(Dispatchers.IO) { bringCreds.email() }
            if (shopping != loaded) saveShopping(shopping)
        }
    }

    // ------------------------------------------------------------ Navigation

    fun navigate(s: Screen) {
        backStack.add(s)
    }

    fun back(): Boolean {
        if (backStack.size <= 1) {
            if (tab != Tab.RECIPES) {
                tab = Tab.RECIPES
                return true
            }
            return false
        }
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
        backStack.add(Screen.Home)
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
                importState = ImportState.Error(e.message ?: "Kein Rezept gefunden.", canUseBrowser = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                importState = ImportState.Error(e.message ?: "Die Seite konnte nicht geladen werden.", canUseBrowser = true)
            }
        }
    }

    /** Öffnet die eingegebene Adresse im eingebauten Browser. */
    fun openImportInBrowser() {
        val url = RecipeStore.extractUrl(urlInput) ?: return
        importState = ImportState.Idle
        navigate(Screen.Browser(url))
    }

    /** HTML einer Seite, auf der kein Rezept erkannt wurde (für "Seite teilen" zur Analyse). */
    var browserFailure by mutableStateOf<String?>(null)

    /** Rezept aus der Seite übernehmen, die gerade im eingebauten Browser angezeigt wird. */
    fun importFromBrowser(html: String, url: String) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val r = withContext(Dispatchers.Default) { store.recipeFromHtml(html, url) }
                draft = r
                if (screen is Screen.Browser) backStack.removeAt(backStack.lastIndex)
                navigate(Screen.PickImage(null))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                browserFailure = html
            } finally {
                busy = false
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
                backStack.retainAll { it == Screen.Home }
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

    fun pdfFileName(doc: PdfDoc): String = when (doc) {
        is PdfDoc.OfRecipe -> RecipeStore.pdfFileName(recipe(doc.recipeId)?.title ?: "Rezept")
        PdfDoc.Week -> "Wochenplan.pdf"
        PdfDoc.Shopping -> "Einkaufsliste.pdf"
    }

    /** Erstellt das PDF im Hintergrund und reicht die Datei an [then] weiter (im Haupt-Thread). */
    fun createPdf(doc: PdfDoc, then: (java.io.File) -> Unit) {
        if (busy) return
        val recipe = (doc as? PdfDoc.OfRecipe)?.let { recipe(it.recipeId) ?: return }
        val plan = weekPlan
        val items = shopping
        val titles = recipes.associate { it.id to it.title }
        busy = true
        viewModelScope.launch {
            try {
                val f = withContext(Dispatchers.IO) {
                    when (doc) {
                        is PdfDoc.OfRecipe -> store.exportRecipePdf(recipe!!)
                        PdfDoc.Week -> store.exportPdf(pdfFileName(doc)) { writeWeekPdf(it, plan) { id -> titles[id] } }
                        PdfDoc.Shopping -> store.exportPdf(pdfFileName(doc)) { writeShoppingPdf(it, items) }
                    }
                }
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
    fun savePdf(doc: PdfDoc, target: Uri) = createPdf(doc) { f ->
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

    // ------------------------------------------------------------ Wochenplan

    /** Setzt das Gericht des Tages (max. eins pro Tag – ein vorhandenes wird ersetzt). */
    fun addToDay(day: Int, recipeId: String) {
        if (weekPlan.days[day] == listOf(recipeId)) return
        savePlan(weekPlan.with(day, listOf(recipeId)))
    }

    fun removeFromDay(day: Int, recipeId: String) =
        savePlan(weekPlan.with(day, weekPlan.days[day].filterNot { it == recipeId }))

    fun clearWeek() = savePlan(WeekPlan())

    /** An welchen Tagen ist das Rezept geplant? */
    fun daysOf(recipeId: String): Set<Int> = weekPlan.days.indices.filter { recipeId in weekPlan.days[it] }.toSet()

    private fun savePlan(p: WeekPlan) {
        weekPlan = p
        viewModelScope.launch(writer) { store.savePlan(p) }
    }

    // ------------------------------------------------------------ Einkaufsliste

    /** Zutaten eines Rezepts zur Einkaufsliste – ersetzt vorhandene Einträge desselben Rezepts. */
    fun addRecipeToShopping(recipeId: String) {
        val r = recipe(recipeId) ?: return
        val items = itemsFor(r, 1)
        saveShopping(mergeDuplicates(shopping.filterNot { it.recipeId == recipeId } + items))
        message = "${items.size} Zutaten auf die Einkaufsliste gesetzt"
    }

    /** Einkaufsliste aus dem Wochenplan. [replace] = alte Liste vorher leeren. */
    fun shoppingFromWeek(replace: Boolean) {
        val counts = weekPlan.days.flatten().groupingBy { it }.eachCount()
        val planned = counts.mapNotNull { (id, n) -> recipe(id)?.let { it to n } }
        val ids = planned.map { it.first.id }.toSet()
        val base = if (replace) emptyList() else shopping.filterNot { it.recipeId in ids }
        saveShopping(mergeDuplicates(base + planned.flatMap { (r, n) -> itemsFor(r, n) }))
        tab = Tab.SHOPPING
        message = "Einkaufsliste für ${planned.size} Gerichte erstellt"
    }

    private fun itemsFor(r: Recipe, times: Int): List<ShoppingItem> {
        val label = if (times > 1) "${r.title} (${times}×)" else r.title
        return r.ingredients.flatMap { it.items }.flatMap { splitIngredient(it) }.map { text ->
            ShoppingItem(
                id = UUID.randomUUID().toString(),
                text = text,
                category = ShoppingCategorizer.categorize(text),
                recipeId = r.id,
                recipeTitle = label,
            )
        }
    }

    /** Überschriften raus, Emojis weg, Sammelzeilen ("Gewürze: Salz, Pfeffer …") aufteilen. */
    private fun splitIngredient(text: String): List<String> {
        val t = RecipeParser.stripPictographs(text)
        if (t.isEmpty() || RecipeParser.isGroupHeader(t)) return emptyList()
        return ShoppingCategorizer.splitLine(t)
    }

    /** Bereinigt eine (ältere) Liste: Überschriften entfernen, Sammelzeilen aufteilen, Doppelte zusammenfassen. */
    private fun cleanUp(items: List<ShoppingItem>): List<ShoppingItem> = mergeDuplicates(
        items.flatMap { item ->
            val parts = splitIngredient(item.text)
            when {
                parts == listOf(item.text) -> listOf(item)
                else -> parts.map { p ->
                    item.copy(id = UUID.randomUUID().toString(), text = p, category = ShoppingCategorizer.categorize(p))
                }
            }
        },
    )

    /**
     * Gleiche Einträge (z. B. "Salz" aus zwei Gerichten) werden eine Zeile;
     * dahinter stehen dann beide Gerichte.
     */
    private fun mergeDuplicates(items: List<ShoppingItem>): List<ShoppingItem> {
        val byKey = LinkedHashMap<String, ShoppingItem>()
        for (item in items) {
            val key = item.text.lowercase().replace(Regex("\\s+"), " ").trim() + "|" + item.checked
            val prev = byKey[key]
            byKey[key] = if (prev == null) item else prev.copy(
                recipeId = prev.recipeId.takeIf { it == item.recipeId },
                recipeTitle = (splitTitles(prev.recipeTitle) + splitTitles(item.recipeTitle)).distinct()
                    .joinToString(" · ").ifEmpty { null },
            )
        }
        return byKey.values.toList()
    }

    private fun splitTitles(t: String?) = t?.split(" · ")?.filter { it.isNotBlank() }.orEmpty()

    fun toggleItem(itemId: String) =
        saveShopping(shopping.map { if (it.id == itemId) it.copy(checked = !it.checked) else it })

    fun setCategory(itemId: String, category: Category) =
        saveShopping(shopping.map { if (it.id == itemId) it.copy(category = category) else it })

    fun removeItem(itemId: String) = saveShopping(shopping.filterNot { it.id == itemId })

    fun removeChecked() = saveShopping(shopping.filterNot { it.checked })

    fun clearShopping() = saveShopping(emptyList())

    private fun saveShopping(items: List<ShoppingItem>) {
        shopping = items
        viewModelScope.launch(writer) { store.saveShopping(items) }
    }

    // ------------------------------------------------------------ Sicherung (Export / Import)

    /** Gelesene, noch nicht übernommene Sicherung – die UI fragt: ersetzen oder ergänzen? */
    var pendingImport by mutableStateOf<BackupData?>(null)
        private set

    fun backupFileName(): String =
        "Rezepte-Sicherung-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.GERMANY).format(java.util.Date()) + ".zip"

    fun exportBackup(target: Uri) {
        if (busy) return
        busy = true
        val data = BackupData(createdAt = System.currentTimeMillis(), recipes = recipes, weekPlan = weekPlan, shopping = shopping)
        viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) { store.exportBackup(target, data) }
                "Gesichert: ${data.recipes.size} Rezepte, Wochenplan und Einkaufsliste"
            } catch (e: Exception) {
                "Sicherung fehlgeschlagen: ${e.message ?: "unbekannter Fehler"}"
            } finally {
                busy = false
            }
        }
    }

    fun readBackup(source: Uri) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                pendingImport = withContext(Dispatchers.IO) { store.importBackup(source) }
            } catch (e: Backup.InvalidBackup) {
                message = e.message
            } catch (e: Exception) {
                message = "Die Datei konnte nicht gelesen werden."
            } finally {
                busy = false
            }
        }
    }

    /** Übernimmt die gelesene Sicherung. [replace] = alles ersetzen, sonst ergänzen. */
    fun applyImport(replace: Boolean) {
        val d = pendingImport ?: return
        pendingImport = null
        val imported = d.recipes.filter { it.id.isNotBlank() }.map { r ->
            r.copy(ingredients = RecipeParser.regroup(r.ingredients, stripSymbols = true), steps = RecipeParser.regroup(r.steps))
        }
        val plan = d.weekPlan.normalized()
        if (replace) {
            persist(imported.sortedByDescending { it.createdAt })
            savePlan(WeekPlan(plan.days.map { day -> day.filter { id -> imported.any { it.id == id } } }))
            saveShopping(cleanUp(d.shopping))
            message = "Wiederhergestellt: ${imported.size} Rezepte"
        } else {
            val ids = recipes.map { it.id }.toSet()
            val urls = recipes.map { it.sourceUrl }.toSet()
            val added = imported.filter { it.id !in ids && it.sourceUrl !in urls }
            val all = recipes + added
            persist(all.sortedByDescending { it.createdAt })
            // Ergänzen: freie Tage bekommen das Gericht aus der Sicherung, belegte bleiben
            savePlan(WeekPlan(List(7) { i ->
                (weekPlan.days[i] + plan.days[i]).filter { id -> all.any { it.id == id } }.take(1)
            }))
            saveShopping(mergeDuplicates(shopping + cleanUp(d.shopping)))
            message = "Ergänzt: ${added.size} neue Rezepte"
        }
        val keep = recipes
        viewModelScope.launch(writer) { store.cleanupImages(keep) }
    }

    fun dismissBackupImport() {
        pendingImport = null
        val keep = recipes
        viewModelScope.launch(writer) { store.cleanupImages(keep) }
    }

    // ------------------------------------------------------------ Einkaufsliste → Bring! (inoffizielle Schnittstelle)

    var bringStep by mutableStateOf<BringStep?>(null)
        private set

    var bringEmail by mutableStateOf<String?>(null)
        private set

    /** Offene Einträge der Einkaufsliste an Bring! senden – fragt bei Bedarf nach Login bzw. Liste. */
    fun sendShoppingToBring() {
        if (busy) return
        if (BringClient.toBringItems(shopping).isEmpty()) {
            message = "Keine offenen Einträge zum Senden."
            return
        }
        busy = true
        viewModelScope.launch {
            val creds = withContext(Dispatchers.IO) { bringCreds.load() }
            if (creds == null) {
                busy = false
                bringStep = BringStep.Login()
                return@launch
            }
            runBring(creds.first, creds.second, listUuid = bringCreds.listUuid)
        }
    }

    fun bringLogin(email: String, password: String) {
        bringStep = BringStep.Login(working = true)
        viewModelScope.launch { runBring(email.trim(), password, listUuid = null, saveLogin = true) }
    }

    fun chooseBringList(list: BringClient.BringList) {
        bringStep = null
        bringCreds.listUuid = list.uuid
        sendShoppingToBring()
    }

    fun dismissBring() {
        bringStep = null
        busy = false
    }

    fun bringLogout() {
        bringCreds.clear()
        bringEmail = null
        message = "Von Bring! abgemeldet"
    }

    private suspend fun runBring(email: String, password: String, listUuid: String?, saveLogin: Boolean = false) {
        busy = true
        val items = BringClient.toBringItems(shopping)
        try {
            val result = withContext(Dispatchers.IO) {
                val client = BringClient(email, password)
                client.login()
                if (saveLogin) bringCreds.save(email, password)
                val lists = client.lists()
                val target = lists.firstOrNull { it.uuid == listUuid } ?: lists.singleOrNull()
                if (target == null) return@withContext lists
                client.addItems(target.uuid, items)
                bringCreds.listUuid = target.uuid
                target
            }
            when (result) {
                is BringClient.BringList -> {
                    bringStep = null
                    message = "${items.size} Artikel an Bring! gesendet (Liste „${result.name}“)"
                }
                is List<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    val lists = result as List<BringClient.BringList>
                    if (lists.isEmpty()) {
                        bringStep = null
                        message = "In deinem Bring!-Konto gibt es keine Liste."
                    } else {
                        bringStep = BringStep.ChooseList(lists)
                    }
                }
            }
            if (saveLogin) bringEmail = email
        } catch (e: BringClient.AuthFailed) {
            if (!saveLogin) withContext(Dispatchers.IO) { bringCreds.clear() }
            bringEmail = null
            bringStep = BringStep.Login(error = e.message)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            bringStep = if (saveLogin) BringStep.Login(error = e.message ?: "Verbindung zu Bring! fehlgeschlagen.") else null
            if (!saveLogin) message = e.message ?: "Verbindung zu Bring! fehlgeschlagen."
        } finally {
            busy = false
        }
    }

    // ------------------------------------------------------------ Verwalten

    fun delete(id: String) {
        val r = recipe(id) ?: return
        persist(recipes.filterNot { it.id == id })
        if (daysOf(id).isNotEmpty()) savePlan(weekPlan.withoutRecipe(id))
        viewModelScope.launch(Dispatchers.IO) { store.deleteImage(r.imageFile) }
        back()
    }

    private fun persist(list: List<Recipe>) {
        recipes = list
        viewModelScope.launch(writer) { store.saveAll(list) }
    }
}
