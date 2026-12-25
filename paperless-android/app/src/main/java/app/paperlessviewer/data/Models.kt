package app.paperlessviewer.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PageResult<T>(
    val count: Int = 0,
    val next: String? = null,
    val results: List<T> = emptyList(),
)

@Serializable
data class Document(
    val id: Int,
    val title: String = "",
    val content: String? = null,
    val created: String? = null,
    val added: String? = null,
    val correspondent: Int? = null,
    @SerialName("document_type") val documentType: Int? = null,
    @SerialName("storage_path") val storagePath: Int? = null,
    val tags: List<Int> = emptyList(),
    @SerialName("archive_serial_number") val archiveSerialNumber: Int? = null,
    @SerialName("original_file_name") val originalFileName: String? = null,
    @SerialName("page_count") val pageCount: Int? = null,
    val notes: List<Note> = emptyList(),
)

@Serializable
data class Note(
    val id: Int,
    val note: String = "",
    val created: String? = null,
)

/** Correspondents and document types: everything we need is id and name. */
@Serializable
data class Named(
    val id: Int,
    val name: String = "",
)

@Serializable
data class Tag(
    val id: Int,
    val name: String = "",
    val color: String? = null,
    @SerialName("text_color") val textColor: String? = null,
)

@Serializable
data class TokenResponse(val token: String)

/** Lookup tables used to turn the ids in a [Document] into names. */
data class Lookups(
    val correspondents: Map<Int, Named> = emptyMap(),
    val documentTypes: Map<Int, Named> = emptyMap(),
    val tags: Map<Int, Tag> = emptyMap(),
)

data class DocumentFilter(
    val query: String = "",
    val correspondentId: Int? = null,
    val documentTypeId: Int? = null,
    val tagId: Int? = null,
) {
    val isActive: Boolean get() = correspondentId != null || documentTypeId != null || tagId != null
}
