package io.github.auborddulit.scanface.photo

import android.content.Context
import android.graphics.Bitmap
import io.github.auborddulit.scanface.page.Masque
import io.github.auborddulit.scanface.page.PdfUnePage
import io.github.auborddulit.scanface.page.Redresser
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.scaledTo
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import org.tensorflow.lite.Interpreter

/** Un papier photographié, devenu un PDF. [pageTrouvee] : faux si la photo est gardée entière. */
class Scan(val pdf: ByteArray, val pageTrouvee: Boolean)

/** Trouve la page dans une image, et en fait un PDF. Tout se passe sur le téléphone. */
interface Numeriseur {
    /** Le contour de la page, à l'endroit, en parts de l'image. Assez rapide pour suivre l'image en direct. */
    fun contour(image: Bitmap, rotation: Int): Quad?

    /** Lève une exception si la photo ne peut pas être traitée. */
    fun scanner(photo: Photo): Scan
}

/** Le modèle de FairScan trouve la page, OpenCV la redresse (module « page »). */
class NumeriseurAndroid(private val contexte: Context) : Numeriseur {
    private val modele: Interpreter by lazy {
        if (!OpenCVLoader.initLocal()) throw IOException("OpenCV absent")
        val donnees = contexte.assets.openFd(MODELE).use { fichier ->
            fichier.createInputStream().channel.use { it.map(FileChannel.MapMode.READ_ONLY, fichier.startOffset, fichier.declaredLength) }
        }
        Interpreter(donnees, Interpreter.Options().apply { numThreads = 2 })
    }

    override fun contour(image: Bitmap, rotation: Int): Quad? {
        val masque = masque(image)
        return Redresser.contour(masque, ImageSize(image.width, image.height))
            ?.scaledTo(masque.width, masque.height, 1, 1)
            ?.rotate90(rotation / 90, ImageSize(1, 1))
    }

    override fun scanner(photo: Photo): Scan {
        val masque = masque(photo.image)
        val rgba = Mat()
        val bgr = Mat()
        try {
            Utils.bitmapToMat(photo.image, rgba)
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            rgba.release()
            val page = Redresser.page(bgr, masque, photo.rotation, photo.optique)
            return Scan(PdfUnePage.ecrire(page), page.trouvee)
        } finally {
            rgba.release()
            bgr.release()
        }
    }

    /** Un seul calcul à la fois : l'image en direct et la photo peuvent se croiser. */
    @Synchronized
    private fun masque(image: Bitmap): Masque {
        val (_, hauteur, largeur, _) = modele.getInputTensor(0).shape()
        val petite = Bitmap.createScaledBitmap(image, largeur, hauteur, true)
        val points = IntArray(largeur * hauteur)
        petite.getPixels(points, 0, largeur, 0, 0, largeur, hauteur)
        val entree = ByteBuffer.allocateDirect(4 * 3 * points.size).order(ByteOrder.nativeOrder())
        for (p in points) {
            // Les moyennes et les écarts avec lesquels le modèle a été entraîné.
            entree.putFloat(((p shr 16 and 255) - 123.675f) / 58.395f)
            entree.putFloat(((p shr 8 and 255) - 116.28f) / 57.12f)
            entree.putFloat(((p and 255) - 103.53f) / 57.375f)
        }
        entree.rewind()
        val (_, h, l, _) = modele.getOutputTensor(0).shape()
        val sortie = ByteBuffer.allocateDirect(4 * h * l).order(ByteOrder.nativeOrder())
        modele.run(entree, sortie)
        sortie.rewind()
        return Masque(FloatArray(h * l).also { sortie.asFloatBuffer().get(it) }, l, h)
    }

    private companion object {
        const val MODELE = "fairscan-segmentation-model.tflite"
    }
}
