package io.github.auborddulit.scanface.page

import java.io.File
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Le vrai traitement d'image, sur une photo dessinée : une page claire, de travers, sur une table brune. */
class RedresserTest {
    init { nu.pattern.OpenCV.loadLocally() }

    private val coins = arrayOf(Point(260.0, 180.0), Point(1240.0, 260.0), Point(1180.0, 1660.0), Point(200.0, 1580.0))
    private val brun = Scalar(43.0, 50.0, 58.0)

    /** [tampon] : la couleur d'un carré dans le coin en haut à gauche de la page. */
    private fun photo(tampon: Scalar): Mat = Mat(2000, 1500, CvType.CV_8UC3, brun).also { m ->
        Imgproc.fillConvexPoly(m, MatOfPoint(*coins), Scalar(215.0, 222.0, 225.0))
        for (y in 500..1400 step 60) Imgproc.line(m, Point(360.0, y.toDouble()), Point(1060.0, y + 55.0), Scalar(40.0, 40.0, 40.0), 8)
        Imgproc.rectangle(m, Point(320.0, 250.0), Point(480.0, 410.0), tampon, -1)
    }

    private fun masque(formes: List<Array<Point>> = listOf(coins)): Masque {
        val grand = Mat(2000, 1500, CvType.CV_8UC1, Scalar(0.0))
        formes.forEach { Imgproc.fillPoly(grand, listOf(MatOfPoint(*it)), Scalar(255.0)) }
        val petit = Mat()
        Imgproc.resize(grand, petit, Size(256.0, 256.0), 0.0, 0.0, Imgproc.INTER_AREA)
        val octets = ByteArray(256 * 256).also { petit.get(0, 0, it) }
        return Masque(FloatArray(octets.size) { (octets[it].toInt() and 255) / 255f }, 256, 256)
    }

    private val noir = Scalar(30.0, 30.0, 30.0)
    private val rouge = Scalar(40.0, 40.0, 200.0)

    @Test fun `la page est redressee, sans la table autour`() {
        val page = Redresser.page(photo(noir), masque(), rotation = 0)
        assertTrue(page.trouvee)
        assertEquals(1400.0 / 980, page.hauteur.toDouble() / page.largeur, 0.06)
        val image = decodeJpegOrPng(page.jpeg)
        assertEquals(page.largeur, image.width())
        // Les bords sont du papier devenu blanc, plus du tout la table.
        for ((x, y) in listOf(20 to page.hauteur / 2, page.largeur - 20 to page.hauteur / 2, page.largeur / 2 to 20, page.largeur / 2 to page.hauteur - 20)) {
            assertTrue("en $x, $y", image.get(y, x).all { it > 225 })
        }
    }

    @Test fun `un papier sans couleur est gris, un tampon rouge reste rouge`() {
        assertTrue(Redresser.page(photo(noir), masque(), 0).grise)
        val page = Redresser.page(photo(rouge), masque(), 0)
        assertFalse(page.grise)
        val (bleu, _, r) = decodeJpegOrPng(page.jpeg).get(page.hauteur / 10, page.largeur / 7).toList()
        assertTrue("rouge $r, bleu $bleu", r - bleu > 80)
    }

    @Test fun `la page est remise a l'endroit`() {
        val droite = Redresser.page(photo(noir), masque(), 0)
        val tournee = Redresser.page(photo(noir), masque(), 90)
        assertEquals(droite.largeur, tournee.hauteur)
        assertEquals(droite.hauteur, tournee.largeur)
        // Le carré noir, en haut à gauche, passe en haut à droite.
        val image = decodeJpegOrPng(tournee.jpeg)
        assertTrue(image.get(tournee.hauteur / 7, tournee.largeur * 9 / 10)[0] < 100)
        assertTrue(image.get(tournee.hauteur / 7, tournee.largeur / 10)[0] > 200)
    }

    @Test fun `sans page reconnue, la photo est gardee entiere`() {
        for (m in listOf(null, masque(emptyList()))) {
            val page = Redresser.page(photo(rouge), m, 90)
            assertFalse(page.trouvee)
            assertEquals(2000 to 1500, page.largeur to page.hauteur)
            val coin = decodeJpegOrPng(page.jpeg).get(10, 10)
            assertEquals(58.0, coin[2], 12.0)
        }
    }

    @Test fun `une grande photo est reduite`() {
        val grande = Mat(4000, 3000, CvType.CV_8UC3, brun)
        val page = Redresser.page(grande, null, 0)
        assertTrue(page.largeur * page.hauteur <= 4_000_000)
        assertEquals(4.0 / 3, page.hauteur.toDouble() / page.largeur, 0.01)
    }

    @Test fun `le contour n'est donne que pour une vraie page`() {
        val photo = ImageSize(1500, 2000)
        assertNotNull(Redresser.contour(masque(), photo))
        assertNull(Redresser.contour(masque(emptyList()), photo))
    }

    @Test fun `le PDF contient l'image telle quelle, et sa table est juste`() {
        for ((tampon, couleurs) in listOf(noir to "/DeviceGray", rouge to "/DeviceRGB")) {
            val page = Redresser.page(photo(tampon), masque(), 0)
            val pdf = PdfUnePage.ecrire(page)
            System.getenv("DOSSIER_PDF")?.let { File(it, "scanface-essai${couleurs.substring(7)}.pdf").writeBytes(pdf) }
            val texte = pdf.toString(Charsets.ISO_8859_1)
            assertTrue(texte.startsWith("%PDF-1.4"))
            assertTrue(couleurs in texte)
            assertTrue(page.jpeg.toString(Charsets.ISO_8859_1) in texte)
            val table = Regex("startxref\n(\\d+)\n%%EOF").find(texte)!!.groupValues[1].toInt()
            assertTrue(texte.startsWith("xref\n0 6\n", table))
            val places = Regex("(\\d{10}) 00000 n ").findAll(texte, table).map { it.groupValues[1].toInt() }.toList()
            assertEquals(5, places.size)
            places.forEachIndexed { i, place -> assertTrue(texte.startsWith("${i + 1} 0 obj\n", place)) }
        }
    }

    @Test fun `le texte s'ajoute au PDF sans toucher a l'image`() {
        val page = Redresser.page(photo(noir), masque(), 0)
        val sans = PdfUnePage.ecrire(page)
        val place = Boite(100, 50, 300, 90)
        val lue = PageLue(listOf(Mot("Élec€", Boite(100, 50, 200, 90), place, 95f), Mot("🙂)", Boite(210, 50, 300, 90), place, 95f)), page.largeur, page.hauteur)
        val avec = PdfUnePage.avecTexte(sans, lue)!!
        System.getenv("DOSSIER_PDF")?.let { File(it, "scanface-essai-texte.pdf").writeBytes(avec) }
        val texte = avec.toString(Charsets.ISO_8859_1)
        assertTrue(page.jpeg.toString(Charsets.ISO_8859_1) in texte)
        val places = Regex("(\\d{10}) 00000 n ").findAll(texte, Regex("startxref\n(\\d+)\n%%EOF").find(texte)!!.groupValues[1].toInt()).map { it.groupValues[1].toInt() }.toList()
        assertEquals(12, places.size)
        places.forEachIndexed { i, debut -> assertTrue(texte.startsWith("${i + 1} 0 obj\n", debut)) }
        // Une deuxième fois, un PDF venu d'ailleurs, ou abîmé : on n'y touche pas.
        assertNull(PdfUnePage.avecTexte(avec, lue))
        assertNull(PdfUnePage.avecTexte("%PDF-1.4\nautre chose".toByteArray(), lue))
        assertNull(PdfUnePage.avecTexte(sans.copyOf(sans.size / 2), lue))
        assertArrayEquals(sans, PdfUnePage.avecTexte(sans, PageLue(emptyList(), 10, 10)))
    }

    @Test fun `la page tient dans une feuille A4`() {
        val (a4, haut) = PdfUnePage.mesures(2100, 2970)
        assertEquals(595.28, a4, 0.1)
        assertEquals(841.89, haut, 0.1)
        val (l, h) = PdfUnePage.mesures(300, 3000) // un ticket de caisse
        assertEquals(841.89, h, 0.01)
        assertEquals(84.19, l, 0.01)
        val (couchee, _) = PdfUnePage.mesures(2000, 1000)
        assertEquals(841.89, couchee, 0.01)
    }
}
