package io.github.auborddulit.scanface

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.scanface.papiers.Papier

/**
 * La première page du papier en grand, pour juger sa qualité avant de l'envoyer. Sombre comme l'écran de la
 * photo, et posée par-dessus « Vérifier » : ce qui y est tapé ne bouge pas. [onAutre] : reprendre la photo.
 */
@Composable
fun EcranApercu(atelier: Atelier, papier: Papier, onAutre: (() -> Unit)?, onFermer: () -> Unit) {
    Dialog(onFermer, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        IconesClaires()
        KitTheme(ModeTheme.SOMBRE, atelier.reglages.accent) {
            val c = Kit.couleurs
            var finie by remember { mutableStateOf(false) }
            val image by produceState<Bitmap?>(null, papier.id) { value = atelier.enGrand(papier.id); finie = true }
            Column(Modifier.fillMaxSize().background(c.fond).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val page = image
                    if (page != null) Page(page) else if (finie) Aide(stringResource(R.string.apercu_rate), Modifier.padding(24.dp))
                    BoutonPhoto(Icones.Fermer, stringResource(R.string.apercu_fermer), onFermer, Modifier.align(Alignment.TopStart).padding(16.dp))
                }
                if (image != null) {
                    Text(
                        stringResource(R.string.apercu_aide), Modifier.padding(horizontal = 24.dp).padding(top = 16.dp),
                        style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire, textAlign = TextAlign.Center,
                    )
                }
                if (onAutre != null) {
                    TextButton(
                        onAutre, Modifier.padding(horizontal = 16.dp).padding(top = 12.dp).heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.textButtonColors(containerColor = c.carte, contentColor = c.accent),
                    ) {
                        Text(
                            stringResource(if (papier.photo) R.string.photo_reprendre else R.string.autre_pdf),
                            Modifier.padding(horizontal = 32.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                        )
                    }
                }
                Box(Modifier.padding(bottom = 16.dp))
            }
        }
    }
}

/** La page, qui s'agrandit avec deux doigts ou deux petits coups, et se déplace sans sortir de l'écran. */
@Composable
private fun Page(image: Bitmap) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val cadre = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        var zoom by remember { mutableFloatStateOf(1f) }
        var place by remember { mutableStateOf(Offset.Zero) }

        /** [point] : où étaient les doigts, compté depuis le milieu de l'écran ; [glisse] : de combien ils ont bougé. */
        fun changer(nouveau: Float, point: Offset = Offset.Zero, glisse: Offset = Offset.Zero) {
            val suivant = nouveau.coerceIn(1f, ZOOM_MAX)
            val echelle = minOf(cadre.width / image.width, cadre.height / image.height) * suivant
            val bordX = ((image.width * echelle - cadre.width) / 2).coerceAtLeast(0f)
            val bordY = ((image.height * echelle - cadre.height) / 2).coerceAtLeast(0f)
            val voulu = point + glisse - (point - place) * (suivant / zoom)
            place = Offset(voulu.x.coerceIn(-bordX, bordX), voulu.y.coerceIn(-bordY, bordY))
            zoom = suivant
        }

        val agrandir = stringResource(R.string.apercu_agrandir)
        val reduire = stringResource(R.string.apercu_reduire)
        val milieu = Offset(cadre.width / 2, cadre.height / 2)
        Image(
            image.asImageBitmap(), contentDescription = stringResource(R.string.apercu),
            Modifier.fillMaxSize()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(agrandir) { changer(zoom * 2); true },
                        CustomAccessibilityAction(reduire) { changer(zoom / 2); true },
                    )
                }
                .pointerInput(image, cadre) { detectTransformGestures { centre, glisse, facteur, _ -> changer(zoom * facteur, centre - milieu, glisse) } }
                .pointerInput(image, cadre) { detectTapGestures(onDoubleTap = { changer(if (zoom > 1f) 1f else ZOOM_DOUBLE, it - milieu) }) }
                .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = place.x; translationY = place.y },
            contentScale = ContentScale.Fit,
        )
    }
}

/** L'heure et la batterie en clair, sur ce fond noir. */
@Composable
private fun IconesClaires() {
    val vue = LocalView.current
    SideEffect {
        (vue.parent as? DialogWindowProvider)?.window?.let {
            WindowCompat.getInsetsController(it, vue).apply { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false }
        }
    }
}

private const val ZOOM_MAX = 6f
private const val ZOOM_DOUBLE = 2.5f
