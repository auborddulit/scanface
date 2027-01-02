package io.github.auborddulit.scanface.page

import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Mask
import org.fairscan.imageprocessing.Mode
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.autoColorMode
import org.fairscan.imageprocessing.detectDocumentQuad
import org.fairscan.imageprocessing.encodeJpeg
import org.fairscan.imageprocessing.enhanceCapturedImage
import org.fairscan.imageprocessing.extractDocument
import org.fairscan.imageprocessing.resizeForMaxPixels
import org.fairscan.imageprocessing.rotate
import org.fairscan.imageprocessing.scaledTo
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/** Ce que le modèle pense de chaque point de l'image réduite : 1 dans la page, 0 en dehors. */
class Masque(private val valeurs: FloatArray, override val width: Int, override val height: Int) : Mask {
    override fun toMat(): Mat = Mat(height, width, CvType.CV_8UC1).also { m ->
        m.put(0, 0, ByteArray(valeurs.size) { if (valeurs[it] >= SEUIL) BLANC else 0 })
    }

    private companion object {
        const val SEUIL = 0.5f
        const val BLANC = 255.toByte()
    }
}

/** Une page prête à devenir un PDF. [trouvee] : faux si aucune page n'a été reconnue ; l'image est alors la photo entière. */
class PageScannee(val jpeg: ByteArray, val largeur: Int, val hauteur: Int, val grise: Boolean, val trouvee: Boolean)

object Redresser {
    /** Assez fin pour relire les petits caractères d'un ticket : environ 200 points par pouce sur une page A4. */
    private const val POINTS = 4_000_000L
    private const val QUALITE = 80

    /** Le contour de la page, dans les mesures du [masque]. Null s'il n'y en a pas un net, à quatre coins. */
    fun contour(masque: Mask, photo: ImageSize): Quad? =
        // « IMPORT » : sans contour net, FairScan ne se rabat pas sur un rectangle approximatif, qui pourrait couper le papier.
        detectDocumentQuad(masque, photo, Mode.IMPORT)?.takeIf { it.isConvex() }

    /**
     * Redresse et nettoie la page de la photo [bgr], puis la tourne de [rotation] degrés. En couleurs si le
     * papier en a, sinon en gris. Sans page reconnue, la photo est gardée entière, telle quelle.
     */
    fun page(bgr: Mat, masque: Mask?, rotation: Int, optique: OpticalMeasures? = null): PageScannee {
        val petit = masque?.let { contour(it, ImageSize(bgr.width(), bgr.height())) }
        val page = if (masque == null || petit == null) {
            val reduite = resizeForMaxPixels(bgr, POINTS.toDouble())
            rotate(reduite, rotation).also { reduite.release() }
        } else {
            val contour = petit.scaledTo(masque.width, masque.height, bgr.width(), bgr.height())
            val couleurs = autoColorMode(bgr, masque, contour)
            val page = extractDocument(
                bgr, contour, rotation, POINTS,
                { if (couleurs == ColorMode.COLOR) Blanchir.page(it) else enhanceCapturedImage(it, couleurs, couleurs, POINTS) },
                optique,
            )
            // FairScan rend une page grise sur trois couches identiques : une seule suffit, et pèse moins lourd.
            if (couleurs == ColorMode.GRAYSCALE) Imgproc.cvtColor(page, page, Imgproc.COLOR_BGR2GRAY)
            page
        }
        try {
            return PageScannee(encodeJpeg(page, QUALITE), page.width(), page.height(), page.channels() == 1, petit != null)
        } finally {
            page.release()
        }
    }
}
