package io.github.auborddulit.scanface

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.ActionPanneau
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoiteConfirmation
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.CarteEtat
import io.github.auborddulit.kit.CarteReconnexion
import io.github.auborddulit.kit.EcranVide
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.PanneauActions
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.scanface.nextcloud.Panne
import io.github.auborddulit.scanface.papiers.Etat
import io.github.auborddulit.kit.base.R as KitR

/** L'accueil des premières étapes : les papiers qui attendent de partir. Les factures et les garanties rangées viendront à l'étape 4. */
@Composable
fun EcranAccueil(atelier: Atelier, onReglages: () -> Unit, onReconnecter: () -> Unit, onCorriger: (String) -> Unit, onSupprimer: (String) -> Unit) {
    val papiers by atelier.depot.papiers.collectAsState()
    val enCours by atelier.expediteur.enCours.collectAsState()
    val pannes by atelier.expediteur.pannes.collectAsState()
    val refuse by atelier.expediteur.refuse.collectAsState()
    val attente = papiers.filter { it.etat == Etat.EN_ATTENTE }
    var choisi by rememberSaveable { mutableStateOf<String?>(null) }
    var aSupprimer by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        EnTeteAccueil(painterResource(R.drawable.ic_trait), stringResource(R.string.nom_debut), stringResource(R.string.nom_fin), onReglages)
        val cartes = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)
        if (refuse) CarteReconnexion(onReconnecter, cartes, stringResource(R.string.reconnexion_detail))
        if (atelier.importEnCours) CarteEtat(stringResource(R.string.import_en_cours), cartes)
        if (attente.isEmpty()) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EcranVide(painterResource(R.drawable.ic_trait), stringResource(R.string.vide_titre), texte = stringResource(R.string.vide_texte))
            }
        } else {
            // La marge du bas laisse la dernière ligne passer au-dessus du bouton flottant.
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
                TitreSection(stringResource(R.string.en_attente))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    attente.forEachIndexed { i, papier ->
                        if (i > 0) Separateur()
                        val raison = if (papier.id == enCours) R.string.raison_en_cours else pannes[papier.id].raison()
                        LigneReglage(
                            papier.nomAffiche,
                            sousTitre = stringResource(R.string.ligne_attente, cheminAffiche(papier.dossierFinal), stringResource(raison)),
                            onClick = { choisi = papier.id },
                        )
                    }
                }
                Aide(stringResource(R.string.attente_aide), Modifier.padding(start = 10.dp, top = 8.dp))
            }
        }
    }

    attente.firstOrNull { it.id == choisi }?.let { papier ->
        PanneauActions(
            papier.nomAffiche,
            listOf(
                ActionPanneau(stringResource(R.string.envoyer_maintenant), Icones.Envoyer) { atelier.envoyer() },
                ActionPanneau(stringResource(R.string.corriger), KitIcones.Crayon) { onCorriger(papier.id) },
                ActionPanneau(stringResource(R.string.supprimer), KitIcones.Supprimer, efface = true) { aSupprimer = papier.id },
            ),
            onFermer = { choisi = null },
            sousTitre = cheminAffiche(papier.dossierFinal),
        )
    }
    attente.firstOrNull { it.id == aSupprimer }?.let { papier ->
        BoiteConfirmation(
            stringResource(R.string.supprimer_titre), stringResource(R.string.supprimer_texte, papier.nomAffiche), stringResource(R.string.supprimer),
            onConfirmer = { aSupprimer = null; onSupprimer(papier.id) }, onAnnuler = { aSupprimer = null }, efface = true,
        )
    }
}

fun Panne?.raison() = when (this) {
    null, Panne.SANS_RESEAU -> R.string.raison_reseau
    Panne.SERVEUR_MUET -> R.string.raison_serveur
    Panne.CERTIFICAT_REFUSE -> R.string.raison_certificat
    Panne.IDENTIFIANTS_REFUSES -> R.string.raison_connexion
    Panne.ACCES_REFUSE -> R.string.raison_dossier
    Panne.PLUS_DE_PLACE -> R.string.raison_plein
    Panne.TROP_GROS -> R.string.raison_trop_gros
    Panne.AUTRE -> R.string.raison_autre
}
