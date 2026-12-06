package com.tasbeeh.app.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONObject
import java.io.File

data class AutoBackupInfo(
    val hasLatest: Boolean = false,
    val latestTimestamp: Long = 0L,
    val hasPrevious: Boolean = false,
    val previousTimestamp: Long = 0L
)

class AutoBackupManager(private val context: Context) {

    private val internalDir: File
        get() = File(context.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun hasInternalBackup(): Boolean {
        val latest = File(internalDir, BACKUP_FILE_NAME)
        val prev = File(internalDir, PREV_BACKUP_FILE_NAME)
        return (latest.exists() && latest.length() > 0L) ||
            (prev.exists() && prev.length() > 0L)
    }

    fun hasSafBackup(treeUriString: String): Boolean {
        if (treeUriString.isBlank()) return false
        return readSafTextIfConfigured(treeUriString, BACKUP_FILE_NAME) != null ||
            readSafTextIfConfigured(treeUriString, PREV_BACKUP_FILE_NAME) != null
    }

    fun saveRollingAutoBackup(jsonContent: String, treeUriString: String): Boolean {
        val bytes = jsonContent.toByteArray(Charsets.UTF_8)
        val internalSaved = writeInternalRollingBackup(bytes)
        if (treeUriString.isNotBlank()) {
            runCatching { writeSafRollingBackup(Uri.parse(treeUriString), bytes) }
        }
        return internalSaved
    }

    fun readLatestAutoBackup(treeUriString: String): String? {
        return readSafTextIfConfigured(treeUriString, BACKUP_FILE_NAME)
            ?: readInternalText(BACKUP_FILE_NAME)
            ?: readSafTextIfConfigured(treeUriString, PREV_BACKUP_FILE_NAME)
            ?: readInternalText(PREV_BACKUP_FILE_NAME)
    }

    fun readPreviousAutoBackup(treeUriString: String): String? {
        return readSafTextIfConfigured(treeUriString, PREV_BACKUP_FILE_NAME)
            ?: readInternalText(PREV_BACKUP_FILE_NAME)
    }

    fun getAutoBackupInfo(treeUriString: String): AutoBackupInfo {
        val latestFile = File(internalDir, BACKUP_FILE_NAME)
        val latestText = readSafTextIfConfigured(treeUriString, BACKUP_FILE_NAME)
            ?: readInternalText(BACKUP_FILE_NAME)
        val prevFile = File(internalDir, PREV_BACKUP_FILE_NAME)
        val prevText = readSafTextIfConfigured(treeUriString, PREV_BACKUP_FILE_NAME)
            ?: readInternalText(PREV_BACKUP_FILE_NAME)

        val hasLatest = !latestText.isNullOrBlank()
        val hasPrevious = !prevText.isNullOrBlank()

        val latestTs = if (hasLatest) {
            extractTimestamp(latestText, latestFile)
        } else 0L

        val prevTs = if (hasPrevious) {
            extractTimestamp(prevText, prevFile)
        } else 0L

        return AutoBackupInfo(
            hasLatest = hasLatest,
            latestTimestamp = latestTs,
            hasPrevious = hasPrevious,
            previousTimestamp = prevTs
        )
    }

    private fun extractTimestamp(jsonText: String?, fallbackFile: File): Long {
        val fromJson = if (!jsonText.isNullOrBlank()) {
            runCatching { JSONObject(jsonText).optLong("exportedAt", 0L) }.getOrDefault(0L)
        } else 0L
        return if (fromJson > 0L) fromJson else if (fallbackFile.exists()) fallbackFile.lastModified() else 0L
    }

    private fun readInternalText(fileName: String): String? {
        val file = File(internalDir, fileName)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun readSafTextIfConfigured(treeUriString: String, fileName: String): String? {
        if (treeUriString.isBlank()) return null
        return runCatching { readSafBackup(Uri.parse(treeUriString), fileName) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    private fun writeInternalRollingBackup(bytes: ByteArray): Boolean {
        return runCatching {
            val dir = internalDir
            val tmpFile = File(dir, TMP_FILE_NAME)
            val latestFile = File(dir, BACKUP_FILE_NAME)
            val prevFile = File(dir, PREV_BACKUP_FILE_NAME)

            tmpFile.outputStream().use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }

            if (latestFile.exists() && latestFile.length() > 0L) {
                if (prevFile.exists()) {
                    prevFile.delete()
                }
                if (!latestFile.renameTo(prevFile)) {
                    runCatching {
                        prevFile.writeBytes(latestFile.readBytes())
                    }
                    latestFile.delete()
                }
            }

            if (!tmpFile.renameTo(latestFile)) {
                latestFile.writeBytes(bytes)
                tmpFile.delete()
            }

            // الاحتفاظ بآخر نسختين فقط وحذف أي ملفات أقدم أو مؤقتة
            dir.listFiles()?.forEach { file ->
                if (file.name != BACKUP_FILE_NAME && file.name != PREV_BACKUP_FILE_NAME) {
                    file.delete()
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun writeSafRollingBackup(treeUri: Uri, bytes: ByteArray) {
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

        val canonicalLatest = existingBackups.firstOrNull { it.second == BACKUP_FILE_NAME }
        val canonicalPrev = existingBackups.firstOrNull { it.second == PREV_BACKUP_FILE_NAME }

        var keptPrevDocId: String? = canonicalPrev?.first
        if (canonicalLatest != null) {
            val latestDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, canonicalLatest.first)
            val oldLatestBytes = runCatching {
                resolver.openInputStream(latestDocUri)?.use { it.readBytes() }
            }.getOrNull()

            if (oldLatestBytes != null && oldLatestBytes.isNotEmpty()) {
                val prevDocUri: Uri? = if (canonicalPrev != null) {
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, canonicalPrev.first)
                } else {
                    DocumentsContract.createDocument(
                        resolver,
                        parentDocUri,
                        "application/json",
                        PREV_BACKUP_FILE_NAME
                    )
                }
                if (prevDocUri != null) {
                    keptPrevDocId = DocumentsContract.getDocumentId(prevDocUri)
                    resolver.openOutputStream(prevDocUri, "wt")?.use { out ->
                        out.write(oldLatestBytes)
                        out.flush()
                    }
                }
            }
        }

        val targetLatestUri: Uri? = if (canonicalLatest != null) {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, canonicalLatest.first)
        } else {
            DocumentsContract.createDocument(
                resolver,
                parentDocUri,
                "application/json",
                BACKUP_FILE_NAME
            )
        }

        var keptLatestDocId: String? = canonicalLatest?.first
        if (targetLatestUri != null) {
            keptLatestDocId = DocumentsContract.getDocumentId(targetLatestUri)
            resolver.openOutputStream(targetLatestUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            }
        }

        // حذف أي نسخ قديمة أو مكررة بحيث تبقى آخر نسختين فقط في المجلد
        existingBackups.forEach { (docId, name) ->
            val isKeptLatest = docId == keptLatestDocId && name == BACKUP_FILE_NAME
            val isKeptPrev = docId == keptPrevDocId && name == PREV_BACKUP_FILE_NAME
            if (!isKeptLatest && !isKeptPrev) {
                val oldUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                runCatching { DocumentsContract.deleteDocument(resolver, oldUri) }
            }
        }
    }

    private fun readSafBackup(treeUri: Uri, fileName: String): String? {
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
                if (name == fileName) {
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
        const val PREV_BACKUP_FILE_NAME = "sebhaty_auto_backup_prev.json"
        private const val TMP_FILE_NAME = "sebhaty_auto_backup.tmp"
    }
}
