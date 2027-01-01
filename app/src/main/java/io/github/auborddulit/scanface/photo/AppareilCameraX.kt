package io.github.auborddulit.scanface.photo

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import org.fairscan.imageprocessing.CameraIntrinsics
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.QuadStabilizer
import org.fairscan.imageprocessing.scaledTo

/**
 * L'appareil photo du téléphone, par CameraX. Les choix (format 4:3, taille de la photo, distance de mise au
 * point) viennent de FairScan. L'image en direct, l'analyse et la photo ont le même cadrage : ce qu'on voit
 * est ce qui est pris.
 */
class AppareilCameraX(private val numeriseur: Numeriseur) : AppareilPhoto {
    @Composable
    override fun Apercu(viseur: Viseur, modifier: Modifier) {
        val contexte = LocalContext.current
        val vie = LocalLifecycleOwner.current
        val vue = remember { PreviewView(contexte).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
        val branchement = remember { Branchement(viseur, vue) }

        LaunchedEffect(vie) {
            try {
                branchement.brancher(ProcessCameraProvider.awaitInstance(contexte), vie)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                viseur.enPanne = true // pas d'appareil photo au dos, ou il ne répond pas
            }
        }
        DisposableEffect(vie) { onDispose { branchement.debrancher(vie) } }
        AndroidView({ vue }, modifier)
    }

    private inner class Branchement(private val viseur: Viseur, private val vue: PreviewView) {
        private var fournisseur: ProcessCameraProvider? = null
        private var info: CameraInfo? = null
        private var objectif: CameraIntrinsics? = null

        /** La distance de mise au point, en dioptries : elle aide à reconnaître une feuille A4. */
        @Volatile private var dioptries: Float? = null
        private var distanceFiable = false

        fun brancher(fournisseur: ProcessCameraProvider, vie: LifecycleOwner) {
            this.fournisseur = fournisseur
            val quatreTiers = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
            val direct = Preview.Builder().setResolutionSelector(quatreTiers).build().apply { surfaceProvider = vue.surfaceProvider }
            val capture = capture()
            fournisseur.unbindAll()
            val appareil = fournisseur.bindToLifecycle(vie, CameraSelector.DEFAULT_BACK_CAMERA, direct, analyse(quatreTiers), capture)
            lireObjectif(appareil.cameraInfo)

            info = appareil.cameraInfo
            appareil.cameraInfo.torchState.observe(vie) { viseur.lumiere = it == TorchState.ON }
            appareil.cameraInfo.cameraState.observe(vie) { viseur.enPanne = it.error != null }
            viseur.aUneLumiere = appareil.cameraInfo.hasFlashUnit()
            viseur.eclairer = { appareil.cameraControl.enableTorch(it) }
            viseur.prendre = {
                viseur.figee = vue.bitmap
                prendre(capture)
            }
            viseur.pret = true
        }

        fun debrancher(vie: LifecycleOwner) {
            viseur.pret = false
            viseur.contour = null
            info?.torchState?.removeObservers(vie)
            info?.cameraState?.removeObservers(vie)
            fournisseur?.unbindAll()
        }

        private fun analyse(format: ResolutionSelector): ImageAnalysis {
            val stable = QuadStabilizer()
            return ImageAnalysis.Builder().setResolutionSelector(format)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build().apply {
                    setAnalyzer(Dispatchers.Default.limitedParallelism(1).asExecutor()) { image ->
                        val contour = try {
                            image.use { if (viseur.figee == null) numeriseur.contour(it.toBitmap(), it.imageInfo.rotationDegrees) else null }
                        } catch (_: Exception) {
                            null
                        } catch (_: LinkageError) {
                            null // Téléphone sans la bonne version des bibliothèques : la photo reste possible, sans contour.
                        }
                        // Le contour ne s'affiche que s'il tient en place : FairScan compte en points du masque, large de 256.
                        viseur.contour = stable.update(contour?.scaledTo(1, 1, MASQUE, MASQUE))?.scaledTo(MASQUE, MASQUE, 1, 1)
                    }
                }
        }

        @OptIn(ExperimentalCamera2Interop::class)
        private fun capture(): ImageCapture {
            val taille = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(Size(4400, 3300), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .build()
            val constructeur = ImageCapture.Builder().setResolutionSelector(taille).setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            Camera2Interop.Extender(constructeur).setSessionCaptureCallback(object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                    result.get(CaptureResult.LENS_FOCUS_DISTANCE)?.let { dioptries = it }
                }
            })
            return constructeur.build()
        }

        private suspend fun prendre(capture: ImageCapture): Photo? = suspendCancellableCoroutine { suite ->
            capture.takePicture(Dispatchers.IO.asExecutor(), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val photo = try {
                        image.use { Photo(it.toBitmap(), it.imageInfo.rotationDegrees, optique()) }
                    } catch (_: Exception) {
                        null
                    } catch (_: OutOfMemoryError) {
                        null
                    }
                    suite.resume(photo)
                }

                override fun onError(exception: ImageCaptureException) = suite.resume(null)
            })
        }

        private fun optique(): OpticalMeasures? = objectif?.let { o ->
            OpticalMeasures(o, dioptries?.takeIf { distanceFiable && it > 0f }?.let { 1000 / it })
        }

        @OptIn(ExperimentalCamera2Interop::class)
        private fun lireObjectif(info: CameraInfo) {
            val details = Camera2CameraInfo.from(info)
            val focales = details.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val capteur = details.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            objectif = if (focales?.size == 1 && capteur != null) CameraIntrinsics(focales[0], maxOf(capteur.width, capteur.height)) else null
            distanceFiable = details.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION) in setOf(
                CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED,
                CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_APPROXIMATE,
            )
        }
    }

    private companion object {
        const val MASQUE = 256
    }
}
