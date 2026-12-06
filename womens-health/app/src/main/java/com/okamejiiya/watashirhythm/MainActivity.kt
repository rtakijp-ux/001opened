package com.okamejiiya.watashirhythm

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.okamejiiya.watashirhythm.data.Repository
import com.okamejiiya.watashirhythm.health.HealthSync
import com.okamejiiya.watashirhythm.notify.Notifier
import kotlinx.coroutines.launch
import com.okamejiiya.watashirhythm.ui.Actions
import com.okamejiiya.watashirhythm.ui.App
import com.okamejiiya.watashirhythm.ui.RhythmTheme

class MainActivity : AppCompatActivity() {
    private var unlocked by mutableStateOf(false)
    private var backgroundAt = 0L
    private lateinit var permissionLauncher: ActivityResultLauncher<Set<String>>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = Repository.get(this)
        val sync = HealthSync(this)
        permissionLauncher = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
            // Keep the switch on even with partial grants; each data type is checked before use.
            if (granted.isEmpty()) repo.update { it.copy(profile = it.profile.copy(healthConnect = false)) }
            else repo.update { it.copy(profile = it.profile.copy(healthConnect = true)) }
        }
        val actions = Actions(repo, sync, lifecycleScope) {
            runCatching { permissionLauncher.launch(HealthSync.PERMISSIONS) }
        }
        unlocked = savedInstanceState?.getBoolean(KEY_UNLOCKED) ?: false
        // Keep the next reminder in step with every change (records move predictions, settings move times).
        lifecycleScope.launch { repo.state.collect { Notifier.reschedule(applicationContext, it) } }

        setContent {
            RhythmTheme {
                val state by repo.state.collectAsStateWithLifecycle()
                Surface(Modifier.fillMaxSize()) {
                    if (state.profile.appLock && !unlocked) {
                        LockScreen(onUnlock = ::authenticate)
                        LaunchedEffect(Unit) { authenticate() }
                    } else {
                        App(actions)
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_UNLOCKED, unlocked)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) backgroundAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Lock again after 30 seconds in the background.
        if (backgroundAt != 0L && SystemClock.elapsedRealtime() - backgroundAt > 30_000) unlocked = false
    }

    private fun authenticate() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                unlocked = true
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.lock_prompt_title))
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build()
        runCatching { prompt.authenticate(info) }
    }

    private companion object {
        const val KEY_UNLOCKED = "unlocked"
    }
}

@androidx.compose.runtime.Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null)
        Text(stringResource(R.string.locked), style = MaterialTheme.typography.titleMedium)
        Button(onClick = onUnlock) { Text(stringResource(R.string.unlock)) }
    }
}
