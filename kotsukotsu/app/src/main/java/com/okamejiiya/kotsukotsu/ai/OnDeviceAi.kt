package com.okamejiiya.kotsukotsu.ai

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow

/**
 * Gemini Nano through the ML Kit GenAI Prompt API (runs fully on the device via AICore).
 * Only some recent phones support it; everywhere else the coach uses its rule-based advice.
 */
object OnDeviceAi {
    private const val TAG = "OnDeviceAi"

    enum class Status { CHECKING, AVAILABLE, DOWNLOADABLE, DOWNLOADING, UNAVAILABLE }

    private val _status = MutableStateFlow(Status.CHECKING)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _downloaded = MutableStateFlow(0L)
    val downloadedBytes: StateFlow<Long> = _downloaded.asStateFlow()

    private var model: GenerativeModel? = null

    private fun client(): GenerativeModel? = model ?: runCatching { Generation.getClient() }
        .onFailure { Log.i(TAG, "Prompt API not available", it) }.getOrNull().also { model = it }

    suspend fun refresh() {
        val m = client()
        if (m == null) {
            _status.value = Status.UNAVAILABLE; return
        }
        _status.value = try {
            when (m.checkStatus()) {
                FeatureStatus.AVAILABLE -> Status.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> Status.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> Status.DOWNLOADING
                else -> Status.UNAVAILABLE
            }
        } catch (e: Exception) {
            Log.i(TAG, "checkStatus failed", e)
            Status.UNAVAILABLE
        }
    }

    suspend fun download() {
        val m = client() ?: return
        _status.value = Status.DOWNLOADING
        try {
            m.download().collect { st ->
                when (st) {
                    is DownloadStatus.DownloadProgress -> _downloaded.value = st.totalBytesDownloaded
                    is DownloadStatus.DownloadFailed -> {
                        Log.w(TAG, "download failed", st.e); _status.value = Status.DOWNLOADABLE
                    }
                    DownloadStatus.DownloadCompleted -> _status.value = Status.AVAILABLE
                    else -> Unit
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "download failed", e)
            refresh()
        }
    }

    /** Streams the growing answer text. Throws when the model fails (the caller falls back to rule-based advice). */
    fun ask(prompt: String): Flow<String> = flow {
        val m = client() ?: error("unavailable")
        val sb = StringBuilder()
        val request = generateContentRequest(TextPart(prompt)) {
            temperature = 0.6f
            topK = 20
        }
        m.generateContentStream(request).collect { chunk ->
            val t = chunk.candidates.firstOrNull()?.text.orEmpty()
            if (t.isNotEmpty()) {
                sb.append(t)
                emit(sb.toString())
            }
        }
    }
}
