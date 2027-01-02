package io.github.auborddulit.scanface

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Les icônes que le kit n'a pas, au même trait (24 × 24, trait de 1,8). */
object Icones {
    /** La feuille avec une flèche des maquettes : importer un PDF. */
    val Importer: ImageVector by lazy {
        trait("Importer", "M14 3.5H7A2 2 0 0 0 5 5.5V18.5A2 2 0 0 0 7 20.5H17A2 2 0 0 0 19 18.5V8.5Z", "M14 3.5V8.5H19M12 11v6M9.5 14.5 12 17l2.5-2.5")
    }
    val Dossier: ImageVector by lazy {
        trait("Dossier", "M3.5 7A2 2 0 0 1 5.5 5H9.5L11.5 7.5H18.5A2 2 0 0 1 20.5 9.5V17A2 2 0 0 1 18.5 19H5.5A2 2 0 0 1 3.5 17Z")
    }
    val Maison: ImageVector by lazy { trait("Maison", "M4 11.5 12 4.5l8 7V19a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 19Z") }
    val Eclair: ImageVector by lazy { trait("Eclair", "M13 3.5 6 13.5h5.5L10.5 20.5 18 10.5h-5.5Z") }
    val Appareil: ImageVector by lazy {
        trait(
            "Appareil", "M4.5 7.5H8L9.5 5h5L16 7.5h3.5A1.5 1.5 0 0 1 21 9v9a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18V9a1.5 1.5 0 0 1 1.5-1.5Z",
            "M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0Z",
        )
    }
    val Scanner: ImageVector by lazy {
        trait("Scanner", "M4 8V5.5A1.5 1.5 0 0 1 5.5 4H8M16 4h2.5A1.5 1.5 0 0 1 20 5.5V8M20 16v2.5a1.5 1.5 0 0 1-1.5 1.5H16M8 20H5.5A1.5 1.5 0 0 1 4 18.5V16M3 12h18")
    }
    val Fermer: ImageVector by lazy { trait("Fermer", "M6 6l12 12M18 6L6 18") }
    val Loupe: ImageVector by lazy { trait("Loupe", "M4.5 10.5a6 6 0 1 0 12 0a6 6 0 1 0-12 0Z", "M15 15l5 5M10.5 8v5M8 10.5h5") }
    val Envoyer: ImageVector by lazy { trait("Envoyer", "M12 19V5M6 11l6-6 6 6") }

    private fun trait(nom: String, vararg chemins: String) = ImageVector.Builder(nom, 24.dp, 24.dp, 24f, 24f).apply {
        chemins.forEach {
            addPath(
                addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}
