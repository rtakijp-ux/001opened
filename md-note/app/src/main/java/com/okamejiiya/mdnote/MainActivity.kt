package com.okamejiiya.mdnote

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.okamejiiya.mdnote.ui.EditorScreen
import com.okamejiiya.mdnote.ui.HomeScreen
import com.okamejiiya.mdnote.ui.MdTheme
import com.okamejiiya.mdnote.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    /** Where to go back from the settings screen. */
    private var settingsFrom = Screen.HOME

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            MdTheme(vm.settings.theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (vm.screen) {
                        Screen.HOME -> {
                            settingsFrom = Screen.HOME
                            HomeScreen(vm)
                        }
                        Screen.EDITOR -> {
                            settingsFrom = Screen.EDITOR
                            EditorScreen(vm)
                        }
                        Screen.SETTINGS -> SettingsScreen(vm, onBack = { vm.screen = settingsFrom })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** .md files shared or opened from other apps (VIEW / EDIT). */
    private fun handleIntent(i: Intent?) {
        if (i == null) return
        if (i.action == Intent.ACTION_VIEW || i.action == Intent.ACTION_EDIT) {
            val u = i.data ?: return
            if (vm.screen == Screen.EDITOR && vm.dirty) vm.onPause()
            vm.open(u, persist = (i.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0)
        }
    }

    override fun onPause() {
        super.onPause()
        vm.onPause()
    }
}
