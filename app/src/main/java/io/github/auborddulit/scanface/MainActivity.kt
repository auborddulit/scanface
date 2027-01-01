package io.github.auborddulit.scanface

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.LangueAppli

class MainActivity : ComponentActivity() {
    /** Avant Android 13, le kit applique lui-même la langue choisie dans les réglages. */
    override fun attachBaseContext(base: Context) = super.attachBaseContext(LangueAppli.habiller(base))

    private val atelier get() = (application as Scanface).atelier

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KitTheme(mode = atelier.reglages.theme, accent = atelier.reglages.accent) { Appli(atelier) }
        }
        // Un écran redessiné, ou rouvert depuis les apps récentes, ne reçoit pas le même PDF une deuxième fois.
        val dejaRecu = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!dejaRecu) recevoir(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recevoir(intent)
    }

    override fun onStart() {
        super.onStart()
        atelier.envoyer()
    }

    /** Un PDF arrivé par « Partager » ou « Ouvrir avec ». */
    private fun recevoir(intent: Intent) {
        val adresse = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return
        atelier.importer(adresse)
    }
}
