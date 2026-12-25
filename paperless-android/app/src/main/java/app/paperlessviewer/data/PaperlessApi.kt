package app.paperlessviewer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(message: String, val code: Int = 0) : IOException(message) {
    /** The token is no longer valid: the user has to log in again. */
    val isAuthError: Boolean get() = code == 401
}

private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

private fun baseClient(): OkHttpClient.Builder = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)

/** Client for the paperless-ngx REST API, authenticated with an API token. */
class PaperlessApi(val baseUrl: String, token: String) {

    /** Shared with the image loader so thumbnails carry the token too. */
    val client: OkHttpClient = baseClient()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("Authorization", "Token $token")
                    .build()
            )
        }
        .build()

    private fun url(path: String): HttpUrl.Builder = "$baseUrl/api/$path".toHttpUrl().newBuilder()

    fun thumbnailUrl(id: Int) = "$baseUrl/api/documents/$id/thumb/"
    fun previewUrl(id: Int) = "$baseUrl/api/documents/$id/preview/"
    fun webUrl(id: Int) = "$baseUrl/documents/$id/details"

    suspend fun documents(page: Int, filter: DocumentFilter, pageSize: Int = 25): PageResult<Document> {
        val url = url("documents/")
            .addQueryParameter("page", page.toString())
            .addQueryParameter("page_size", pageSize.toString())
            .addQueryParameter("truncate_content", "true")
        if (filter.query.isNotBlank()) {
            // Full-text search; results come ordered by relevance.
            url.addQueryParameter("query", filter.query.trim())
        } else {
            url.addQueryParameter("ordering", "-created")
        }
        filter.correspondentId?.let { url.addQueryParameter("correspondent__id", it.toString()) }
        filter.documentTypeId?.let { url.addQueryParameter("document_type__id", it.toString()) }
        filter.tagId?.let { url.addQueryParameter("tags__id__all", it.toString()) }
        return get(url.build())
    }

    suspend fun document(id: Int): Document = get(url("documents/$id/").build())

    @Volatile private var cachedLookups: Lookups? = null

    /** Correspondents, document types and tags; cached until [refresh] is set. */
    suspend fun lookups(refresh: Boolean = false): Lookups {
        if (!refresh) cachedLookups?.let { return it }
        val correspondents: PageResult<Named> = get(url("correspondents/").addQueryParameter("page_size", "100000").build())
        val types: PageResult<Named> = get(url("document_types/").addQueryParameter("page_size", "100000").build())
        val tags: PageResult<Tag> = get(url("tags/").addQueryParameter("page_size", "100000").build())
        return Lookups(
            correspondents = correspondents.results.associateBy { it.id },
            documentTypes = types.results.associateBy { it.id },
            tags = tags.results.associateBy { it.id },
        ).also { cachedLookups = it }
    }

    /** Downloads [url] into [target] and returns the response's MIME type. */
    suspend fun download(url: String, target: File): String = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            response.ensureSuccess()
            val body = response.body ?: throw ApiException("Leere Antwort vom Server")
            target.parentFile?.mkdirs()
            val tmp = File(target.path + ".part")
            tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            if (!tmp.renameTo(target)) throw IOException("Datei konnte nicht gespeichert werden")
            body.contentType()?.let { "${it.type}/${it.subtype}" } ?: "application/octet-stream"
        }
    }

    private suspend inline fun <reified T> get(url: HttpUrl): T = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).header("Accept", "application/json").build())
            .execute().use { response ->
                response.ensureSuccess()
                json.decodeFromString<T>(response.body!!.string())
            }
    }

    companion object {
        /**
         * Turns what the user typed into a base URL: adds https:// when no scheme is
         * given and drops trailing slashes and a trailing /api.
         */
        fun normalizeUrl(input: String): String? {
            var s = input.trim()
            if (s.isEmpty()) return null
            if (!s.contains("://")) s = "https://$s"
            s = s.trimEnd('/')
            if (s.endsWith("/api")) s = s.removeSuffix("/api")
            return s.toHttpUrlOrNull()?.let { s }
        }

        /** Exchanges username and password for an API token. */
        suspend fun login(baseUrl: String, username: String, password: String): String =
            withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url("$baseUrl/api/token/")
                    .header("Accept", "application/json")
                    .post(FormBody.Builder().add("username", username).add("password", password).build())
                    .build()
                baseClient().build().newCall(request).execute().use { response ->
                    if (response.code == 400) throw ApiException("Benutzername oder Passwort falsch", 400)
                    response.ensureSuccess()
                    json.decodeFromString<TokenResponse>(response.body!!.string()).token
                }
            }

        private fun Response.ensureSuccess() {
            if (isSuccessful) return
            val msg = when (code) {
                401, 403 -> "Nicht angemeldet oder keine Berechtigung"
                404 -> "Nicht gefunden – stimmt die Server-Adresse?"
                in 500..599 -> "Serverfehler ($code)"
                else -> "Fehler $code"
            }
            throw ApiException(msg, code)
        }
    }
}

/** A user-readable message for any error from the API or the network. */
fun Throwable.userMessage(): String = when (this) {
    is ApiException -> message ?: "Fehler"
    is java.net.UnknownHostException -> "Server nicht gefunden – Adresse prüfen"
    is java.net.ConnectException -> "Keine Verbindung zum Server"
    is java.net.SocketTimeoutException -> "Zeitüberschreitung – Server antwortet nicht"
    is javax.net.ssl.SSLException -> "TLS/Zertifikatsfehler: ${message ?: ""}"
    is kotlinx.serialization.SerializationException -> "Unerwartete Antwort – ist das ein Paperless-Server?"
    else -> message ?: javaClass.simpleName
}
