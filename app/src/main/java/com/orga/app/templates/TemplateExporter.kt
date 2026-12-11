package com.orga.app.templates

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.orga.app.files.ProjectFiles
import java.io.File
import java.io.IOException

/**
 * Writes templates to the device locally:
 * - as a .zip in Downloads/OrgaTemplates (MediaStore on API 29+, app folder below),
 * - or as real files inside the user's SAF project folder.
 */
object TemplateExporter {

    /** Saves `<templateId>.zip` in Downloads/OrgaTemplates. Returns a human-readable location. */
    fun saveZipToDownloads(context: Context, template: AppTemplate): String {
        val zipBytes = TemplateLibrary.createZipBytes(template)
        val fileName = "${template.id}.zip"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/OrgaTemplates")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Création dans Téléchargements impossible")
            context.contentResolver.openOutputStream(uri)?.use { it.write(zipBytes) }
                ?: throw IOException("Écriture du zip impossible")
            return "Téléchargements/OrgaTemplates/$fileName"
        }
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.resolve("OrgaTemplates")
            ?: context.filesDir.resolve("OrgaTemplates/downloads")
        dir.mkdirs()
        val file = File(dir, fileName)
        file.writeBytes(zipBytes)
        return file.absolutePath
    }

    /**
     * Creates `<templateId>/` inside [parentFolderUri] (SAF tree) with every file
     * of the template, creating intermediate folders as needed.
     * Returns the created root folder uri string.
     */
    fun createInProjectFolder(context: Context, parentFolderUri: Uri, template: AppTemplate): String {
        val rootUri = ProjectFiles.createDirectory(context, parentFolderUri, template.id)
        val folderCache = mutableMapOf<String, Uri>("" to rootUri)
        fun folderFor(pathPrefix: String): Uri {
            if (pathPrefix.isEmpty()) return rootUri
            folderCache[pathPrefix]?.let { return it }
            val parentPath = pathPrefix.substringBeforeLast('/', "")
            val parentUri = folderFor(parentPath)
            val name = pathPrefix.substringAfterLast('/')
            val created = ProjectFiles.createDirectory(context, parentUri, name)
            folderCache[pathPrefix] = created
            return created
        }
        template.files.forEach { file ->
            val prefix = file.path.substringBeforeLast('/', "")
            val parent = folderFor(prefix)
            val name = file.path.substringAfterLast('/')
            ProjectFiles.createFile(context, parent, name, file.content)
        }
        return rootUri.toString()
    }
}
