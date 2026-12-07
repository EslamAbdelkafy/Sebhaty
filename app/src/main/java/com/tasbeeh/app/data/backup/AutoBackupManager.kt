package com.tasbeeh.app.data.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONObject
import java.io.File

data class AutoBackupInfo(
    val hasLatest: Boolean = false,
    val latestTimestamp: Long = 0L,
    val hasPrevious: Boolean = false,
    val previousTimestamp: Long = 0L,
    val isSafConfigured: Boolean = false,
    val isSafAccessible: Boolean = false,
    val safErrorMessage: String? = null
)

data class AutoBackupSaveResult(
    val internalSaved: Boolean,
    val safAttempted: Boolean,
    val safSaved: Boolean
) {
    val fullySucceeded: Boolean
        get() = internalSaved && (!safAttempted || safSaved)
}

class AutoBackupManager(private val context: Context) {

    @Volatile
    private var lastSafWriteFailed: Boolean = false

    private val internalDir: File
        get() = File(context.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun hasPersistedSafPermission(treeUriString: String): Boolean {
        if (treeUriString.isBlank()) return false
        val targetUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        return runCatching {
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == targetUri && perm.isReadPermission && perm.isWritePermission
            }
        }.getOrDefault(false)
    }

    fun canAccessSafTree(treeUriString: String): Boolean {
        if (!hasPersistedSafPermission(treeUriString)) return false
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        return runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            context.contentResolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { true } ?: false
        }.getOrDefault(false)
    }

    fun hasInternalBackup(): Boolean {
        val latest = File(internalDir, BACKUP_FILE_NAME)
        val prev = File(internalDir, PREV_BACKUP_FILE_NAME)
        return (latest.exists() && latest.length() > 0L) ||
            (prev.exists() && prev.length() > 0L)
    }

    fun hasSafBackup(treeUriString: String): Boolean {
        if (!hasPersistedSafPermission(treeUriString)) return false
        return readSafTextIfConfigured(treeUriString, BACKUP_FILE_NAME) != null ||
            readSafTextIfConfigured(treeUriString, PREV_BACKUP_FILE_NAME) != null
    }

    fun saveRollingAutoBackup(jsonContent: String, treeUriString: String): AutoBackupSaveResult {
        val bytes = jsonContent.toByteArray(Charsets.UTF_8)
        val internalSaved = writeInternalRollingBackup(bytes)
        if (treeUriString.isBlank()) {
            lastSafWriteFailed = false
            return AutoBackupSaveResult(
                internalSaved = internalSaved,
                safAttempted = false,
                safSaved = false
            )
        }

        val safSaved = if (hasPersistedSafPermission(treeUriString)) {
            runCatching { writeSafRollingBackup(Uri.parse(treeUriString), bytes) }
                .getOrDefault(false)
        } else {
            false
        }
        lastSafWriteFailed = !safSaved
        return AutoBackupSaveResult(
            internalSaved = internalSaved,
            safAttempted = true,
            safSaved = safSaved
        )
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
        val isSafConfigured = treeUriString.isNotBlank()
        val hasPerm = isSafConfigured && hasPersistedSafPermission(treeUriString)
        val canQuery = hasPerm && canAccessSafTree(treeUriString)
        val isSafAccessible = canQuery && !lastSafWriteFailed
        val safErrorMessage = when {
            !isSafConfigured -> null
            !hasPerm -> "انتهت صلاحية الوصول لمجلد الحفظ الخارجي — يُرجى إعادة ربط المجلد."
            !canQuery -> "تعذر الوصول لمجلد الحفظ الخارجي (ربما تم نقله أو حذفه) — يُرجى إعادة ربطه."
            lastSafWriteFailed -> "تعذرت الكتابة في مجلد الحفظ الخارجي أثناء آخر نسخة — يُرجى إعادة ربط المجلد."
            else -> null
        }

        val latestFile = File(internalDir, BACKUP_FILE_NAME)
        val latestText = (if (canQuery) readSafTextIfConfigured(treeUriString, BACKUP_FILE_NAME) else null)
            ?: readInternalText(BACKUP_FILE_NAME)
        val prevFile = File(internalDir, PREV_BACKUP_FILE_NAME)
        val prevText = (if (canQuery) readSafTextIfConfigured(treeUriString, PREV_BACKUP_FILE_NAME) else null)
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
            previousTimestamp = prevTs,
            isSafConfigured = isSafConfigured,
            isSafAccessible = isSafAccessible,
            safErrorMessage = safErrorMessage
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
        if (!hasPersistedSafPermission(treeUriString)) return null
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

            // الاحتفاظ بآخر نسختين فقط وحذف أي ملفات أقدم أو مؤقتة داخل مجلد التطبيق الداخلي
            dir.listFiles()?.forEach { file ->
                if (file.name != BACKUP_FILE_NAME && file.name != PREV_BACKUP_FILE_NAME) {
                    file.delete()
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun writeBytesToSafUri(resolver: ContentResolver, uri: Uri, bytes: ByteArray): Boolean {
        val modes = listOf("wt", "rwt", null)
        for (mode in modes) {
            val stream = runCatching {
                if (mode != null) resolver.openOutputStream(uri, mode)
                else resolver.openOutputStream(uri)
            }.getOrNull()
            if (stream != null) {
                val wrote = runCatching {
                    stream.use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                    true
                }.getOrDefault(false)
                if (wrote) return true
            }
        }
        return false
    }

    private fun writeSafRollingBackup(treeUri: Uri, bytes: ByteArray): Boolean {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

        val existingBackups = mutableListOf<Pair<String, String>>() // docId to exact displayName
        val cursor = resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        ) ?: return false

        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (c.moveToNext()) {
                val docId = c.getString(idCol) ?: continue
                val name = c.getString(nameCol) ?: continue
                // Strict exact-filename matching only — never touch unrelated files in the user's folder
                if (name == BACKUP_FILE_NAME || name == PREV_BACKUP_FILE_NAME) {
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
                    runCatching {
                        DocumentsContract.createDocument(
                            resolver,
                            parentDocUri,
                            "application/json",
                            PREV_BACKUP_FILE_NAME
                        )
                    }.getOrNull()
                }
                if (prevDocUri != null && writeBytesToSafUri(resolver, prevDocUri, oldLatestBytes)) {
                    keptPrevDocId = DocumentsContract.getDocumentId(prevDocUri)
                }
            }
        }

        val targetLatestUri: Uri = if (canonicalLatest != null) {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, canonicalLatest.first)
        } else {
            runCatching {
                DocumentsContract.createDocument(
                    resolver,
                    parentDocUri,
                    "application/json",
                    BACKUP_FILE_NAME
                )
            }.getOrNull() ?: return false
        }

        val latestWritten = writeBytesToSafUri(resolver, targetLatestUri, bytes)
        if (!latestWritten) return false

        val keptLatestDocId = DocumentsContract.getDocumentId(targetLatestUri)

        // حذف أي نسخ مكررة فقط من نفس الاسمين المعتمدين للنسخ التلقائي
        existingBackups.forEach { (docId, name) ->
            if (name != BACKUP_FILE_NAME && name != PREV_BACKUP_FILE_NAME) return@forEach
            val isKeptLatest = docId == keptLatestDocId && name == BACKUP_FILE_NAME
            val isKeptPrev = docId == keptPrevDocId && name == PREV_BACKUP_FILE_NAME
            if (!isKeptLatest && !isKeptPrev) {
                val oldUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                runCatching { DocumentsContract.deleteDocument(resolver, oldUri) }
            }
        }

        return true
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
        const val BACKUP_FILE_NAME = "sebhaty_auto_backup.json"
        const val PREV_BACKUP_FILE_NAME = "sebhaty_auto_backup_prev.json"
        private const val TMP_FILE_NAME = "sebhaty_auto_backup.tmp"
    }
}
