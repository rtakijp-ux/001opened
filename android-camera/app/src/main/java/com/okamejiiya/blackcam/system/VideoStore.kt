package com.okamejiiya.blackcam.system

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.okamejiiya.blackcam.data.SaveTarget
import com.okamejiiya.blackcam.data.Settings
import com.okamejiiya.blackcam.domain.FileNaming
import com.okamejiiya.blackcam.domain.LoopPolicy
import com.okamejiiya.blackcam.domain.SavedVideo

/** A file being written by the recorder. */
class VideoOutput(
    val uri: Uri,
    val name: String,
    val pfd: ParcelFileDescriptor,
    val mediaStore: Boolean,
)

/** A saved video shown in the list (P6) and considered by loop recording (P3). */
data class VideoEntry(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val durationMs: Long,
    val mediaStore: Boolean,
    val location: String,
)

class VideoStore(private val context: Context) {
    private val resolver: ContentResolver = context.contentResolver
    private val collection: Uri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    class StoreException(val kind: Kind, cause: Throwable? = null) : Exception(kind.name, cause) {
        enum class Kind { NO_FOLDER, CREATE_FAILED }
    }

    /** Creates a new output for [name] at the configured target. */
    fun create(target: SaveTarget, folderUri: String?, name: String): VideoOutput {
        return if (target == SaveTarget.FOLDER) createInFolder(folderUri, name) else createInMediaStore(target, name)
    }

    private fun createInMediaStore(target: SaveTarget, name: String): VideoOutput {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, target.relativePath)
            put(MediaStore.Video.Media.DATE_TAKEN, now)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(collection, values)
        } catch (e: Exception) {
            throw StoreException(StoreException.Kind.CREATE_FAILED, e)
        } ?: throw StoreException(StoreException.Kind.CREATE_FAILED)
        val pfd = try {
            resolver.openFileDescriptor(uri, "rw")
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw StoreException(StoreException.Kind.CREATE_FAILED, e)
        } ?: run {
            resolver.delete(uri, null, null)
            throw StoreException(StoreException.Kind.CREATE_FAILED)
        }
        return VideoOutput(uri, name, pfd, true)
    }

    private fun createInFolder(folderUri: String?, name: String): VideoOutput {
        if (folderUri.isNullOrBlank()) throw StoreException(StoreException.Kind.NO_FOLDER)
        val tree = Uri.parse(folderUri)
        val parent = try {
            DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        } catch (e: Exception) {
            throw StoreException(StoreException.Kind.NO_FOLDER, e)
        }
        val doc = try {
            DocumentsContract.createDocument(resolver, parent, "video/mp4", name)
        } catch (e: Exception) {
            throw StoreException(StoreException.Kind.NO_FOLDER, e)
        } ?: throw StoreException(StoreException.Kind.CREATE_FAILED)
        val pfd = try {
            resolver.openFileDescriptor(doc, "rw") ?: resolver.openFileDescriptor(doc, "w")
        } catch (e: Exception) {
            try {
                resolver.openFileDescriptor(doc, "w")
            } catch (e2: Exception) {
                null
            }
        }
        if (pfd == null) {
            try {
                DocumentsContract.deleteDocument(resolver, doc)
            } catch (_: Exception) {
            }
            throw StoreException(StoreException.Kind.CREATE_FAILED)
        }
        return VideoOutput(doc, name, pfd, false)
    }

    /** Closes the file and makes it visible; empty files are deleted. Returns true if a video was kept. */
    fun finish(output: VideoOutput): Boolean {
        val size = try {
            output.pfd.statSize
        } catch (e: Exception) {
            -1L
        }
        try {
            output.pfd.close()
        } catch (_: Exception) {
        }
        return if (size == 0L) {
            discard(output.uri, output.mediaStore)
            false
        } else {
            if (output.mediaStore) publish(output.uri)
            true
        }
    }

    fun discard(uri: Uri, mediaStore: Boolean) {
        try {
            if (mediaStore) resolver.delete(uri, null, null) else DocumentsContract.deleteDocument(resolver, uri)
        } catch (_: Exception) {
        }
    }

    private fun publish(uri: Uri) {
        try {
            val v = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            resolver.update(uri, v, null, null)
        } catch (_: Exception) {
        }
    }

    /**
     * Recovers videos left pending by a crash: publishes the ones with data, deletes empty ones.
     * Returns the number of recovered videos.
     */
    fun rescuePending(): Int {
        var recovered = 0
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING}=1")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(FileNaming.PREFIX + "%"))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }
        try {
            resolver.query(collection, arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.SIZE), args, null)?.use { c ->
                while (c.moveToNext()) {
                    val uri = ContentUris.withAppendedId(collection, c.getLong(0))
                    val size = actualSize(uri, c.getLong(1))
                    if (size > 0) {
                        publish(uri)
                        recovered++
                    } else {
                        discard(uri, true)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return recovered
    }

    private fun actualSize(uri: Uri, reported: Long): Long {
        if (reported > 0) return reported
        return try {
            resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    /** Lists BlackCam videos at a target, newest first. */
    fun list(target: SaveTarget, folderUri: String?): List<VideoEntry> =
        if (target == SaveTarget.FOLDER) listFolder(folderUri) else listMediaStore(target)

    private fun listMediaStore(target: SaveTarget): List<VideoEntry> {
        val out = mutableListOf<VideoEntry>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.DURATION,
        )
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH}=? AND ${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?"
        val args = arrayOf(target.relativePath, FileNaming.PREFIX + "%")
        try {
            resolver.query(collection, projection, selection, args, "${MediaStore.Video.Media.DATE_MODIFIED} DESC")?.use { c ->
                while (c.moveToNext()) {
                    out += VideoEntry(
                        uri = ContentUris.withAppendedId(collection, c.getLong(0)),
                        name = c.getString(1) ?: "",
                        sizeBytes = c.getLong(2),
                        modifiedMillis = c.getLong(3) * 1000L,
                        durationMs = c.getLong(4),
                        mediaStore = true,
                        location = target.relativePath,
                    )
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun listFolder(folderUri: String?): List<VideoEntry> {
        if (folderUri.isNullOrBlank()) return emptyList()
        val out = mutableListOf<VideoEntry>()
        try {
            val tree = Uri.parse(folderUri)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            resolver.query(children, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    if (!FileNaming.isBlackCamVideo(name)) continue
                    out += VideoEntry(
                        uri = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)),
                        name = name,
                        sizeBytes = c.getLong(2),
                        modifiedMillis = c.getLong(3),
                        durationMs = 0L,
                        mediaStore = false,
                        location = folderLabel(folderUri),
                    )
                }
            }
        } catch (_: Exception) {
        }
        return out.sortedByDescending { it.modifiedMillis }
    }

    /** Deletes a video. Returns false when the system refused (e.g. not owned after reinstall). */
    fun delete(entry: VideoEntry): Boolean = try {
        if (entry.mediaStore) resolver.delete(entry.uri, null, null) > 0
        else DocumentsContract.deleteDocument(resolver, entry.uri)
    } catch (e: Exception) {
        false
    }

    /**
     * Loop recording (P3): deletes the oldest unlocked BlackCam videos so the total fits the capacity.
     * Returns the number of deleted videos.
     */
    fun enforceLoop(settings: Settings, target: SaveTarget, folderUri: String?, capacityGb: Int, keepNames: Set<String>): Int {
        if (capacityGb <= 0) return 0
        val entries = list(target, folderUri)
        val locked = settings.lockedVideos
        val videos = entries.map { SavedVideo(it.uri.toString(), it.name, it.sizeBytes, it.modifiedMillis, it.name in locked) }
        val capacity = capacityGb.toLong() * 1_000_000_000L
        val keepIds = entries.filter { it.name in keepNames }.map { it.uri.toString() }.toSet()
        var deleted = 0
        for (v in LoopPolicy.toDelete(videos, capacity, keepIds)) {
            val e = entries.first { it.uri.toString() == v.id }
            if (delete(e)) deleted++
        }
        return deleted
    }

    /** Free bytes on the primary storage (also used as an estimate for chosen folders). */
    fun freeBytes(): Long = try {
        StatFs(Environment.getExternalStorageDirectory().path).availableBytes
    } catch (e: Exception) {
        -1L
    }

    fun folderLabel(folderUri: String?): String {
        if (folderUri.isNullOrBlank()) return ""
        return try {
            val id = DocumentsContract.getTreeDocumentId(Uri.parse(folderUri))
            id.substringAfter(':', id).ifBlank { id }
        } catch (e: Exception) {
            folderUri
        }
    }

    companion object {
        fun mediaStoreDeleteRequest(context: Context, uris: List<Uri>) =
            MediaStore.createDeleteRequest(context.contentResolver, uris)
    }
}
