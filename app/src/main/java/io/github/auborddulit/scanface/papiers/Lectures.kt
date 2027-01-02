package io.github.auborddulit.scanface.papiers

import io.github.auborddulit.scanface.page.LectureDuPapier
import io.github.auborddulit.scanface.page.PageLue
import io.github.auborddulit.scanface.page.PdfUnePage
import io.github.auborddulit.scanface.page.TitreConnu
import io.github.auborddulit.scanface.photo.LecteurDeTexte
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lit les papiers, un par un : propose le titre et la date, et met le texte reconnu dans le PDF d'une photo.
 * Une lecture ratée n'empêche jamais un papier de partir.
 */
class Lectures(
    private val depot: Depot,
    private val pdf: LecteurPdf,
    private val texte: LecteurDeTexte,
    private val aujourdhui: () -> LocalDate,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val connus: () -> List<TitreConnu> = { emptyList() },
) {
    private val verrou = Mutex()

    /** Revient quand le papier [id] a été lu, ou que l'app a renoncé à le lire. */
    suspend fun lire(id: String) = verrou.withLock {
        withContext(io) {
            val papier = depot.papier(id)?.takeIf { it.lecture == Lecture.A_FAIRE } ?: return@withContext
            // Noté avant de commencer : si la lecture fait fermer l'app, le prochain essai est compté.
            depot.modifier(id) { it.copy(essaisDeLecture = it.essaisDeLecture + 1) }
            finir(id, if (papier.essaisDeLecture < ESSAIS) essayer(papier) else null)
        }
    }

    private fun essayer(papier: Papier): PageLue? = try {
        val fichier = depot.pdf(papier.id)
        val dejaLa = if (papier.photo) null else pdf.texte(fichier)
        dejaLa ?: pdf.image(fichier, POINTS)?.let { image ->
            try {
                texte.lire(image)
            } finally {
                image.recycle()
            }
        }?.also { if (papier.photo) completer(papier, it) }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: LinkageError) {
        null // Téléphone sans la bonne version des bibliothèques.
    }

    /** Un envoi a déjà commencé : le fichier doit rester le même, pour être reconnu s'il est arrivé. */
    private fun completer(papier: Papier, lue: PageLue) {
        if (depot.papier(papier.id)?.envoiIncertain != false) return
        try {
            PdfUnePage.avecTexte(depot.pdf(papier.id).readBytes(), lue)?.let { depot.remplacerPdf(papier.id, it) }
        } catch (_: IOException) {
            // Téléphone plein : le PDF reste sans son texte, et la lecture sert quand même.
        }
    }

    private fun finir(id: String, lue: PageLue?) {
        val propose = lue?.let { LectureDuPapier.lire(it.mots, aujourdhui(), connus()) }
        depot.modifier(id) {
            val lu = it.copy(
                lecture = if (propose?.date != null) Lecture.DATE_TROUVEE else Lecture.DATE_ABSENTE,
                titresPossibles = propose?.autres.orEmpty(), emetteur = propose?.emetteur,
            )
            // Déjà validé par l'utilisateur : il part sous le nom qui était affiché.
            if (it.etat == Etat.EN_ATTENTE) lu
            else lu.copy(
                titre = if (it.titreTape) it.titre else propose?.titre.orEmpty(),
                date = if (it.dateTapee) it.date else propose?.date ?: aujourdhui(),
            )
        }
    }

    companion object {
        private const val ESSAIS = 2

        /** Comme la page tirée d'une photo : environ 200 points par pouce sur une page A4. */
        const val POINTS = 4_000_000
    }
}
