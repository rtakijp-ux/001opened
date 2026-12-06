package com.okamejiiya.watashirhythm.data

import android.content.Context
import com.okamejiiya.watashirhythm.domain.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Single source of truth for the app state; every change is saved encrypted in the background. */
class Repository private constructor(context: Context) {
    private val store = SecureStore(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveLock = Mutex()

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private fun load(): AppState = store.read()?.let { runCatching { StateCodec.decode(it) }.getOrNull() } ?: AppState()

    fun update(change: (AppState) -> AppState) {
        synchronized(this) {
            _state.value = change(_state.value)
        }
        scope.launch { saveLock.withLock { store.write(StateCodec.encode(_state.value)) } }
    }

    /** Like [update], but saves before returning (for broadcast receivers, whose process may end soon). */
    suspend fun updateNow(change: (AppState) -> AppState) {
        synchronized(this) { _state.value = change(_state.value) }
        saveLock.withLock { store.write(StateCodec.encode(_state.value)) }
    }

    fun deleteEverything() {
        synchronized(this) { _state.value = AppState() }
        scope.launch { saveLock.withLock { store.deleteAll() } }
    }

    companion object {
        @Volatile private var instance: Repository? = null
        fun get(context: Context): Repository =
            instance ?: synchronized(this) { instance ?: Repository(context).also { instance = it } }
    }
}
