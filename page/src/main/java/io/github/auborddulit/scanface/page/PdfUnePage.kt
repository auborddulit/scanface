package io.github.auborddulit.scanface.page

import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Un PDF d'une page, faite d'une seule image JPEG, gardée telle quelle. Le fabricant de PDF d'Android
 * recomprimerait l'image sans perte : un papier pèserait dix fois plus lourd.
 */
object PdfUnePage {
    /** Les mesures d'une page A4, en points de PDF. */
    private const val COURT = 595.28
    private const val LONG = 841.89

    /** La page tient dans une feuille A4, droite ou couchée, et garde ses proportions. */
    internal fun mesures(largeur: Int, hauteur: Int): Pair<Double, Double> {
        val (l, h) = if (largeur <= hauteur) COURT to LONG else LONG to COURT
        val echelle = minOf(l / largeur, h / hauteur)
        return largeur * echelle to hauteur * echelle
    }

    fun ecrire(page: PageScannee): ByteArray {
        val (l, h) = mesures(page.largeur, page.hauteur).let { (l, h) -> nombre(l) to nombre(h) }
        val dessin = "q $l 0 0 $h 0 0 cm /Im0 Do Q".toByteArray(Charsets.ISO_8859_1)
        val couleurs = if (page.grise) "/DeviceGray" else "/DeviceRGB"
        val sortie = ByteArrayOutputStream(page.jpeg.size + 1024)
        fun texte(t: String) = sortie.write(t.toByteArray(Charsets.ISO_8859_1))
        val places = mutableListOf<Int>()
        fun objet(entete: String, flux: ByteArray? = null) {
            places += sortie.size()
            texte("${places.size} 0 obj\n$entete\n")
            if (flux != null) {
                texte("stream\n")
                sortie.write(flux)
                texte("\nendstream\n")
            }
            texte("endobj\n")
        }

        texte("%PDF-1.4\n%")
        sortie.write(byteArrayOf(-30, -29, -49, -45)) // dit aux autres logiciels que le fichier n'est pas du simple texte
        texte("\n")
        objet("<< /Type /Catalog /Pages 2 0 R >>")
        objet("<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
        objet("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $l $h] /Resources << /XObject << /Im0 5 0 R >> >> /Contents 4 0 R >>")
        objet("<< /Length ${dessin.size} >>", dessin)
        objet(
            "<< /Type /XObject /Subtype /Image /Width ${page.largeur} /Height ${page.hauteur} /ColorSpace $couleurs " +
                "/BitsPerComponent 8 /Filter /DCTDecode /Length ${page.jpeg.size} >>",
            page.jpeg,
        )
        val table = sortie.size()
        texte("xref\n0 ${places.size + 1}\n0000000000 65535 f \n")
        places.forEach { texte("%010d 00000 n \n".format(Locale.ROOT, it)) }
        texte("trailer\n<< /Size ${places.size + 1} /Root 1 0 R >>\nstartxref\n$table\n%%EOF\n")
        return sortie.toByteArray()
    }

    private fun nombre(valeur: Double) = "%.2f".format(Locale.ROOT, valeur)
}
