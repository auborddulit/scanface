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
