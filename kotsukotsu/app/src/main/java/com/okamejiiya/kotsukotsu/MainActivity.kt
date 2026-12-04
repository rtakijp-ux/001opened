package com.okamejiiya.kotsukotsu

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.okamejiiya.kotsukotsu.ui.KotsuRoot
import com.okamejiiya.kotsukotsu.ui.theme.KotsuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val billing = (application as KotsuApp).billing
        setContent {
            KotsuTheme { KotsuRoot(billing) }
        }
    }

    override fun onResume() {
        super.onResume()
        // Silently restores Premium (and drops it when a subscription has ended).
        (application as KotsuApp).billing.refresh()
    }
}
