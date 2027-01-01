package io.github.auborddulit.scanface.page

import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Deflater

/**
 * Un PDF d'une page, faite d'une seule image JPEG, gardée telle quelle. Le fabricant de PDF d'Android
 * recomprimerait l'image sans perte : un papier pèserait dix fois plus lourd.
 *
 * Le texte reconnu s'y ajoute sans se voir, à la place exacte de chaque mot, pour pouvoir y chercher et le
 * copier. Comme Tesseract (Apache 2.0) et FairScan (GPL-3.0), avec la même police vide.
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

    /**
     * Le même PDF, avec les mots de [lue] en plus. [pdf] doit venir de [ecrire] : pour tout autre fichier, ou
     * s'il a déjà son texte, rend null. L'image reste la même, octet pour octet.
     */
    fun avecTexte(pdf: ByteArray, lue: PageLue): ByteArray? {
        val texte = pdf.toString(Charsets.ISO_8859_1) // un caractère par octet
        val image = IMAGE.find(texte) ?: return null
        val (largeur, hauteur, couleurs, taille) = image.destructured
        val debut = image.range.last + 1
        val fin = debut + taille.toInt()
        if (!texte.startsWith(DEBUT) || !texte.startsWith("\nendstream", fin) || "/Font" in texte.substring(0, image.range.first)) return null
        return ecrire(PageScannee(pdf.copyOfRange(debut, fin), largeur.toInt(), hauteur.toInt(), couleurs == "DeviceGray", trouvee = true), lue)
    }

    private val IMAGE = Regex("5 0 obj\n<< /Type /XObject /Subtype /Image /Width (\\d+) /Height (\\d+) /ColorSpace /(\\w+) /BitsPerComponent 8 /Filter /DCTDecode /Length (\\d+) >>\nstream\n")
    private const val DEBUT = "%PDF-1.4\n"

    fun ecrire(page: PageScannee, lue: PageLue? = null): ByteArray {
        val calque = lue?.let { texteInvisible(it, mesures(page.largeur, page.hauteur)) }?.takeIf { it.isNotEmpty() }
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

        texte("$DEBUT%")
        sortie.write(byteArrayOf(-30, -29, -49, -45)) // dit aux autres logiciels que le fichier n'est pas du simple texte
        texte("\n")
        objet("<< /Type /Catalog /Pages 2 0 R >>")
        objet("<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
        objet("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $l $h] /Resources << /XObject << /Im0 5 0 R >> ${if (calque != null) "/Font << /F1 7 0 R >> " else ""}>> " +
            "/Contents ${if (calque != null) "[4 0 R 6 0 R]" else "4 0 R"} >>")
        objet("<< /Length ${dessin.size} >>", dessin)
        objet(
            "<< /Type /XObject /Subtype /Image /Width ${page.largeur} /Height ${page.hauteur} /ColorSpace $couleurs " +
                "/BitsPerComponent 8 /Filter /DCTDecode /Length ${page.jpeg.size} >>",
            page.jpeg,
        )
        if (calque != null) {
            val comprime = comprimer(calque.toByteArray(Charsets.ISO_8859_1))
            objet("<< /Filter /FlateDecode /Length ${comprime.size} >>", comprime)
            objet("<< /Type /Font /Subtype /Type0 /BaseFont /GlyphLessFont /Encoding /Identity-H /DescendantFonts [8 0 R] /ToUnicode 12 0 R >>")
            objet(
                "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /GlyphLessFont /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> " +
                    "/FontDescriptor 9 0 R /DW 500 /CIDToGIDMap 11 0 R >>",
            )
            objet(
                "<< /Type /FontDescriptor /FontName /GlyphLessFont /Flags 5 /FontBBox [0 0 500 750] /ItalicAngle 0 /Ascent 750 /Descent 0 " +
                    "/CapHeight 750 /StemV 80 /FontFile2 10 0 R >>",
            )
            objet("<< /Length ${police.size} /Length1 ${police.size} >>", police)
            // Chaque lettre, quelle qu'elle soit, se dessine avec le seul dessin de la police : un vide.
            val dessins = comprimer(ByteArray(65536 * 2) { (it % 2).toByte() })
            objet("<< /Filter /FlateDecode /Length ${dessins.size} >>", dessins)
            objet("<< /Length ${LETTRES.length} >>", LETTRES.toByteArray(Charsets.ISO_8859_1))
        }
        val table = sortie.size()
        texte("xref\n0 ${places.size + 1}\n0000000000 65535 f \n")
        places.forEach { texte("%010d 00000 n \n".format(Locale.ROOT, it)) }
        texte("trailer\n<< /Size ${places.size + 1} /Root 1 0 R >>\nstartxref\n$table\n%%EOF\n")
        return sortie.toByteArray()
    }

    /** Chaque mot à sa place, étiré à sa largeur. « 3 Tr » : ni rempli, ni tracé. */
    private fun texteInvisible(lue: PageLue, feuille: Pair<Double, Double>): String = buildString {
        val (l, h) = feuille
        val x = l / lue.largeur
        val y = h / lue.hauteur
        for (mot in lue.mots) {
            val lettres = mot.texte.filter { it >= ' ' }
            val taille = mot.ligne.hauteur * y * 0.8
            if (lettres.isBlank() || taille <= 0 || mot.boite.largeur <= 0) continue
            val etirement = mot.boite.largeur * x / (lettres.length * taille / 2) * 100
            append("BT /F1 ${nombre(taille)} Tf ${nombre(etirement)} Tz 3 Tr ")
            append("${nombre(mot.boite.gauche * x)} ${nombre(h - mot.ligne.bas * y + taille * 0.2)} Td <")
            for (lettre in "$lettres ") append("%04X".format(Locale.ROOT, lettre.code))
            append("> Tj ET\n")
        }
    }

    private val police: ByteArray by lazy { PdfUnePage::class.java.getResourceAsStream("TesseractGlyphLessFont.ttf")!!.use { it.readBytes() } }

    private fun comprimer(octets: ByteArray): ByteArray {
        val deflater = Deflater()
        try {
            deflater.setInput(octets)
            deflater.finish()
            val sortie = ByteArrayOutputStream()
            val morceau = ByteArray(8192)
            while (!deflater.finished()) sortie.write(morceau, 0, deflater.deflate(morceau))
            return sortie.toByteArray()
        } finally {
            deflater.end()
        }
    }

    /** Dit aux lecteurs de PDF que les numéros des lettres sont ceux d'Unicode. */
    private const val LETTRES = "/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n" +
        "/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n/CMapName /Adobe-Identify-UCS def\n/CMapType 2 def\n" +
        "1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n1 beginbfrange\n<0000> <FFFF> <0000>\nendbfrange\n" +
        "endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend"

    private fun nombre(valeur: Double) = "%.2f".format(Locale.ROOT, valeur)
}
