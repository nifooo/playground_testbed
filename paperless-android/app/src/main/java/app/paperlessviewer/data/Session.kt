package app.paperlessviewer.data

import android.content.Context

data class Session(val baseUrl: String, val token: String, val username: String)

/** Keeps the server address and the API token (never the password). */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    fun load(): Session? {
        val url = prefs.getString(KEY_URL, null) ?: return null
        val token = prefs.getString(KEY_TOKEN, null) ?: return null
        return Session(url, token, prefs.getString(KEY_USER, "") ?: "")
    }

    fun lastUrl(): String = prefs.getString(KEY_URL, "") ?: ""

    fun save(session: Session) {
        prefs.edit()
            .putString(KEY_URL, session.baseUrl)
            .putString(KEY_TOKEN, session.token)
            .putString(KEY_USER, session.username)
            .apply()
    }

    /** Forgets the token but keeps the server address for the next login. */
    fun clear() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_USER).apply()
    }

    private companion object {
        const val KEY_URL = "url"
        const val KEY_TOKEN = "token"
        const val KEY_USER = "user"
    }
}
