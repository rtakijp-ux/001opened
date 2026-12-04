package com.okamejiiya.mdnote

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.okamejiiya.mdnote.data.AllowedFolder
import com.okamejiiya.mdnote.data.AppSettings
import com.okamejiiya.mdnote.data.RecentCodec
import com.okamejiiya.mdnote.data.RecentFile
import com.okamejiiya.mdnote.data.Store
import com.okamejiiya.mdnote.data.TooLargeException
import com.okamejiiya.mdnote.md.Block
import com.okamejiiya.mdnote.md.BlockEditor
import com.okamejiiya.mdnote.md.BlockType
import com.okamejiiya.mdnote.md.Blocks
import com.okamejiiya.mdnote.md.Edit
import com.okamejiiya.mdnote.md.History
import com.okamejiiya.mdnote.md.Search
import com.okamejiiya.mdnote.md.Table
import com.okamejiiya.mdnote.md.TextCodec
import com.okamejiiya.mdnote.md.TextOps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, EDITOR, SETTINGS }
enum class Mode { PREVIEW, SYNTAX }

/** Why we ask for a folder: the 自動保存 copy, showing images, or inserting an image. */
enum class TreeReason { AUTOSAVE, IMAGES, INSERT_IMAGE }

/** Dialogs the view model asks the UI to show. */
sealed interface Ask {
    data class Restore(val copy: String) : Ask
    data class Tree(val reason: TreeReason) : Ask
    data class Encoding(val chars: String) : Ask
    data object CloseUnsaved : Ask
    data object CloseNew : Ask
    data object NewOverDraft : Ask
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)

    var settings by mutableStateOf(store.loadSettings())
        private set
    var screen by mutableStateOf(Screen.HOME)
    var recent by mutableStateOf(store.recent())
        private set
    var folders by mutableStateOf(emptyList<AllowedFolder>())
        private set
    var hasDraft by mutableStateOf(store.draft() != null)
        private set
    var message by mutableStateOf<String?>(null)
    var ask by mutableStateOf<Ask?>(null)

    // ---------- the open document ----------
    var doc by mutableStateOf("")
        private set
    var blocks by mutableStateOf(emptyList<Block>())
        private set
    var uri by mutableStateOf<Uri?>(null)
        private set
    var fileName by mutableStateOf("無題.md")
        private set
    var codec by mutableStateOf(TextCodec.Info())
        private set
    private var savedText = ""
    var dirty by mutableStateOf(false)
        private set
    var mode by mutableStateOf(Mode.PREVIEW)
    var readOnly by mutableStateOf(false)
    var selStart by mutableIntStateOf(0)
        private set
    var selEnd by mutableIntStateOf(0)
        private set
    /** Block that holds the cursor in 閲覧モード, -1 = none, blocks.size = the "write more" line. */
    var focusedBlock by mutableIntStateOf(-1)
    /** Bumped whenever the document or selection is changed from outside the focused field. */
    var version by mutableIntStateOf(0)
        private set
    private val history = History()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    /** Block index to scroll to (preview) or document offset (syntax); consumed by the UI. */
    var scrollRequest by mutableStateOf<Int?>(null)
    var tableEditIndex by mutableStateOf<Int?>(null)

    // ---------- search (P1) ----------
    var searchOpen by mutableStateOf(false)
    var query by mutableStateOf("")
        private set
    var replacement by mutableStateOf("")
    var searchOptions by mutableStateOf(Search.Options())
        private set
    var matches by mutableStateOf(emptyList<IntRange>())
        private set
    var current by mutableIntStateOf(-1)
        private set
    val searchError: Boolean get() = query.isNotEmpty() && searchOptions.regex && Search.compile(query, searchOptions) == null

    private var autosaveJob: Job? = null
    private var copyTree: Uri? = null

    init {
        refreshFolders()
    }

    fun refreshFolders() {
        folders = try { store.folders() } catch (_: Exception) { emptyList() }
        hasDraft = store.draft() != null
    }

    fun updateSettings(s: AppSettings) {
        settings = s
        store.saveSettings(s)
    }

    fun toast(m: String) {
        message = m
    }

    // ---------- opening ----------

    private fun load(text: String, u: Uri?, name: String, info: TextCodec.Info) {
        doc = text
        blocks = Blocks.parse(text)
        uri = u
        fileName = name
        codec = info
        savedText = if (u == null) "" else text
        dirty = false
        mode = if (settings.startMode == 1) Mode.SYNTAX else Mode.PREVIEW
        readOnly = false
        selStart = 0
        selEnd = 0
        focusedBlock = -1
        history.clear()
        canUndo = false
        canRedo = false
        searchOpen = false
        matches = emptyList()
        copyTree = u?.let { store.treeFor(it) }
        version++
        screen = Screen.EDITOR
    }

    fun newDocument(force: Boolean = false) {
        if (!force && store.draft() != null) {
            ask = Ask.NewOverDraft
            return
        }
        store.clearDraft()
        hasDraft = false
        load("", null, "無題.md", TextCodec.Info())
    }

    fun continueDraft() {
        load(store.draft() ?: "", null, "無題.md", TextCodec.Info())
        dirty = doc.isNotEmpty()
    }

    fun openSample() {
        val text = getApplication<Application>().assets.open("sample.md").use { it.readBytes().toString(Charsets.UTF_8) }
        load(text, null, "使い方サンプル.md", TextCodec.Info())
        savedText = text
    }

    fun open(u: Uri, persist: Boolean = true) {
        viewModelScope.launch {
            try {
                if (persist) store.takePermission(u)
                val (dec, name) = withContext(Dispatchers.IO) { store.read(u, settings.detectEncoding) to store.displayName(u) }
                load(dec.text, u, name, dec.info)
                recent = RecentCodec.touch(recent, RecentFile(u.toString(), name, System.currentTimeMillis()))
                store.saveRecent(recent)
                if (dec.info.charset != "UTF-8") toast("${dec.info.charset} のファイルとして開きました。保存も同じ文字コードで行います。")
                // Offer the 自動保存 copy when it differs from the file.
                val tree = copyTree
                if (tree != null) {
                    val copy = withContext(Dispatchers.IO) { store.readCopy(tree, name) }
                    if (copy != null && copy != dec.text) ask = Ask.Restore(copy)
                }
            } catch (_: TooLargeException) {
                toast("4MBを超えるファイルは開けません")
            } catch (_: SecurityException) {
                toast("このファイルを開く許可がありません。もう一度「ファイルを開く」から選んでください。")
                forgetRecent(u.toString())
            } catch (e: Exception) {
                toast("開けませんでした: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun restoreCopy(text: String) {
        setDoc(text, 0, 0, record = true, force = true)
    }

    fun forgetRecent(u: String) {
        recent = recent.filter { it.uri != u }
        store.saveRecent(recent)
    }

    fun togglePin(u: String) {
        recent = recent.map { if (it.uri == u) it.copy(pinned = !it.pinned) else it }
        store.saveRecent(recent)
    }

    fun addFolder(tree: Uri) {
        store.takeTree(tree)
        refreshFolders()
    }

    fun forgetFolder(tree: Uri) {
        store.forgetFolder(tree)
        refreshFolders()
    }

    // ---------- editing core ----------

    private fun now() = System.currentTimeMillis()

    /**
     * Replaces the document. [bump] tells fields to re-read the text and selection; it is false only
     * for plain typing inside the focused field (so the IME composition survives).
     */
    fun setDoc(text: String, s: Int, e: Int = s, record: Boolean = true, force: Boolean = false, bump: Boolean = true) {
        if (text != doc) {
            if (record) history.record(History.Snap(doc, selStart), now(), force)
            doc = text
            blocks = Blocks.parse(text)
            dirty = text != savedText
            canUndo = history.canUndo
            canRedo = history.canRedo
            scheduleAutosave()
            if (searchOpen) refreshMatches(keepNear = s)
        }
        selStart = s.coerceIn(0, text.length)
        selEnd = e.coerceIn(0, text.length)
        if (mode == Mode.PREVIEW && focusedBlock >= 0) {
            focusedBlock = focusIndexFor(selStart)
        }
        if (bump) version++
    }

    fun applyEdit(e: Edit, force: Boolean = true) = setDoc(e.text, e.selStart, e.selEnd, force = force)

    private fun focusIndexFor(offset: Int): Int {
        if (blocks.isEmpty()) return 0
        val i = BlockEditor.blockForCaret(blocks, offset)
        if (i < 0) return 0
        val b = blocks[i]
        // Past the end of the last block (after blank lines) → the "write more" line.
        if (i == blocks.lastIndex && offset > b.end && doc.substring(b.end, minOf(offset, doc.length)).contains("\n\n")) return blocks.size
        return i
    }

    fun setSelection(s: Int, e: Int) {
        selStart = s.coerceIn(0, doc.length)
        selEnd = e.coerceIn(0, doc.length)
    }

    /** Tap on a rendered block: put the cursor at [offset] and edit that block. */
    fun focusAt(offset: Int) {
        if (readOnly) return
        val o = offset.coerceIn(0, doc.length)
        selStart = o
        selEnd = o
        focusedBlock = focusIndexFor(o)
        val b = blocks.getOrNull(focusedBlock)
        if (b != null && o < b.contentStart) {
            selStart = b.contentStart
            selEnd = b.contentStart
        }
        version++
    }

    fun focusEnd() {
        if (readOnly) return
        focusedBlock = blocks.size
        selStart = doc.length
        selEnd = doc.length
        version++
    }

    fun clearFocus() {
        focusedBlock = -1
    }

    /** A focused preview field changed. Returns true when the field may keep its own value. */
    fun editBlock(index: Int, oldContent: String, newContent: String, caret: Int, selEndInContent: Int): Boolean {
        if (readOnly) return false
        val b = blocks.getOrNull(index)
        if (b == null) {
            // The "write more" line.
            val e = BlockEditor.append(doc, newContent)
            val start = e.text.length - newContent.length
            setDoc(e.text, start + caret, start + selEndInContent, bump = false)
            focusedBlock = blocks.size - 1
            val nb = blocks.lastOrNull()
            val simple = nb != null && nb.contentStart == start && nb.contentEnd == e.text.length && !newContent.contains('\n')
            if (!simple) {
                focusedBlock = focusIndexFor(selStart)
                version++
            }
            return simple
        }
        val e = BlockEditor.editContent(doc, b, oldContent, newContent, caret)
        val plain = doc.substring(0, b.contentStart) + newContent + doc.substring(b.contentEnd)
        if (e.text == plain) {
            setDoc(e.text, b.contentStart + caret, b.contentStart + selEndInContent, bump = false)
            val nb = blocks.getOrNull(index)
            val simple = nb != null && nb.contentStart == b.contentStart && nb.contentEnd == b.contentStart + newContent.length && nb.type == b.type
            if (!simple) {
                focusedBlock = focusIndexFor(selStart)
                version++
            } else {
                focusedBlock = index
            }
            return simple
        }
        setDoc(e.text, e.selStart, e.selEnd, force = true)
        focusedBlock = focusIndexFor(e.selStart)
        version++
        return false
    }

    fun backspaceAtStart(index: Int) {
        if (readOnly) return
        val e = BlockEditor.backspaceAtStart(doc, blocks, index)
        if (e == null) {
            version++
            return
        }
        setDoc(e.text, e.selStart, force = true)
        focusedBlock = focusIndexFor(e.selStart)
        version++
    }

    fun toggleTask(index: Int) {
        val b = blocks.getOrNull(index) ?: return
        if (readOnly) return
        setDoc(TextOps.toggleTask(doc, b), selStart, selEnd, force = true)
    }

    fun undo() {
        val s = history.undo(History.Snap(doc, selStart)) ?: return
        restoreSnap(s)
    }

    fun redo() {
        val s = history.redo(History.Snap(doc, selStart)) ?: return
        restoreSnap(s)
    }

    private fun restoreSnap(s: History.Snap) {
        doc = s.text
        blocks = Blocks.parse(s.text)
        dirty = doc != savedText
        canUndo = history.canUndo
        canRedo = history.canRedo
        selStart = s.sel.coerceIn(0, doc.length)
        selEnd = selStart
        if (focusedBlock >= 0) focusedBlock = focusIndexFor(selStart)
        scheduleAutosave()
        if (searchOpen) refreshMatches(keepNear = selStart)
        version++
    }

    /** Runs a toolbar operation on the current selection and counts its use (8章). */
    fun tool(id: String, op: (String, Int, Int) -> Edit) {
        if (readOnly) return
        val e = op(doc, minOf(selStart, selEnd), maxOf(selStart, selEnd))
        applyEdit(e)
        countTool(id)
    }

    fun countTool(id: String) {
        val u = settings.toolUsage.toMutableMap()
        u[id] = (u[id] ?: 0) + 1
        updateSettings(settings.copy(toolUsage = u))
    }

    fun replaceTable(index: Int, t: Table) {
        val b = blocks.getOrNull(index) ?: return
        if (b.type != BlockType.TABLE) return
        val md = t.toMarkdown()
        setDoc(doc.substring(0, b.start) + md + doc.substring(b.end), b.start, force = true)
    }

    fun deleteBlock(index: Int) {
        val b = blocks.getOrNull(index) ?: return
        var end = b.end
        if (end < doc.length && doc[end] == '\n') end++
        setDoc(doc.substring(0, b.start) + doc.substring(end), b.start, force = true)
    }

    fun switchMode(m: Mode) {
        if (m == mode) return
        // Keep the reading position: scroll to the block that holds the selection.
        mode = m
        focusedBlock = -1
        scrollRequest = if (m == Mode.PREVIEW) Blocks.indexAt(blocks, selStart).coerceAtLeast(0) else selStart
        version++
    }

    // ---------- search ----------

    fun updateQuery(q: String) {
        query = q
        refreshMatches(keepNear = selStart)
    }

    fun setOptions(o: Search.Options) {
        searchOptions = o
        refreshMatches(keepNear = selStart)
    }

    private fun refreshMatches(keepNear: Int) {
        matches = Search.findAll(doc, query, searchOptions)
        current = if (matches.isEmpty()) -1 else Search.next(matches, keepNear)
    }

    fun findNext() {
        if (matches.isEmpty()) return
        current = if (current < 0) 0 else (current + 1) % matches.size
        revealCurrent()
    }

    fun findPrev() {
        if (matches.isEmpty()) return
        current = if (current <= 0) matches.size - 1 else current - 1
        revealCurrent()
    }

    private fun revealCurrent() {
        val m = matches.getOrNull(current) ?: return
        selStart = m.first
        selEnd = m.last + 1
        scrollRequest = if (mode == Mode.PREVIEW) Blocks.indexAt(blocks, m.first).coerceAtLeast(0) else m.first
        if (mode == Mode.SYNTAX) version++
    }

    fun replaceCurrent() {
        if (readOnly) return
        val m = matches.getOrNull(current) ?: return
        val e = Search.replaceOne(doc, m, query, replacement, searchOptions)
        setDoc(e.text, e.selStart, force = true)
        refreshMatches(keepNear = e.selStart)
        revealCurrent()
    }

    fun replaceAll() {
        if (readOnly) return
        val (t, n) = Search.replaceAll(doc, query, replacement, searchOptions)
        if (n > 0) setDoc(t, 0, force = true)
        refreshMatches(0)
        toast(if (n > 0) "${n}件置き換えました" else "見つかりませんでした")
    }

    fun closeSearch() {
        searchOpen = false
        matches = emptyList()
        current = -1
    }

    // ---------- saving ----------

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(1500)
            autosaveNow()
        }
    }

    /** Draft for new documents; "<名前>_自動保存.md" for files. Never overwrites the original. */
    fun autosaveNow() {
        if (screen != Screen.EDITOR) return
        val u = uri
        val text = doc
        if (u == null) {
            if (fileName == "使い方サンプル.md" && !dirty) return
            if (text.isEmpty()) {
                store.clearDraft()
                return
            }
            viewModelScope.launch(Dispatchers.IO) { runCatching { store.saveDraft(text) } }
            hasDraft = true
            return
        }
        if (!settings.autosave || !dirty) return
        val tree = copyTree
        if (tree == null) {
            if (!store.treeAllowsSkip(u) && ask == null) ask = Ask.Tree(TreeReason.AUTOSAVE)
            return
        }
        val name = fileName
        viewModelScope.launch(Dispatchers.IO) {
            try {
                store.writeCopy(tree, name, text)
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { copyTree = null }
            }
        }
    }

    val hasFolderAccess: Boolean get() = copyTree != null
    val folderTree: Uri? get() = copyTree

    fun initialFolder(): Uri? = uri?.let { store.initialFolderUri(it) }

    fun folderGranted(tree: Uri, reason: TreeReason) {
        val u = uri ?: return
        store.rememberTree(u, tree)
        copyTree = tree
        store.setNoAuto(u, false)
        refreshFolders()
        when (reason) {
            TreeReason.AUTOSAVE -> {
                toast("自動保存のコピーを「${store.copyName(fileName)}」に作ります")
                autosaveNow()
            }
            TreeReason.IMAGES -> version++
            TreeReason.INSERT_IMAGE -> toast("もう一度「画像」ボタンから写真を選んでください")
        }
    }

    fun skipAutosaveForFile() {
        uri?.let { store.setNoAuto(it, true) }
    }

    /** 保存: overwrite the original (manual only). */
    fun save(forceUtf8: Boolean = false, then: (() -> Unit)? = null): Boolean {
        val u = uri ?: return false
        var info = codec
        if (forceUtf8) info = info.copy(charset = "UTF-8")
        val bad = TextCodec.unmappable(doc, info)
        if (bad.isNotEmpty()) {
            ask = Ask.Encoding(bad.take(10).joinToString(""))
            return false
        }
        val text = doc
        val name = fileName
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { store.writeText(u, text, info) }
                codec = info
                savedText = text
                dirty = doc != savedText
                val tree = copyTree
                if (tree != null) {
                    withContext(Dispatchers.IO) {
                        if (settings.deleteCopyAfterSave) store.deleteCopy(tree, name) else runCatching { store.writeCopy(tree, name, text) }
                    }
                }
                toast("保存しました")
                then?.invoke()
            } catch (_: Exception) {
                toast("このファイルには上書きできませんでした。「名前を付けて保存」をお使いください。")
            }
        }
        return true
    }

    /** 名前を付けて保存 result. */
    fun savedAs(u: Uri) {
        store.takePermission(u)
        val text = doc
        viewModelScope.launch {
            try {
                val info = if (TextCodec.unmappable(text, codec).isEmpty()) codec else codec.copy(charset = "UTF-8")
                withContext(Dispatchers.IO) { store.writeText(u, text, info) }
                val name = withContext(Dispatchers.IO) { store.displayName(u) }
                val wasNew = uri == null
                uri = u
                fileName = name
                codec = info
                savedText = text
                dirty = false
                copyTree = store.treeFor(u)
                if (wasNew) {
                    store.clearDraft()
                    hasDraft = false
                }
                recent = RecentCodec.touch(recent, RecentFile(u.toString(), name, System.currentTimeMillis()))
                store.saveRecent(recent)
                toast("「$name」に保存しました")
            } catch (e: Exception) {
                toast("保存できませんでした: ${e.message ?: ""}")
            }
        }
    }

    /** Back / close from the editor. */
    fun requestClose() {
        when {
            uri == null && doc.isNotEmpty() && fileName != "使い方サンプル.md" -> ask = Ask.CloseNew
            uri == null && fileName == "使い方サンプル.md" && dirty -> ask = Ask.CloseNew
            uri != null && dirty -> ask = Ask.CloseUnsaved
            else -> closeEditor()
        }
    }

    fun closeEditor(discardDraft: Boolean = false) {
        autosaveJob?.cancel()
        if (discardDraft) {
            store.clearDraft()
        } else if (uri == null && doc.isNotEmpty() && (fileName != "使い方サンプル.md" || dirty)) {
            runCatching { store.saveDraft(doc) }
        } else if (uri != null && dirty) {
            autosaveNow()
        }
        screen = Screen.HOME
        focusedBlock = -1
        refreshFolders()
    }

    fun onPause() {
        autosaveJob?.cancel()
        autosaveNow()
    }

    // ---------- outline (P5) ----------

    fun headings(): List<Pair<Int, Block>> = Blocks.headings(doc, blocks)

    fun jumpToBlock(index: Int) {
        val b = blocks.getOrNull(index) ?: return
        selStart = b.contentStart
        selEnd = b.contentStart
        scrollRequest = if (mode == Mode.PREVIEW) index else b.start
        version++
    }
}
