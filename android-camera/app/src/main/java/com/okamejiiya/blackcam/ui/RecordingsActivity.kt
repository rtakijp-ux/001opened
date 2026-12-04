package com.okamejiiya.blackcam.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.util.LruCache
import android.util.Size
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.okamejiiya.blackcam.R
import com.okamejiiya.blackcam.data.SaveTarget
import com.okamejiiya.blackcam.data.Settings
import com.okamejiiya.blackcam.domain.VideoMath
import com.okamejiiya.blackcam.system.VideoEntry
import com.okamejiiya.blackcam.system.VideoStore
import java.util.Date
import java.util.concurrent.Executors

/** In-app list of BlackCam videos: play, share, lock (P3) and delete (P6). */
class RecordingsActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var store: VideoStore
    private val main = Handler(Looper.getMainLooper())
    private val bg = Executors.newFixedThreadPool(2)
    private val thumbs = LruCache<String, Bitmap>(60)
    private var entries: List<VideoEntry> = emptyList()
    private lateinit var listView: ListView
    private lateinit var empty: TextView
    private lateinit var summary: TextView
    private val adapter = Adapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_recordings)
        settings = Settings(this)
        store = VideoStore(this)
        listView = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        summary = findViewById(R.id.summary)
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ -> play(entries[position]) }
        listView.setOnItemLongClickListener { _, _, position, _ ->
            showActions(entries[position])
            true
        }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        bg.execute {
            val folder = settings.folderUri
            val all = (store.list(SaveTarget.DCIM, null) + store.list(SaveTarget.MOVIES, null) +
                if (!folder.isNullOrBlank()) store.list(SaveTarget.FOLDER, folder) else emptyList())
                .sortedByDescending { it.modifiedMillis }
            main.post {
                if (isDestroyed) return@post
                entries = all
                adapter.notifyDataSetChanged()
                empty.visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
                listView.visibility = if (all.isEmpty()) View.GONE else View.VISIBLE
                val total = all.sumOf { it.sizeBytes }
                val loop = settings.loopCapacityGb
                summary.text = if (loop > 0) getString(R.string.recordings_summary_loop, all.size, VideoMath.formatBytes(total), loop)
                else getString(R.string.recordings_summary, all.size, VideoMath.formatBytes(total))
            }
        }
    }

    private fun play(e: VideoEntry) {
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(e.uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (ex: Exception) {
            toast(getString(R.string.no_player))
        }
    }

    private fun share(e: VideoEntry) {
        val send = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, e.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, getString(R.string.action_share)))
    }

    private fun showActions(e: VideoEntry) {
        val locked = settings.isLocked(e.name)
        val items = arrayOf(
            getString(R.string.action_play),
            getString(R.string.action_share),
            getString(if (locked) R.string.action_unlock else R.string.action_lock),
            getString(R.string.action_delete),
        )
        AlertDialog.Builder(this)
            .setTitle(e.name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> play(e)
                    1 -> share(e)
                    2 -> {
                        settings.setLocked(e.name, !locked)
                        adapter.notifyDataSetChanged()
                    }
                    3 -> confirmDelete(e)
                }
            }
            .show()
    }

    private fun confirmDelete(e: VideoEntry) {
        if (settings.isLocked(e.name)) {
            toast(getString(R.string.locked_cannot_delete))
            return
        }
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.confirm_delete, e.name))
            .setPositiveButton(R.string.action_delete) { _, _ -> delete(e) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun delete(e: VideoEntry) {
        bg.execute {
            val ok = store.delete(e)
            main.post {
                if (ok) {
                    reload()
                } else if (e.mediaStore) {
                    // Videos from a previous install are not ours any more: ask the system.
                    try {
                        val req = VideoStore.mediaStoreDeleteRequest(this, listOf(e.uri))
                        startIntentSenderForResult(req.intentSender, REQ_DELETE, null, 0, 0, 0)
                    } catch (ex: Exception) {
                        toast(getString(R.string.delete_failed))
                    }
                } else {
                    toast(getString(R.string.delete_failed))
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_DELETE) reload()
    }

    override fun onDestroy() {
        bg.shutdownNow()
        super.onDestroy()
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: layoutInflater.inflate(R.layout.item_recording, parent, false)
            val e = entries[position]
            val lock = if (settings.isLocked(e.name)) getString(R.string.locked_mark) else ""
            v.findViewById<TextView>(R.id.name).text = lock + e.name
            val date = DateFormat.getMediumDateFormat(this@RecordingsActivity).format(Date(e.modifiedMillis)) + " " +
                DateFormat.getTimeFormat(this@RecordingsActivity).format(Date(e.modifiedMillis))
            val dur = if (e.durationMs > 0) " · " + VideoMath.formatElapsed(e.durationMs / 1000) else ""
            v.findViewById<TextView>(R.id.info).text = "$date · ${VideoMath.formatBytes(e.sizeBytes)}$dur\n${e.location}"
            val img = v.findViewById<ImageView>(R.id.thumb)
            val key = e.uri.toString()
            img.tag = key
            val cached = thumbs.get(key)
            if (cached != null) {
                img.setImageBitmap(cached)
            } else {
                img.setImageDrawable(null)
                bg.execute {
                    val bmp = try {
                        contentResolver.loadThumbnail(e.uri, Size(192, 128), null)
                    } catch (ex: Exception) {
                        null
                    } ?: return@execute
                    thumbs.put(key, bmp)
                    main.post { if (img.tag == key) img.setImageBitmap(bmp) }
                }
            }
            return v
        }
    }

    companion object {
        private const val REQ_DELETE = 10
    }
}
