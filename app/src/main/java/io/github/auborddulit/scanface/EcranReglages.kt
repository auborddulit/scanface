package io.github.auborddulit.scanface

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.ActionPanneau
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoiteDeconnexion
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.PanneauActions
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.SectionCompte
import io.github.auborddulit.kit.SectionLangue
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.nextcloud.Adresse
import io.github.auborddulit.scanface.papiers.Etat
import io.github.auborddulit.kit.base.R as KitR

/** Les réglages, dans l'ordre du guide (§ 7) : le compte, ceux de l'app, puis l'apparence. */
@Composable
fun EcranReglages(atelier: Atelier, onAPropos: () -> Unit, onRetour: () -> Unit) {
    val reglages = atelier.reglages
    val comptes by atelier.pilote.comptes.collectAsState()
    val papiers by atelier.depot.papiers.collectAsState()
    var deconnexion by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        EnTeteSecondaire(stringResource(KitR.string.kit_reglages), onRetour)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            comptes.firstOrNull()?.let { compte ->
                SectionCompte(Adresse.nomAffiche(compte.serveur), compte.utilisateur, onDeconnecter = { deconnexion = true })
            }
            SectionRangerDans(atelier)
            SectionApparence(reglages.theme, reglages::choisirTheme, reglages.accent, reglages::choisirAccent)
            SectionLangue()
            TitreSection(stringResource(KitR.string.kit_section_l_appli))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(stringResource(KitR.string.kit_a_propos), onClick = onAPropos)
            }
            val fiche = FICHE(LocalResources.current)
            PiedDeVersion(stringResource(R.string.pied, stringResource(R.string.app_name), fiche.version, fiche.licence))
        }
    }
    if (deconnexion) {
        // Un papier pas encore envoyé n'est pas perdu (règle 3) : il attend la prochaine connexion.
        val attente = papiers.count { it.etat == Etat.EN_ATTENTE }
        val texte = stringResource(R.string.deconnexion_texte)
        BoiteDeconnexion(
            if (attente == 0) texte else texte + " " + pluralStringResource(R.plurals.deconnexion_attente, attente, attente),
            onDeconnecter = { deconnexion = false; comptes.firstOrNull()?.let(atelier.pilote::deconnecter) },
            onAnnuler = { deconnexion = false },
        )
    }
}

/** Les boutons de « Ranger dans », chacun avec son dossier. */
@Composable
private fun SectionRangerDans(atelier: Atelier) {
    val reglages = atelier.reglages
    var choisi by rememberSaveable { mutableStateOf<String?>(null) }
    /** Le bouton dont on choisit le dossier, ou [NOUVEAU]. */
    var dossierDe by rememberSaveable { mutableStateOf<String?>(null) }
    TitreSection(stringResource(R.string.ranger_dans))
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        reglages.boutons.forEach { bouton ->
            LigneReglage(
                bouton.nom, sousTitre = stringResource(R.string.racine) + " / " + cheminAffiche(bouton.dossier),
                onClick = { if (bouton.ajoute) choisi = bouton.id else dossierDe = bouton.id },
            )
            Separateur()
        }
        LigneReglage(stringResource(R.string.ajouter_bouton), onClick = { dossierDe = NOUVEAU }, chevron = false, couleurTitre = Kit.couleurs.accent)
    }
    Aide(stringResource(R.string.ranger_dans_aide), Modifier.padding(start = 10.dp, top = 8.dp))

    reglages.boutons.firstOrNull { it.id == choisi }?.let { bouton ->
        PanneauActions(
            bouton.nom,
            listOf(
                ActionPanneau(stringResource(R.string.changer_dossier), Icones.Dossier) { dossierDe = bouton.id },
                // Le bouton seul disparaît : le dossier et ses papiers restent dans le Nextcloud.
                ActionPanneau(stringResource(R.string.retirer_bouton), KitIcones.Supprimer, efface = true) { reglages.retirerBouton(bouton.id) },
            ),
            onFermer = { choisi = null }, sousTitre = stringResource(R.string.retirer_bouton_aide),
        )
    }
    dossierDe?.let { id ->
        ChoixDossier(
            atelier,
            onChoix = { if (id == NOUVEAU) reglages.ajouterBouton(it) else reglages.changerDossier(id, it) },
            onFermer = { dossierDe = null },
        )
    }
}

private const val NOUVEAU = "nouveau"
