package io.github.auborddulit.scanface.page

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Des pages dessinées, sous une lumière inégale. Les couleurs sont dans l'ordre d'OpenCV : bleu, vert, rouge. */
class BlanchirTest {
    init { nu.pattern.OpenCV.loadLocally() }

    private val blanc = Scalar(255.0, 255.0, 255.0)
    private val logo = Rect(100, 100, 220, 160)
    private val tableau = Rect(100, 700, 800, 80)

    /** [papier] avec un logo vert, un bandeau gris pâle et des lignes d'encre. */
    private fun page(papier: Scalar) = Mat(1400, 1000, CvType.CV_8UC3, papier).also { m ->
        Imgproc.rectangle(m, logo, Scalar(80.0, 160.0, 20.0), -1)
        Imgproc.rectangle(m, tableau, Scalar(222.0, 222.0, 222.0), -1)
        for (y in 350..650 step 40) Imgproc.line(m, Point(100.0, y.toDouble()), Point(800.0, y.toDouble()), Scalar(30.0, 30.0, 30.0), 4)
    }

    /** La lumière baisse de gauche à droite, prend la couleur [lampe], et une ombre au bord flou couvre le bas à droite. */
    private fun eclairer(page: Mat, lampe: Scalar = Scalar(0.9, 0.97, 1.0)): Mat {
        val lumiere = Mat(page.size(), CvType.CV_32FC3, Scalar(1.0, 1.0, 1.0))
        Imgproc.rectangle(lumiere, Rect(500, 950, 500, 450), Scalar(0.6, 0.6, 0.6), -1)
        Imgproc.GaussianBlur(lumiere, lumiere, Size(), 25.0)
        for (x in 0 until page.width()) lumiere.col(x).let { Core.multiply(it, Scalar(0.95 - 0.3 * x / page.width(), 0.95 - 0.3 * x / page.width(), 0.95 - 0.3 * x / page.width()), it) }
        Core.multiply(lumiere, lampe, lumiere)
        return Mat().also { page.convertTo(it, CvType.CV_32FC3); Core.multiply(it, lumiere, it); it.convertTo(it, CvType.CV_8U) }
    }

    private fun Mat.en(x: Int, y: Int): List<Double> = Core.mean(submat(Rect(x - 5, y - 5, 10, 10))).`val`.take(3)

    /** Des endroits vides : près des bords, au milieu, dans l'ombre. */
    private val vides = listOf(30 to 30, 970 to 30, 30 to 1370, 600 to 870, 850 to 1250, 700 to 1100)

    @Test fun `le fond devient blanc partout, meme dans l'ombre`() {
        // Une lampe jaune, la lumière bleutée d'une fenêtre.
        for (lampe in listOf(Scalar(0.85, 0.97, 1.0), Scalar(1.0, 0.94, 0.9))) {
            val rendu = Blanchir.page(eclairer(page(blanc), lampe))
            for ((x, y) in vides) assertTrue("en $x, $y : ${rendu.en(x, y)}", rendu.en(x, y).all { it > 250 })
        }
    }

    @Test fun `l'encre, le logo et le bandeau pale restent`() {
        val rendu = Blanchir.page(eclairer(page(blanc)))
        assertTrue("encre", rendu.get(350, 400).all { it < 60 })
        val (b, v, r) = rendu.en(210, 180)
        assertTrue("logo $b $v $r", v > 140 && v - r > 100 && v - b > 50)
        assertTrue("bandeau ${rendu.en(500, 740)}", rendu.en(500, 740).all { it in 205.0..245.0 })
    }

    @Test fun `un papier jaune ou rose garde sa couleur, sans ses ombres`() {
        for (papier in listOf(Scalar(138.0, 229.0, 246.0), Scalar(205.0, 195.0, 247.0))) {
            val rendu = Blanchir.page(eclairer(page(papier), Scalar(1.0, 1.0, 1.0)))
            for ((x, y) in vides) {
                rendu.en(x, y).forEachIndexed { i, couleur -> assertEquals("en $x, $y", papier.`val`[i] * 250 / maxOf(papier.`val`[1], papier.`val`[2]), couleur, 12.0) }
            }
        }
    }

    @Test fun `sans papier reconnu, rien ne casse`() {
        val bruit = Mat(300, 200, CvType.CV_8UC3).also { Core.setRNGSeed(1); Core.randu(it, 0.0, 255.0) }
        for (image in listOf(bruit, Mat(40, 900, CvType.CV_8UC3, Scalar(0.0, 0.0, 0.0)), Mat(3, 2, CvType.CV_8UC3, blanc))) {
            assertEquals(image.size(), Blanchir.page(image).size())
        }
    }

    @Test fun `une page blanche bien eclairee ne change pas`() {
        val page = page(blanc)
        val rendu = Blanchir.page(page)
        assertTrue(abs(rendu.en(210, 180)[1] - page.en(210, 180)[1]) < 10)
        assertTrue(rendu.en(600, 1200).all { it > 250 })
    }
}
