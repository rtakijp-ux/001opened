package com.okamejiiya.mdnote.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.documentfile.provider.DocumentFile
import com.okamejiiya.mdnote.md.TextCodec
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class TooLargeException : IOException("too large")

/** A folder the user allowed (OpenDocumentTree) and the .md files in it. */
data class AllowedFolder(val tree: Uri, val name: String)

/** Preferences, file reading/writing and the 自動保存 copy. */
class Store(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("mdnote", Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings = AppSettings.fromJson(prefs.getString("settings", null))
    fun saveSettings(s: AppSettings) = prefs.edit { putString("settings", s.toJson()) }

    fun recent(): List<RecentFile> = RecentCodec.fromJson(prefs.getString("recent", null))
    fun saveRecent(l: List<RecentFile>) = prefs.edit { putString("recent", RecentCodec.toJson(l)) }

    // ---------- reading / writing documents ----------

    fun displayName(uri: Uri): String {
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { return it }
            }
        } catch (_: Exception) {
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "無題.md"
    }

    fun takePermission(uri: Uri) {
        val rw = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, rw)
        } catch (_: Exception) {
            try {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
        }
    }

    fun readBytes(uri: Uri, limit: Int = MAX_BYTES): ByteArray {
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException("cannot open")
        input.use { ins ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                total += n
                if (total > limit) throw TooLargeException()
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    fun read(uri: Uri, detect: Boolean): TextCodec.Decoded = TextCodec.decode(readBytes(uri), detect)

    /** Overwrites [uri]. Tries the truncating modes first; some providers only accept one of them. */
    fun write(uri: Uri, bytes: ByteArray) {
        var last: Exception? = null
        for (mode in listOf("wt", "rwt", "w")) {
            try {
                val os = ctx.contentResolver.openOutputStream(uri, mode) ?: continue
                os.use { it.write(bytes) }
                return
            } catch (e: Exception) {
                last = e
            }
        }
        throw IOException("write failed", last)
    }

    fun writeText(uri: Uri, text: String, info: TextCodec.Info) = write(uri, TextCodec.encode(text, info))

    // ---------- draft for documents that are not saved yet ----------

    private val draftFile get() = File(ctx.filesDir, "draft.md")

    fun draft(): String? = draftFile.takeIf { it.exists() }?.readText()?.takeIf { it.isNotEmpty() }

    fun saveDraft(text: String) {
        val tmp = File(ctx.filesDir, "draft.md.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(draftFile)) {
            draftFile.writeText(text)
            tmp.delete()
        }
    }

    fun clearDraft() {
        draftFile.delete()
    }

    // ---------- folder permissions (自動保存コピー, images, folder list) ----------

    fun persistedTrees(): List<Uri> = ctx.contentResolver.persistedUriPermissions
        .filter { it.isWritePermission && DocumentsContract.isTreeUri(it.uri) }
        .map { it.uri }

    fun folders(): List<AllowedFolder> = persistedTrees().map { t ->
        AllowedFolder(t, DocumentFile.fromTreeUri(ctx, t)?.name ?: t.lastPathSegment ?: "フォルダ")
    }

    fun forgetFolder(tree: Uri) {
        try {
            ctx.contentResolver.releasePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (_: Exception) {
        }
        prefs.edit {
            prefs.all.keys.filter { it.startsWith("tree:") && prefs.getString(it, null) == tree.toString() }.forEach { remove(it) }
        }
    }

    fun mdFiles(tree: Uri): List<DocumentFile> {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: return emptyList()
        return try {
            root.listFiles().filter { f ->
                f.isFile && (f.name ?: "").let { n -> n.endsWith(".md", true) || n.endsWith(".markdown", true) || n.endsWith(".txt", true) } &&
                    !(f.name ?: "").contains(AUTO_SUFFIX)
            }.sortedByDescending { it.lastModified() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parentDocId(uri: Uri): String? = try {
        val id = DocumentsContract.getDocumentId(uri)
        if (id.contains('/')) id.substringBeforeLast('/') else if (id.contains(':')) id.substringBefore(':') + ":" else null
    } catch (_: Exception) {
        null
    }

    /** Folder (tree) remembered for this file, or a persisted tree that is exactly its parent. */
    fun treeFor(file: Uri): Uri? {
        prefs.getString("tree:$file", null)?.let { s ->
            val u = Uri.parse(s)
            if (persistedTrees().contains(u)) return u
        }
        // Files opened from a folder listing carry their tree in the URI.
        if (DocumentsContract.isTreeUri(file)) {
            val treeId = try { DocumentsContract.getTreeDocumentId(file) } catch (_: Exception) { null }
            val auth = file.authority
            if (treeId != null && auth != null) {
                val t = DocumentsContract.buildTreeDocumentUri(auth, treeId)
                if (persistedTrees().contains(t)) return t
            }
        }
        val parent = parentDocId(file) ?: return null
        return persistedTrees().firstOrNull { t ->
            t.authority == file.authority && try { DocumentsContract.getTreeDocumentId(t) == parent } catch (_: Exception) { false }
        }
    }

    fun rememberTree(file: Uri, tree: Uri) {
        takeTree(tree)
        prefs.edit { putString("tree:$file", tree.toString()) }
    }

    fun takeTree(tree: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (_: Exception) {
        }
    }

    /** Where the folder picker should start: the file's parent folder, if we can guess it. */
    fun initialFolderUri(file: Uri): Uri? {
        val p = parentDocId(file) ?: return null
        val auth = file.authority ?: return null
        return try {
            DocumentsContract.buildDocumentUri(auth, p)
        } catch (_: Exception) {
            null
        }
    }

    fun treeAllowsSkip(file: Uri) = prefs.getBoolean("noauto:$file", false)
    fun setNoAuto(file: Uri, v: Boolean) = prefs.edit { putBoolean("noauto:$file", v) }

    fun copyName(fileName: String): String {
        val base = fileName.substringBeforeLast('.', fileName)
        return base + AUTO_SUFFIX + ".md"
    }

    private fun findChild(tree: Uri, name: String): DocumentFile? =
        DocumentFile.fromTreeUri(ctx, tree)?.findFile(name)

    fun readCopy(tree: Uri, fileName: String): String? = try {
        findChild(tree, copyName(fileName))?.let { TextCodec.decode(readBytes(it.uri)).text }
    } catch (_: Exception) {
        null
    }

    /** Writes "<名前>_自動保存.md" into [tree]. Always UTF-8 so nothing is lost. */
    fun writeCopy(tree: Uri, fileName: String, text: String) {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: throw IOException("no folder")
        val name = copyName(fileName)
        val f = root.findFile(name) ?: root.createFile("text/markdown", name) ?: throw IOException("cannot create")
        write(f.uri, text.toByteArray(Charsets.UTF_8))
    }

    fun deleteCopy(tree: Uri, fileName: String): Boolean = try {
        findChild(tree, copyName(fileName))?.delete() ?: false
    } catch (_: Exception) {
        false
    }

    // ---------- images (P2) ----------

    /** Resolves a relative path like "images/a.png" inside [tree]. */
    fun resolveRelative(tree: Uri, path: String): Uri? {
        var cur = DocumentFile.fromTreeUri(ctx, tree) ?: return null
        val parts = Uri.decode(path).removePrefix("./").split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) return null
        for ((i, p) in parts.withIndex()) {
            val next = cur.findFile(p) ?: return null
            if (i == parts.lastIndex) return next.uri
            if (!next.isDirectory) return null
            cur = next
        }
        return null
    }

    /** Copies a picked image to "<folder>/images/" and returns the relative path for the link. */
    fun importImage(tree: Uri, source: Uri): String {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: throw IOException("no folder")
        val dir = root.findFile("images")?.takeIf { it.isDirectory } ?: root.createDirectory("images") ?: throw IOException("no images dir")
        val mime = ctx.contentResolver.getType(source) ?: "image/jpeg"
        val ext = when (mime) {
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
        var name = "img_$stamp.$ext"
        var n = 1
        while (dir.findFile(name) != null) name = "img_${stamp}_${n++}.$ext"
        val f = dir.createFile(mime, name) ?: throw IOException("cannot create image")
        ctx.contentResolver.openInputStream(source)?.use { ins ->
            ctx.contentResolver.openOutputStream(f.uri, "w")?.use { ins.copyTo(it) }
        } ?: throw IOException("cannot read image")
        return "images/" + (f.name ?: name)
    }

    // ---------- custom fonts ----------

    val fontDir: File get() = File(ctx.filesDir, "fonts").apply { mkdirs() }

    fun customFonts(): List<String> = fontDir.listFiles()?.map { it.name }?.sorted() ?: emptyList()

    fun importFont(uri: Uri): String {
        var name = displayName(uri).replace('/', '_')
        if (!name.endsWith(".ttf", true) && !name.endsWith(".otf", true)) name += ".ttf"
        ctx.contentResolver.openInputStream(uri)?.use { ins ->
            File(fontDir, name).outputStream().use { ins.copyTo(it) }
        } ?: throw IOException("cannot read font")
        return name
    }

    fun deleteFont(name: String) {
        File(fontDir, name).delete()
    }

    companion object {
        const val MAX_BYTES = 4 * 1024 * 1024
        const val AUTO_SUFFIX = "_自動保存"
    }
}
