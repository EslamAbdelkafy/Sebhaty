package com.tasbeeh.app.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

class AutoBackupManager(private val context: Context) {

    private val internalDir: File
        get() = File(context.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun hasInternalBackup(): Boolean {
        val file = File(internalDir, BACKUP_FILE_NAME)
        return file.exists() && file.length() > 0L
    }

    fun saveSingleAutoBackup(jsonContent: String, treeUriString: String): Boolean {
        val bytes = jsonContent.toByteArray(Charsets.UTF_8)
        val internalSaved = writeInternalSingleBackup(bytes)
        if (treeUriString.isNotBlank()) {
            runCatching { writeSafSingleBackup(Uri.parse(treeUriString), bytes) }
        }
        return internalSaved
    }

    fun readLatestAutoBackup(treeUriString: String): String? {
        val internalFile = File(internalDir, BACKUP_FILE_NAME)
        if (internalFile.exists() && internalFile.length() > 0L) {
            val text = runCatching { internalFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) return text
        }
        if (treeUriString.isNotBlank()) {
            val safText = runCatching { readSafBackup(Uri.parse(treeUriString)) }.getOrNull()
            if (!safText.isNullOrBlank()) return safText
        }
        return null
    }

    private fun writeInternalSingleBackup(bytes: ByteArray): Boolean {
        return runCatching {
            val dir = internalDir
            val tmpFile = File(dir, TMP_FILE_NAME)
            val targetFile = File(dir, BACKUP_FILE_NAME)

            tmpFile.outputStream().use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tmpFile.renameTo(targetFile)) {
                targetFile.writeBytes(bytes)
                tmpFile.delete()
            }

            // حذف أي نسخ قديمة أو ملفات مؤقتة بحيث تبقى نسخة واحدة فقط
            dir.listFiles()?.forEach { file ->
                if (file.name != BACKUP_FILE_NAME) {
                    file.delete()
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun writeSafSingleBackup(treeUri: Uri, bytes: ByteArray) {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

        val existingBackups = mutableListOf<Pair<String, String>>() // docId to displayName
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: continue
                if (name.startsWith(BACKUP_FILE_PREFIX)) {
                    existingBackups.add(docId to name)
                }
            }
        }

        val canonical = existingBackups.firstOrNull { it.second == BACKUP_FILE_NAME }
        val targetDocUri: Uri? = if (canonical != null) {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, canonical.first)
        } else {
            DocumentsContract.createDocument(
                resolver,
                parentDocUri,
                "application/json",
                BACKUP_FILE_NAME
            )
        }

        if (targetDocUri != null) {
            resolver.openOutputStream(targetDocUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            }
        }

        // حذف أي نسخ قديمة أو مكررة في نفس المجلد بحيث تبقى نسخة واحدة فقط
        val keepDocId = canonical?.first
        existingBackups.forEach { (docId, name) ->
            if (docId != keepDocId && (keepDocId != null || name != BACKUP_FILE_NAME)) {
                val oldUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                runCatching { DocumentsContract.deleteDocument(resolver, oldUri) }
            }
        }
    }

    private fun readSafBackup(treeUri: Uri): String? {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

        var targetDocId: String? = null
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: continue
                if (name == BACKUP_FILE_NAME) {
                    targetDocId = docId
                    break
                }
            }
        }

        val docId = targetDocId ?: return null
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return resolver.openInputStream(docUri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        }
    }

    companion object {
        private const val DIR_NAME = "auto_backup"
        private const val BACKUP_FILE_PREFIX = "sebhaty_auto_backup"
        const val BACKUP_FILE_NAME = "sebhaty_auto_backup.json"
        private const val TMP_FILE_NAME = "sebhaty_auto_backup.tmp"
    }
}
