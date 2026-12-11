package com.orga.app.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException

data class ProjectEntry(
    val name: String,
    val uri: String,
    val documentId: String,
    val isDirectory: Boolean,
    val size: Long,
    val mimeType: String
)

/**
 * Project-folder access through the Storage Access Framework: the user picks a
 * folder, Android grants read/write on that tree only. No broad storage
 * permission is ever requested.
 */
object ProjectFiles {

    private val textExtensions = setOf(
        "txt", "md", "markdown", "kt", "java", "kts", "py", "js", "ts", "tsx", "jsx",
        "json", "xml", "yml", "yaml", "toml", "gradle", "html", "css", "csv", "log",
        "sh", "sql", "c", "h", "cpp", "hpp", "rs", "go", "php", "rb", "swift", "dart"
    )

    fun isTextEntry(name: String, mimeType: String): Boolean {
        if (mimeType.startsWith("text/")) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in textExtensions
    }

    fun listChildren(context: Context, treeUri: Uri, folderDocumentUri: Uri = treeUri): List<ProjectEntry> {
        val folderDocId = if (folderDocumentUri == treeUri) {
            DocumentsContract.getTreeDocumentId(treeUri)
        } else {
            DocumentsContract.getDocumentId(folderDocumentUri)
        }
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        val entries = mutableListOf<ProjectEntry>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: docId
                val mime = cursor.getString(mimeCol) ?: ""
                val entryUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                entries.add(
                    ProjectEntry(
                        name = name,
                        uri = entryUri.toString(),
                        documentId = docId,
                        isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                        size = if (cursor.isNull(sizeCol)) -1 else cursor.getLong(sizeCol),
                        mimeType = mime
                    )
                )
            }
        }
        return entries.sortedWith(compareByDescending<ProjectEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun readText(context: Context, uri: Uri, maxBytes: Int = MAX_READ_BYTES): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Fichier illisible")
        return stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (total < maxBytes) {
                val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                if (read < 0) break
                out.write(buffer, 0, read)
                total += read
            }
            String(out.toByteArray(), Charsets.UTF_8)
        }
    }

    fun writeText(context: Context, uri: Uri, text: String) {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "w")
            ?: throw IOException("Fichier non modifiable")
        descriptor.use { pfd ->
            java.io.FileOutputStream(pfd.fileDescriptor).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    /** Creates a subdirectory in [parentUri]; returns its uri. */
    fun createDirectory(context: Context, parentUri: Uri, name: String): Uri {
        val safeName = name.substringAfterLast('/').substringAfterLast('\\').trim()
            .ifBlank { "dossier" }
        return DocumentsContract.createDocument(
            context.contentResolver, parentUri, DocumentsContract.Document.MIME_TYPE_DIR, safeName
        ) ?: throw IOException("Création de dossier impossible (permission d'écriture ?)")
    }

    /** Creates a new document in [folderUri]; returns its uri string. */
    fun createFile(context: Context, folderUri: Uri, fileName: String, content: String): String {
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
            .ifBlank { "nouveau-fichier.txt" }
        val created = DocumentsContract.createDocument(
            context.contentResolver, folderUri, "text/plain", safeName
        ) ?: throw IOException("Création impossible (permission d'écriture ?)")
        writeText(context, created, content)
        return created.toString()
    }

    const val MAX_READ_BYTES = 100_000
}
