package io.github.auborddulit.scanface

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import java.io.File

/** Prête un PDF au lecteur du téléphone, en lecture seule (d'après Magnum P.A.). */
object LecteurDuTelephone {
    /** Dans le cache de l'app : le papier ouvert, effacé au retour dans Scanface. */
    fun dossier(contexte: Context) = File(contexte.cacheDir, "ouverts")

    /** Faux si aucune app ne sait ouvrir un PDF. [contexte] : un écran, pour que le retour y ramène. */
    fun ouvrir(contexte: Context, pdf: File): Boolean {
        val adresse = FileProvider.getUriForFile(contexte, "${contexte.packageName}.fichiers", pdf)
        val demande = Intent(Intent.ACTION_VIEW).setDataAndType(adresse, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Scanface aussi sait recevoir un PDF : elle ne doit pas se proposer, ou elle importerait ses propres papiers.
        val paquets = contexte.packageManager
        val lecteurs = paquets.queryIntentActivities(demande, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo }.filter { it.packageName != contexte.packageName }
        val habituel = paquets.resolveActivity(demande, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        val choisi = lecteurs.singleOrNull() ?: lecteurs.firstOrNull { habituel != null && it.packageName == habituel.packageName && it.name == habituel.name }
        return try {
            when {
                lecteurs.isEmpty() -> return false
                choisi != null -> contexte.startActivity(demande.setComponent(ComponentName(choisi.packageName, choisi.name)))
                else -> contexte.startActivity(
                    Intent.createChooser(demande, null)
                        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(contexte, MainActivity::class.java))),
                )
            }
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
