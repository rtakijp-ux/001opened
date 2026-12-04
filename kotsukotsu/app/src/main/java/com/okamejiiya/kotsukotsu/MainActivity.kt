package com.okamejiiya.kotsukotsu

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.okamejiiya.kotsukotsu.ui.KotsuRoot

/** AppCompatActivity so the in-app language choice (AppCompatDelegate.setApplicationLocales) works on every Android version. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val billing = (application as KotsuApp).billing
        setContent { KotsuRoot(billing) }
    }

    override fun onResume() {
        super.onResume()
        // Silently restores Premium (and drops it when a subscription has ended).
        (application as KotsuApp).billing.refresh()
    }
}
