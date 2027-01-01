package io.github.auborddulit.scanface.photo

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.Quad

/** Une photo telle que l'appareil la donne : à tourner de [rotation] degrés pour être à l'endroit. */
class Photo(val image: Bitmap, val rotation: Int, val optique: OpticalMeasures? = null)

/** Ce que l'écran et l'appareil photo se disent. */
class Viseur {
    /** L'appareil photo est prêt à prendre une photo. */
    var pret by mutableStateOf(false)

    /** L'appareil photo ne répond pas, par exemple parce qu'une autre app l'emploie. */
    var enPanne by mutableStateOf(false)

    /** Le contour de la page, à l'endroit, en parts de l'image (de 0 à 1). Null si aucune page n'est trouvée. */
    var contour by mutableStateOf<Quad?>(null)

    /** Ce téléphone a une lumière. */
    var aUneLumiere by mutableStateOf(false)
    var lumiere by mutableStateOf(false)
    var eclairer: (Boolean) -> Unit = {}

    /** L'image affichée au moment de l'appui, le temps que la page soit redressée. */
    var figee by mutableStateOf<Bitmap?>(null)

    /** Prend la photo. Null si elle a raté. */
    var prendre: suspend () -> Photo? = { null }
}

/** L'appareil photo. Les essais en emploient un faux : le vrai n'existe que sur un téléphone. */
interface AppareilPhoto {
    /** L'image en direct, en entier, dans la place donnée par [modifier]. */
    @Composable
    fun Apercu(viseur: Viseur, modifier: Modifier)
}
