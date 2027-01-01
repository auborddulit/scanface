package io.github.auborddulit.scanface.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.googlecode.tesseract.android.TessBaseAPI
import com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel
import io.github.auborddulit.scanface.page.Boite
import io.github.auborddulit.scanface.page.Mot
import io.github.auborddulit.scanface.page.PageLue
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Timer
import kotlin.concurrent.schedule

/** Lit le texte d'une image, sans jamais l'envoyer ailleurs. Les essais en emploient un faux. */
interface LecteurDeTexte {
    /** Lève une exception si l'image ne peut pas être lue. */
    fun lire(image: Bitmap): PageLue
}

/** Tesseract, avec le français et l'anglais livrés dans l'app : rien n'est téléchargé. */
class Tesseract(private val contexte: Context) : LecteurDeTexte {
    override fun lire(image: Bitmap): PageLue {
        val dossier = langues()
        val tesseract = TessBaseAPI()
        // Une page illisible peut occuper Tesseract très longtemps, et le papier attendrait pour partir.
        val minuteur = Timer(true)
        try {
            if (!tesseract.init(dossier.path, LANGUES.joinToString("+"), TessBaseAPI.OEM_LSTM_ONLY)) throw IOException("Langues illisibles")
            tesseract.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            // « Sauvola » : sépare l'encre du papier petit bout par petit bout. Une photo mal éclairée se lit bien mieux.
            tesseract.setVariable("thresholding_method", "2")
            tesseract.setImage(image)
            minuteur.schedule(LIMITE) { tesseract.stop() }
            tesseract.getHOCRText(0) // lance la lecture ; c'est la seule façon qui puisse s'interrompre
            minuteur.cancel()
            return PageLue(mots(tesseract), image.width, image.height)
        } finally {
            minuteur.cancel()
            tesseract.recycle()
        }
    }

    private fun mots(tesseract: TessBaseAPI): List<Mot> {
        val resultat = tesseract.resultIterator ?: return emptyList()
        try {
            val mots = mutableListOf<Mot>()
            resultat.begin()
            do {
                val texte = resultat.getUTF8Text(PageIteratorLevel.RIL_WORD)?.trim()
                val confiance = resultat.confidence(PageIteratorLevel.RIL_WORD)
                if (texte.isNullOrEmpty() || confiance < CONFIANCE) continue
                mots += Mot(
                    texte, resultat.getBoundingRect(PageIteratorLevel.RIL_WORD).boite(),
                    resultat.getBoundingRect(PageIteratorLevel.RIL_TEXTLINE).boite(), confiance,
                )
            } while (resultat.next(PageIteratorLevel.RIL_WORD))
            return mots
        } finally {
            resultat.delete()
        }
    }

    private fun Rect.boite() = Boite(left, top, right, bottom)

    /** Tesseract ne sait pas lire dans l'APK : les langues sont copiées une fois dans le dossier privé de l'app. */
    private fun langues(): File {
        val dossier = File(contexte.noBackupFilesDir, VERSION)
        val langues = File(dossier, "tessdata")
        langues.mkdirs()
        for (langue in LANGUES) {
            val nom = "$langue.traineddata"
            val fichier = File(langues, nom)
            if (fichier.exists()) continue
            val copie = File(langues, "$nom.provisoire")
            contexte.assets.open("tessdata/$nom").use { source ->
                FileOutputStream(copie).use { sortie ->
                    source.copyTo(sortie)
                    sortie.fd.sync()
                }
            }
            if (!copie.renameTo(fichier)) throw IOException("Copie impossible")
        }
        return dossier
    }

    private companion object {
        val LANGUES = listOf("fra", "eng")

        /** À changer quand les fichiers de langue changent. */
        const val VERSION = "tesseract-1"
        const val LIMITE = 60_000L

        /** En dessous, Tesseract a surtout lu des traits et des taches. */
        const val CONFIANCE = 50f
    }
}
