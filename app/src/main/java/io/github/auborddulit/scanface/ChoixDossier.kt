package io.github.auborddulit.scanface

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonTexte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.Panneau
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.scanface.nextcloud.Panne
import io.github.auborddulit.scanface.nextcloud.Resultat
import io.github.auborddulit.kit.base.R as KitR

/** « Maison/Travaux » s'écrit « Maison / Travaux » à l'écran. */
internal fun cheminAffiche(dossier: String) = dossier.split('/').filter { it.isNotEmpty() }.joinToString(" / ")

/** Le panneau où l'on se promène dans les dossiers du Nextcloud pour en choisir un. Rien n'y est créé ni modifié. */
@Composable
fun ChoixDossier(atelier: Atelier, onChoix: (String) -> Unit, onFermer: () -> Unit) {
    val c = Kit.couleurs
    var ici by rememberSaveable { mutableStateOf("") }
    var essai by remember { mutableIntStateOf(0) }
    var contenu by remember { mutableStateOf<Resultat<List<String>>?>(null) }
    LaunchedEffect(ici, essai) {
        contenu = null
        contenu = atelier.dossiers(ici)
    }
    Panneau(stringResource(R.string.choisir_dossier), onFermer) { refermer ->
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ici.isNotEmpty()) {
                IconButton(onClick = { ici = ici.substringBeforeLast('/', "") }) {
                    Icon(KitIcones.Retour, contentDescription = stringResource(R.string.dossier_au_dessus), tint = c.texte)
                }
            }
            Text(
                (listOf(stringResource(R.string.racine)) + ici.split('/').filter { it.isNotEmpty() }).joinToString(" / "),
                style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                modifier = Modifier.padding(horizontal = if (ici.isEmpty()) 16.dp else 4.dp),
            )
        }
        // La liste défile seule : le bouton reste visible en bas.
        Column(Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 360.dp).verticalScroll(rememberScrollState())) {
            when (val lu = contenu) {
                null -> Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(32.dp), color = c.accent, trackColor = c.separateur)
                }
                is Resultat.Rate -> Column(Modifier.padding(horizontal = 16.dp, vertical = 24.dp)) {
                    Text(
                        stringResource(if (lu.panne == Panne.IDENTIFIANTS_REFUSES) KitR.string.kit_connexion_refusee else R.string.dossiers_illisibles),
                        style = MaterialTheme.typography.bodyLarge, color = c.texte,
                    )
                    BoutonTexte(stringResource(KitR.string.kit_reessayer), onClick = { essai++ })
                }
                is Resultat.Reussi -> {
                    if (lu.valeur.isEmpty()) Aide(stringResource(R.string.aucun_dossier), Modifier.padding(16.dp))
                    lu.valeur.forEachIndexed { i, nom ->
                        if (i > 0) Separateur()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                                .clickable(role = Role.Button) { ici = if (ici.isEmpty()) nom else "$ici/$nom" }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icones.Dossier, contentDescription = null, tint = c.texteSecondaire)
                            Spacer(Modifier.width(16.dp))
                            Text(nom, style = MaterialTheme.typography.bodyLarge, color = c.texte, modifier = Modifier.weight(1f))
                            Icon(KitIcones.Chevron, contentDescription = null, tint = c.texteAttenue, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
        if (ici.isEmpty()) {
            Aide(stringResource(R.string.ouvrir_un_dossier), Modifier.padding(horizontal = 16.dp, vertical = 16.dp))
        } else {
            BoutonPrincipal(
                stringResource(R.string.ranger_ici, ici.substringAfterLast('/')), onClick = { refermer { onChoix(ici) } },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}
