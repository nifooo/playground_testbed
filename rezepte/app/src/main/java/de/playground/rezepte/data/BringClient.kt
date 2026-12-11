package de.playground.rezepte.data

import de.playground.rezepte.model.ShoppingItem
import de.playground.rezepte.parse.ShoppingCategorizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jsoup.Connection
import org.jsoup.Jsoup
import java.io.IOException
import java.util.UUID

/**
 * Minimaler Client für die (inoffizielle) Bring!-Schnittstelle, wie sie auch die Bring!-App
 * und das Open-Source-Paket "bring-api" (Home Assistant) nutzen:
 *  - POST v2/bringauth                      → Anmeldung mit E-Mail/Passwort
 *  - GET  bringusers/{uuid}/lists           → Listen des Nutzers
 *  - PUT  v2/bringlists/{listUuid}/items    → Artikel hinzufügen (Batch)
 *  - PUT  v2/bringlists/{listUuid}          → Ausweichweg, ein Artikel pro Anfrage
 * Bring! kann diese Schnittstelle jederzeit ändern.
 */
class BringClient(private val email: String, private val password: String) {

    class AuthFailed : IOException("Anmeldung bei Bring! fehlgeschlagen – E-Mail oder Passwort stimmen nicht.")

    data class BringList(val uuid: String, val name: String)

    private val json = Json { ignoreUnknownKeys = true }
    private var token: String? = null
    private var uuid: String? = null
    private var publicUuid: String? = null

    fun login() {
        val r = request("v2/bringauth", Connection.Method.POST, authorized = false)
            .data("email", email)
            .data("password", password)
            .execute()
        if (r.statusCode() == 401 || r.statusCode() == 400) throw AuthFailed()
        check(r, "Anmeldung")
        val o = json.parseToJsonElement(r.body()) as JsonObject
        uuid = o.str("uuid")
        publicUuid = o.str("publicUuid")
        token = "${o.str("token_type") ?: "Bearer"} ${o.str("access_token")}"
        if (uuid == null || o.str("access_token") == null) throw IOException("Unerwartete Antwort von Bring!.")
    }

    fun lists(): List<BringList> {
        val r = request("bringusers/$uuid/lists", Connection.Method.GET).execute()
        check(r, "Listen laden")
        val lists = (json.parseToJsonElement(r.body()) as JsonObject)["lists"] as? JsonArray ?: return emptyList()
        return lists.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            BringList(o.str("listUuid") ?: return@mapNotNull null, o.str("name") ?: "Einkaufsliste")
        }
    }

    /** Fügt Artikel (Name, Beschreibung/Menge) der Liste hinzu. */
    fun addItems(listUuid: String, items: List<Pair<String, String>>) {
        if (items.isEmpty()) return
        val body = buildJsonObject {
            put("changes", buildJsonArray {
                items.forEach { (name, spec) ->
                    add(buildJsonObject {
                        put("accuracy", "0.0")
                        put("altitude", "0.0")
                        put("latitude", "0.0")
                        put("longitude", "0.0")
                        put("itemId", name)
                        put("spec", spec)
                        put("uuid", UUID.randomUUID().toString())
                        put("operation", "TO_PURCHASE")
                    })
                }
            })
            put("sender", "")
        }
        val batch = request("v2/bringlists/$listUuid/items", Connection.Method.PUT)
            .header("Content-Type", "application/json")
            .requestBody(body.toString())
            .execute()
        if (batch.statusCode() in 200..299) return
        if (batch.statusCode() == 401) throw AuthFailed()

        // Ausweichweg: ältere Schnittstelle, ein Artikel pro Anfrage (Formular-Daten)
        for ((name, spec) in items) {
            val r = request("v2/bringlists/$listUuid", Connection.Method.PUT)
                .data("uuid", listUuid)
                .data("purchase", name)
                .data("specification", spec)
                .data("recently", "")
                .data("remove", "")
                .data("sender", "null")
                .execute()
            if (r.statusCode() == 401) throw AuthFailed()
            if (r.statusCode() !in 200..299) {
                throw IOException(
                    "Bring! meldet Fehler ${batch.statusCode()}${batch.detail()} / ${r.statusCode()}${r.detail()} (Artikel senden).",
                )
            }
        }
    }

    /** Zusatzinfos für die Fehlermeldung (Weiterleitung, erlaubte Methoden). */
    private fun Connection.Response.detail(): String = listOfNotNull(
        header("Allow")?.let { "erlaubt: $it" },
        header("Location")?.let { "→ $it" },
    ).joinToString(", ").let { if (it.isEmpty()) "" else " [$it]" }

    private fun request(path: String, method: Connection.Method, authorized: Boolean = true): Connection {
        val c = Jsoup.connect(BASE + path)
            .method(method)
            .ignoreContentType(true)
            .ignoreHttpErrors(true)
            .followRedirects(false)
            .timeout(20_000)
            .header("X-BRING-API-KEY", API_KEY)
            .header("X-BRING-CLIENT", "android")
            .header("X-BRING-APPLICATION", "bring")
            .header("X-BRING-COUNTRY", "DE")
        if (authorized) {
            c.header("Authorization", token ?: "")
            c.header("X-BRING-USER-UUID", uuid ?: "")
            c.header("X-BRING-PUBLIC-USER-UUID", publicUuid ?: "")
        }
        return c
    }

    private fun check(r: Connection.Response, what: String) {
        if (r.statusCode() == 401) throw AuthFailed()
        if (r.statusCode() !in 200..299) throw IOException("Bring! meldet Fehler ${r.statusCode()} ($what).")
    }

    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() && it != "null" }

    companion object {
        private const val BASE = "https://api.getbring.com/rest/"
        // Öffentlich bekannter Schlüssel der Bring!-Web-/App-Clients (siehe bring-api, const.py)
        private const val API_KEY = "cof4Nc6D8saplXjE3h3HXqHH8m7VU2i1Gs0g85Sp"

        /**
         * Einkaufsliste → Bring!-Artikel: Name ohne Menge, Menge/Zusatz als Beschreibung.
         * "150 g Möhren" → ("Möhren", "150 g"); "330 ml Möhrensaft (ungesüßt)" → ("Möhrensaft", "330 ml, ungesüßt").
         * Gleiche Artikel werden zusammengefasst ("Salz": "1 Prise + 2 TL").
         */
        fun toBringItems(items: List<ShoppingItem>): List<Pair<String, String>> {
            val merged = LinkedHashMap<String, Pair<String, MutableList<String>>>()
            for (item in items.filterNot { it.checked }) {
                val (name, spec) = split(item.text)
                val entry = merged.getOrPut(name.lowercase()) { name to mutableListOf() }
                if (spec.isNotEmpty() && spec !in entry.second) entry.second.add(spec)
            }
            return merged.values.map { (name, specs) -> name to specs.joinToString(" + ") }
        }

        fun split(text: String): Pair<String, String> {
            val t = text.trim()
            val nameWithExtras = ShoppingCategorizer.nameOf(t)
            val quantity = if (t.endsWith(nameWithExtras)) t.dropLast(nameWithExtras.length).trim() else ""
            // Zusätze in Klammern oder nach Komma gehören in die Beschreibung
            val extras = mutableListOf<String>()
            var name = nameWithExtras
            Regex("\\(([^)]*)\\)").findAll(name).forEach { extras.add(it.groupValues[1].trim()) }
            name = name.replace(Regex("\\s*\\([^)]*\\)"), "")
            if (',' in name) {
                extras.add(name.substringAfter(',').trim())
                name = name.substringBefore(',')
            }
            name = name.trim().replaceFirstChar { it.uppercase() }
            val spec = (listOf(quantity) + extras).filter { it.isNotBlank() }.joinToString(", ")
            return (name.ifEmpty { t }) to spec
        }
    }
}
