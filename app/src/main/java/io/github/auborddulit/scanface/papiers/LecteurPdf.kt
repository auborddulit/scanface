package io.github.auborddulit.scanface.papiers

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException

/** Pourquoi un fichier reçu n'a pas pu devenir un papier. */
enum class Refus { PAS_UN_PDF, PROTEGE, ABIME, ILLISIBLE, PLUS_DE_PLACE, PHOTO_RATEE }

class FichierRefuse(val refus: Refus) : Exception()

/** Ce que l'app a besoin de savoir d'un PDF. Les essais en emploient un faux : celui d'Android n'existe que sur un téléphone. */
interface LecteurPdf {
    /** Le nombre de pages. Lève [FichierRefuse] si ce n'est pas un PDF lisible. */
    fun pages(pdf: File): Int

    /** La première page en image, de [largeur] points au plus. Null si elle ne se dessine pas. */
    fun vignette(pdf: File, largeur: Int): Bitmap?
}

/** Le lecteur de PDF d'Android. */
object LecteurAndroid : LecteurPdf {
    override fun pages(pdf: File): Int {
        if (!commencePar(pdf, "%PDF-")) throw FichierRefuse(Refus.PAS_UN_PDF)
        val pages = try {
            ouvrir(pdf) { it.pageCount }
        } catch (_: SecurityException) {
            throw FichierRefuse(Refus.PROTEGE)
        } catch (_: Exception) {
            throw FichierRefuse(Refus.ABIME)
        }
        return pages.takeIf { it > 0 } ?: throw FichierRefuse(Refus.ABIME)
    }

    override fun vignette(pdf: File, largeur: Int): Bitmap? = try {
        ouvrir(pdf) { lecteur ->
            lecteur.openPage(0).use { page ->
                // Une page très haute (un ticket de caisse) est limitée à trois fois la largeur.
                val echelle = minOf(largeur / page.width.toFloat(), largeur * 3f / page.height)
                Bitmap.createBitmap((page.width * echelle).toInt().coerceAtLeast(1), (page.height * echelle).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun <T> ouvrir(pdf: File, lire: (PdfRenderer) -> T): T =
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { PdfRenderer(it).use(lire) }

    /** Certains PDF ont quelques octets avant leur marque : elle se cherche dans le premier kilo-octet, comme le font les lecteurs. */
    internal fun commencePar(fichier: File, marque: String): Boolean = try {
        fichier.inputStream().use { flux ->
            val debut = ByteArray(1024)
            var lus = 0
            while (lus < debut.size) {
                val n = flux.read(debut, lus, debut.size - lus)
                if (n < 0) break
                lus += n
            }
            marque in String(debut, 0, lus, Charsets.ISO_8859_1)
        }
    } catch (_: IOException) {
        false
    }
}
