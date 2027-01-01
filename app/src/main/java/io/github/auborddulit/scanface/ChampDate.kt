package io.github.auborddulit.scanface

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.scanface.papiers.DateTapee

/**
 * Le champ de la date : on ne tape que des chiffres, les barres s'ajoutent toutes seules (« 12/01/2027 »).
 * En touchant le champ, toute la date est choisie : taper la remplace.
 * [alerte] : à vérifier, sans que ce soit une erreur ; en orange. [onToucher] : le champ est touché.
 * Même allure que `ChampDeSaisie` du kit, qui ne sait pas encore ajouter des signes à l'affichage.
 */
@Composable
fun ChampDate(
    chiffres: String, onChange: (String) -> Unit, titre: String, exemple: String, erreur: String?, modifier: Modifier = Modifier,
    alerte: String? = null, onToucher: () -> Unit = {},
) {
    val c = Kit.couleurs
    val orange = Kit.teintes(Accent.ABRICOT).accent
    val signal = erreur ?: alerte
    val couleurSignal = if (erreur != null) c.erreur else orange
    val forme = RoundedCornerShape(16.dp)
    var champ by remember { mutableStateOf(TextFieldValue(chiffres)) }
    if (champ.text != chiffres) champ = TextFieldValue(chiffres, TextRange(chiffres.length))
    var actif by remember { mutableStateOf(false) }
    // Après l'appui, qui pose le curseur : sinon, il annulerait le choix de toute la date.
    LaunchedEffect(actif) { if (actif) champ = champ.copy(selection = TextRange(0, champ.text.length)) }
    Column(modifier.fillMaxWidth()) {
        Text(
            titre, style = MaterialTheme.typography.labelMedium, color = c.texteSecondaire,
            modifier = Modifier.padding(start = 10.dp, bottom = 8.dp),
        )
        BasicTextField(
            value = champ,
            onValueChange = { saisi ->
                val nets = saisi.text.filter { it in '0'..'9' }
                if (nets.length <= DateTapee.CHIFFRES) {
                    champ = if (nets == saisi.text) saisi else TextFieldValue(nets, TextRange(nets.length))
                    onChange(nets)
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.texte),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            visualTransformation = Barres,
            modifier = Modifier.fillMaxWidth().onFocusChanged {
                if (it.isFocused && !actif) onToucher()
                actif = it.isFocused
            }.semantics {
                contentDescription = titre
                if (erreur != null) error(erreur)
            },
            decorationBox = { interieur ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(forme).background(c.carte)
                        .then(if (signal != null) Modifier.border(1.5.dp, couleurSignal, forme) else Modifier)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (chiffres.isEmpty()) Text(exemple, style = MaterialTheme.typography.bodyLarge, color = c.texteAttenue, maxLines = 1)
                    interieur()
                }
            },
        )
        if (signal != null) {
            Text(
                signal, style = MaterialTheme.typography.labelMedium, color = couleurSignal,
                modifier = Modifier.padding(start = 10.dp, top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** Affiche « 12012027 » comme « 12/01/2027 », sans toucher à ce qui est tapé. */
internal object Barres : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val affiche = text.text.chunked(2).let { if (it.size <= 2) it else it.take(2) + it.drop(2).joinToString("") }.joinToString("/")
        return TransformedText(
            AnnotatedString(affiche),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = offset + (if (offset > 2) 1 else 0) + (if (offset > 4) 1 else 0)
                override fun transformedToOriginal(offset: Int) =
                    (offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)).coerceIn(0, text.length)
            },
        )
    }
}
