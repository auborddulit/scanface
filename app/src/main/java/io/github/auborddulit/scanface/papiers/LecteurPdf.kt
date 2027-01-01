package io.github.auborddulit.scanface.papiers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import io.github.auborddulit.scanface.page.PageLue
import java.io.File
import java.io.IOException
import kotlin.math.sqrt

/** Pourquoi un fichier reçu n'a pas pu devenir un papier. */
enum class Refus { PAS_UN_PDF, PROTEGE, ABIME, ILLISIBLE, PLUS_DE_PLACE, PHOTO_RATEE }

class FichierRefuse(val refus: Refus) : Exception()

/** Ce que l'app a besoin de savoir d'un PDF. Les essais en emploient un faux : celui d'Android n'existe que sur un téléphone. */
interface LecteurPdf {
    /** Le nombre de pages. Lève [FichierRefuse] si ce n'est pas un PDF lisible. */
    fun pages(pdf: File): Int

    /** La première page en image, de [largeur] points au plus. Null si elle ne se dessine pas. */
    fun vignette(pdf: File, largeur: Int): Bitmap?

    /** La première page en image, de [points] points en tout, pour y lire le texte. Null si elle ne se dessine pas. */
    fun image(pdf: File, points: Int): Bitmap?

    /** Le texte que la première page contient déjà. Null s'il n'y en a pas assez pour que ce soit le papier lui-même. */
    fun texte(pdf: File): PageLue?
}

/** Le lecteur de PDF d'Android ; PdfBox pour le texte. */
class LecteurAndroid(contexte: Context) : LecteurPdf {
    init {
        PDFBoxResourceLoader.init(contexte) // ses tables de lettres sont dans l'APK
    }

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

    // Une page très haute (un ticket de caisse) est limitée à trois fois la largeur.
    override fun vignette(pdf: File, largeur: Int): Bitmap? = dessiner(pdf) { l, h -> minOf(largeur / l, largeur * 3 / h) }

    override fun image(pdf: File, points: Int): Bitmap? = dessiner(pdf) { l, h -> sqrt(points / (l * h)) }

    override fun texte(pdf: File): PageLue? = TexteDuPdf.lire(pdf)

    private fun dessiner(pdf: File, echelle: (largeur: Float, hauteur: Float) -> Float): Bitmap? = try {
        ouvrir(pdf) { lecteur ->
            lecteur.openPage(0).use { page ->
                val echelle = echelle(page.width.toFloat(), page.height.toFloat())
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

    companion object {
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
}
