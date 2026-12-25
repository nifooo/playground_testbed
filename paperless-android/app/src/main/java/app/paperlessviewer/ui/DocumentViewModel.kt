package app.paperlessviewer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.paperlessviewer.data.Document
import app.paperlessviewer.data.Lookups
import app.paperlessviewer.data.PaperlessApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Preview {
    data object Loading : Preview
    data class Ready(val file: File, val mimeType: String) : Preview {
        val isPdf get() = mimeType == "application/pdf"
        val isImage get() = mimeType.startsWith("image/")
    }
    data class Failed(val error: Throwable) : Preview
}

class DocumentViewModel(
    private val api: PaperlessApi,
    private val id: Int,
    private val cacheDir: File,
) : ViewModel() {
    var document by mutableStateOf<Document?>(null)
        private set
    var documentError by mutableStateOf<Throwable?>(null)
        private set
    var lookups by mutableStateOf(Lookups())
        private set
    var preview by mutableStateOf<Preview>(Preview.Loading)
        private set

    init {
        viewModelScope.launch { runCatching { api.lookups() }.onSuccess { lookups = it } }
        load()
    }

    fun load() {
        documentError = null
        preview = Preview.Loading
        viewModelScope.launch {
            val doc = try {
                api.document(id).also { document = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                documentError = e
                preview = Preview.Failed(e)
                return@launch
            }
            preview = try {
                downloadPreview(doc)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Preview.Failed(e)
            }
        }
    }

    /**
     * Fetches the preview (the archived PDF, or the original when there is none) into
     * the cache, named after the document title so that sharing keeps a sensible name.
     */
    private suspend fun downloadPreview(doc: Document): Preview.Ready {
        val dir = File(cacheDir, "docs/${doc.id}")
        withContext(Dispatchers.IO) {
            dir.deleteRecursively()
            dir.mkdirs()
        }
        val tmp = File(dir, "download")
        val mime = api.download(api.previewUrl(doc.id), tmp)
        val ext = when {
            mime == "application/pdf" -> "pdf"
            mime.startsWith("image/") -> mime.substringAfter('/').substringBefore('+').replace("jpeg", "jpg")
            else -> doc.originalFileName?.substringAfterLast('.', "")?.ifBlank { null } ?: "bin"
        }
        val name = doc.title.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").trim().take(100).ifBlank { "dokument-${doc.id}" }
        val file = File(dir, "$name.$ext")
        withContext(Dispatchers.IO) { tmp.renameTo(file) }
        return Preview.Ready(file, mime)
    }
}
