package io.github.auborddulit.scanface.page

import org.fairscan.imageprocessing.enhanceColorImage
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Blanchit le fond d'une page en couleurs, sans toucher à ses couleurs. FairScan n'enlève les ombres que
 * d'une page grise ; ici, la lumière qui tombe sur le papier est retrouvée point par point, puis effacée.
 *
 * Le papier est ce qui rejoint sans bord net les endroits les plus clairs, dans une teinte proche : une ombre a un
 * bord flou, un logo, un tableau ou une photo ont un bord net et gardent leur couleur. Un papier jaune reste jaune.
 */
internal object Blanchir {
    private const val COTE = 500.0 // la lumière se cherche sur une petite image
    private const val ENCRE = 13.0 // plus large qu'un trait de lettre sur cette petite image
    private const val TEINTE_PROCHE = 25.0 // près d'une lampe, le même papier est plus jaune que près de la fenêtre
    private const val BORD_NET = 0.055 // plus qu'une ombre, moins que le gris pâle d'un tableau

    /** Ce que la lumière fait à du papier blanc : elle le bleuit ou le jaunit, sans le rosir ni le verdir. Au-delà, le papier a sa propre couleur. */
    private const val ROSE_OU_VERT = 8.0
    private val BLEU_A_JAUNE = -22.0..18.0

    private const val ASSEZ_DE_PAPIER = 0.15

    /** Rend une nouvelle image. Si presque rien ne ressemble à du papier, c'est le nettoyage de FairScan. */
    fun page(bgr: Mat): Mat {
        val lumiere = lumiere(bgr) ?: return enhanceColorImage(bgr)
        val grande = Mat()
        Imgproc.resize(lumiere.fond, grande, bgr.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        // Un peu plus que 255 : le grain du papier disparaît aussi.
        return Mat().also {
            Core.divide(bgr, grande, it, if (lumiere.blanc) 264.0 else 250.0)
            grande.release()
            lumiere.fond.release()
        }
    }

    private class Lumiere(val fond: Mat, val blanc: Boolean)

    private fun lumiere(bgr: Mat): Lumiere? {
        val mats = mutableListOf<Mat>()
        fun mat() = Mat().also { mats += it }
        try {
            // Une petite image, sans son encre.
            val part = COTE / max(bgr.width(), bgr.height())
            val petite = mat()
            Imgproc.resize(bgr, petite, Size(max(1.0, bgr.width() * part), max(1.0, bgr.height() * part)), 0.0, 0.0, Imgproc.INTER_AREA)
            Imgproc.morphologyEx(petite, petite, Imgproc.MORPH_CLOSE, carre(ENCRE).also { mats += it })
            Imgproc.medianBlur(petite, petite, 9)
            petite.convertTo(petite, CvType.CV_32F)
            Core.add(petite, Scalar.all(1.0), petite)
            val n = petite.width() * petite.height()

            // La clarté de chaque point, et sa teinte : une ombre change l'une sans l'autre.
            val couleurs = FloatArray(n * 3).also { petite.get(0, 0, it) }
            val clarte = FloatArray(n) { maxOf(couleurs[it * 3], couleurs[it * 3 + 1], couleurs[it * 3 + 2]) }
            val teinte = mat().also { it.create(petite.size(), CvType.CV_32FC3) }
            teinte.put(0, 0, FloatArray(n * 3) { couleurs[it] / clarte[it / 3] })
            Imgproc.cvtColor(teinte, teinte, Imgproc.COLOR_BGR2Lab)
            val lab = FloatArray(n * 3).also { teinte.get(0, 0, it) }

            val triee = clarte.sortedArray()
            val reference = triee[n * 90 / 100]
            val clairs = (0 until n).filter { clarte[it] >= triee[n * 85 / 100] }
            val a = mediane(clairs) { lab[it * 3 + 1] }
            val b = mediane(clairs) { lab[it * 3 + 2] }

            val pente = pente(petite, clarte) { mat() }
            val candidats = mat().also { it.create(petite.size(), CvType.CV_8U) }
            candidats.put(0, 0, ByteArray(n) {
                val teinteProche = hypot(lab[it * 3 + 1] - a, lab[it * 3 + 2] - b) < TEINTE_PROCHE
                if (teinteProche && clarte[it] > reference * 0.35 && pente[it] < BORD_NET) 1 else 0
            })
            val papier = papier(candidats, clarte, reference) { mat() }
            if (papier.count { it > 0 } < n * ASSEZ_DE_PAPIER) return null

            val surPapier = (0 until n).filter { papier[it] > 0 }
            val blanc = abs(mediane(surPapier) { lab[it * 3 + 1] }) < ROSE_OU_VERT && mediane(surPapier) { lab[it * 3 + 2] } in BLEU_A_JAUNE
            return Lumiere(etendre(petite, papier, blanc) { mat() }, blanc)
        } finally {
            mats.forEach { it.release() }
        }
    }

    private fun carre(cote: Double) = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(cote, cote))

    private inline fun mediane(points: List<Int>, valeur: (Int) -> Float): Double = points.map { valeur(it) }.sorted()[points.size / 2].toDouble()

    /** De combien la couleur change autour de chaque point, en part de sa clarté. */
    private fun pente(petite: Mat, clarte: FloatArray, mat: () -> Mat): FloatArray {
        val trois = carre(3.0)
        val haut = mat()
        val bas = mat()
        Imgproc.dilate(petite, haut, trois)
        Imgproc.erode(petite, bas, trois)
        trois.release()
        Core.subtract(haut, bas, haut)
        val ecarts = FloatArray(clarte.size * 3).also { haut.get(0, 0, it) }
        return FloatArray(clarte.size) { maxOf(ecarts[it * 3], ecarts[it * 3 + 1], ecarts[it * 3 + 2]) / clarte[it] }
    }

    /** 1 pour le papier : les morceaux de [candidats] qui contiennent assez de points clairs. */
    private fun papier(candidats: Mat, clarte: FloatArray, reference: Float, mat: () -> Mat): FloatArray {
        val morceaux = mat()
        val nombre = Imgproc.connectedComponents(candidats, morceaux, 4, CvType.CV_32S)
        val numero = IntArray(clarte.size).also { morceaux.get(0, 0, it) }
        val points = IntArray(nombre)
        val clairs = IntArray(nombre)
        for (i in numero.indices) {
            points[numero[i]]++
            if (clarte[i] > reference * 0.9) clairs[numero[i]]++
        }
        clairs[0] = 0 // le reste de la page
        val plus = clairs.max()
        val garde = BooleanArray(nombre) { clairs[it] > 0 && clairs[it] >= plus * 0.02 && clairs[it] >= points[it] * 0.05 }
        return FloatArray(clarte.size) { if (garde[numero[it]]) 1f else 0f }
    }

    /** La couleur du papier partout, même sous un logo : de la moyenne de la page jusqu'au plus près de chaque point. */
    private fun etendre(petite: Mat, papier: FloatArray, blanc: Boolean, mat: () -> Mat): Mat {
        val masque = mat().also { it.create(petite.size(), CvType.CV_32F); it.put(0, 0, papier) }
        val masque3 = mat()
        Core.merge(listOf(masque, masque, masque), masque3)
        val visible = mat()
        Core.multiply(petite, masque3, visible)
        val n = papier.size
        val moyenne = Core.sumElems(visible).`val`.let { s -> FloatArray(3) { (s[it] / papier.sum()).toFloat() } }
        val fond = FloatArray(n * 3) { moyenne[it % 3] }
        val flou = mat()
        val poids = mat()
        for (rayon in doubleArrayOf(40.0, 12.0, 3.0)) {
            Imgproc.GaussianBlur(visible, flou, Size(), rayon)
            Imgproc.GaussianBlur(masque, poids, Size(), rayon)
            val f = FloatArray(n * 3).also { flou.get(0, 0, it) }
            val p = FloatArray(n).also { poids.get(0, 0, it) }
            for (i in fond.indices) {
                val pres = p[i / 3]
                if (pres < 1e-4f) continue
                val part = (pres * 3).coerceAtMost(1f)
                fond[i] = f[i] / pres * part + fond[i] * (1 - part)
            }
        }
        // Sur un papier de couleur, seule la clarté est corrigée.
        if (!blanc) for (i in 0 until n) fond.fill(maxOf(fond[i * 3], fond[i * 3 + 1], fond[i * 3 + 2]), i * 3, i * 3 + 3)
        for (i in fond.indices) fond[i] = fond[i].coerceIn(20f, 255f)
        val rendu = mat().also { it.create(petite.size(), CvType.CV_32FC3); it.put(0, 0, fond) }
        return Mat().also { rendu.convertTo(it, CvType.CV_8U) }
    }
}
