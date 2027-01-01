package io.github.auborddulit.scanface.papiers

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import io.github.auborddulit.scanface.page.Boite
import io.github.auborddulit.scanface.page.Mot
import io.github.auborddulit.scanface.page.PageLue
import java.io.File
import kotlin.math.roundToInt

/** Le texte de la première page d'un PDF, mot par mot, avec sa place. Celui d'Android ne sait pas le faire avant la version 15. */
internal object TexteDuPdf {
    /** Moins de lettres que cela : un tampon ou un numéro de page posé sur une image, pas le papier. */
    private const val LETTRES = 20

    /** Les places sont en points entiers : agrandies, elles gardent leur précision. */
    private const val ECHELLE = 4f

    fun lire(pdf: File): PageLue? = try {
        PDDocument.load(pdf, MemoryUsageSetting.setupMixed(MEMOIRE)).use { document ->
            val page = document.getPage(0)
            val mots = Releve().apply { getText(document) }.mots
            PageLue(mots, (page.mediaBox.width * ECHELLE).roundToInt(), (page.mediaBox.height * ECHELLE).roundToInt())
                .takeIf { mots.sumOf { mot -> mot.texte.count(Char::isLetter) } >= LETTRES }
        }
    } catch (_: Exception) {
        null // Le PDF s'ouvrait : sa première page sera lue comme une photo.
    } catch (_: LinkageError) {
        null // Un PDF chiffré avec un certificat : ce qu'il faut pour le déchiffrer n'est pas dans l'app.
    } catch (_: StackOverflowError) {
        null
    }

    private const val MEMOIRE = 32L * 1024 * 1024

    private class Releve : PDFTextStripper() {
        val mots = mutableListOf<Mot>()
        private val ligne = mutableListOf<Mot>()

        init {
            sortByPosition = true
            startPage = 1
            endPage = 1
        }

        override fun writeString(texte: String, lettres: List<TextPosition>) {
            var debut = 0
            while (debut < lettres.size) {
                if (lettres[debut].unicode.isNullOrBlank()) {
                    debut++
                    continue
                }
                var fin = debut
                while (fin < lettres.size && !lettres[fin].unicode.isNullOrBlank()) fin++
                ligne += mot(lettres.subList(debut, fin))
                debut = fin
            }
        }

        private fun mot(lettres: List<TextPosition>): Mot {
            val taille = lettres.maxOf { it.fontSizeInPt } * ECHELLE
            val bas = lettres.maxOf { it.yDirAdj } * ECHELLE
            val boite = Boite(
                (lettres.minOf { it.xDirAdj } * ECHELLE).roundToInt(), (bas - taille * HAUTEUR).roundToInt(),
                (lettres.maxOf { it.xDirAdj + it.widthDirAdj } * ECHELLE).roundToInt(), bas.roundToInt(),
            )
            return Mot(lettres.joinToString("") { it.unicode }, boite, boite, 100f, taille.toDouble())
        }

        override fun writeLineSeparator() {
            finirLaLigne()
            super.writeLineSeparator()
        }

        override fun endPage(page: com.tom_roush.pdfbox.pdmodel.PDPage?) {
            finirLaLigne()
            super.endPage(page)
        }

        /** Tous les mots de la ligne reçoivent la place de la ligne entière. */
        private fun finirLaLigne() {
            if (ligne.isEmpty()) return
            val place = Boite(ligne.minOf { it.boite.gauche }, ligne.minOf { it.boite.haut }, ligne.maxOf { it.boite.droite }, ligne.maxOf { it.boite.bas })
            ligne.mapTo(mots) { Mot(it.texte, it.boite, place, it.confiance, it.taille) }
            ligne.clear()
        }

        private companion object {
            /** La hauteur d'une majuscule, en part de la taille des lettres. */
            const val HAUTEUR = 0.72f
        }
    }
}
