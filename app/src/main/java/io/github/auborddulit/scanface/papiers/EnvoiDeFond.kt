package io.github.auborddulit.scanface.papiers

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.auborddulit.scanface.Scanface
import java.util.concurrent.TimeUnit

/** L'envoi confié à Android : il part dès que le réseau revient, même si l'app est fermée ou le téléphone redémarré. */
class EnvoiDeFond(contexte: Context, parametres: WorkerParameters) : CoroutineWorker(contexte, parametres) {
    override suspend fun doWork(): Result = when ((applicationContext as Scanface).atelier.expediteur.envoyerTout()) {
        Bilan.A_REPRENDRE -> Result.retry()
        // Un serveur qui refuse n'est pas harcelé : l'envoi reprend quand l'utilisateur se reconnecte.
        Bilan.TOUT_EST_PARTI, Bilan.CONNEXION_A_REFAIRE -> Result.success()
    }

    companion object {
        private const val NOM = "envoi"

        fun planifier(contexte: Context) {
            val travail = OneTimeWorkRequestBuilder<EnvoiDeFond>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(contexte).enqueueUniqueWork(NOM, ExistingWorkPolicy.KEEP, travail)
        }
    }
}
