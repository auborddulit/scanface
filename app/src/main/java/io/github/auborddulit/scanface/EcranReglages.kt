package io.github.auborddulit.scanface

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoiteDeconnexion
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.LigneInterrupteur
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Panneau
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.SectionCompte
import io.github.auborddulit.kit.SectionLangue
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.nextcloud.Adresse
import io.github.auborddulit.scanface.papiers.DossierMois
import io.github.auborddulit.scanface.papiers.Etat
import io.github.auborddulit.scanface.papiers.FormeMois
import java.time.LocalDate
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
            TitreSection(stringResource(R.string.apres_envoi))
            Carte {
                Selecteur(
                    listOf(false to stringResource(R.string.accueil), true to stringResource(R.string.photo)),
                    reglages.photoApresEnvoi, reglages::choisirPhotoApresEnvoi,
                )
            }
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

/** Les boutons de « Ranger dans », chacun avec l'adresse de son dossier. */
@Composable
private fun SectionRangerDans(atelier: Atelier) {
    val reglages = atelier.reglages
    var choisi by rememberSaveable { mutableStateOf<String?>(null) }
    /** Le bouton dont on choisit le dossier, ou [NOUVEAU]. */
    var dossierDe by rememberSaveable { mutableStateOf<String?>(null) }
    /** Le bouton dont on choisit la forme du dossier du mois. */
    var formeDe by rememberSaveable { mutableStateOf<String?>(null) }
    val boutons = reglages.boutons + Bouton(Bouton.AUTRE, stringResource(R.string.autre), "", reglages.autreMois)
    TitreSection(stringResource(R.string.ranger_dans))
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        boutons.forEach { bouton ->
            LigneReglage(
                bouton.nom,
                sousTitre = listOfNotNull(adresse(bouton), bouton.mois?.nom(atelier.aujourdhui())).joinToString(" / "),
                onClick = { choisi = bouton.id },
            )
            Separateur()
        }
        LigneReglage(stringResource(R.string.ajouter_bouton), onClick = { dossierDe = NOUVEAU }, chevron = false, couleurTitre = Kit.couleurs.accent)
    }
    Aide(stringResource(R.string.ranger_dans_aide), Modifier.padding(start = 10.dp, top = 8.dp))

    boutons.firstOrNull { it.id == choisi }?.let { bouton ->
        PanneauBouton(
            bouton, atelier.aujourdhui(),
            onDossier = { dossierDe = bouton.id },
            onParMois = { oui -> reglages.changerMois(bouton.id, if (oui) DossierMois.DEFAUT else null) },
            onForme = { formeDe = bouton.id },
            onRetirer = { reglages.retirerBouton(bouton.id) },
            onFermer = { choisi = null },
        )
    }
    dossierDe?.let { id ->
        ChoixDossier(
            atelier,
            onChoix = { if (id == NOUVEAU) reglages.ajouterBouton(it) else reglages.changerDossier(id, it) },
            onFermer = { dossierDe = null },
        )
    }
    boutons.firstOrNull { it.id == formeDe }?.let { bouton ->
        ChoixForme(
            bouton.mois?.forme, reglages.langueDesMois(), atelier.aujourdhui().year,
            onChoix = { reglages.changerMois(bouton.id, DossierMois(it, reglages.langueDesMois())) },
            onFermer = { formeDe = null },
        )
    }
}

/** « Fichiers / Maison / Travaux », ou une phrase pour « Autre… ». */
@Composable
private fun adresse(bouton: Bouton) =
    if (bouton.id == Bouton.AUTRE) stringResource(R.string.autre_aide) else stringResource(R.string.racine) + " / " + cheminAffiche(bouton.dossier)

/** Les réglages d'un bouton : son dossier, et s'il en fait un par mois. */
@Composable
private fun PanneauBouton(
    bouton: Bouton, aujourdhui: LocalDate,
    onDossier: () -> Unit, onParMois: (Boolean) -> Unit, onForme: () -> Unit, onRetirer: () -> Unit, onFermer: () -> Unit,
) {
    Panneau(bouton.nom, onFermer) { refermer ->
        if (bouton.id != Bouton.AUTRE) {
            LigneReglage(stringResource(R.string.dossier), sousTitre = adresse(bouton), onClick = { refermer(onDossier) })
            Separateur()
        }
        LigneInterrupteur(
            stringResource(R.string.par_mois), bouton.mois != null, onParMois,
            sousTitre = stringResource(if (bouton.mois != null) R.string.par_mois_oui else R.string.par_mois_non),
        )
        bouton.mois?.let {
            Separateur()
            LigneReglage(stringResource(R.string.forme_mois), sousTitre = it.nom(aujourdhui), onClick = { refermer(onForme) })
        }
        if (bouton.ajoute) {
            Separateur()
            // Le bouton seul disparaît : le dossier et ses papiers restent dans le Nextcloud.
            LigneReglage(
                stringResource(R.string.retirer_bouton), sousTitre = stringResource(R.string.retirer_bouton_aide),
                onClick = { refermer(onRetirer) }, chevron = false, couleurTitre = Kit.couleurs.erreur,
            )
        }
    }
}

/** Les formes du dossier du mois, avec un exemple. Comme le `PanneauChoix` du kit, avec une explication sous chaque choix. */
@Composable
private fun ChoixForme(choisie: FormeMois?, langue: String, annee: Int, onChoix: (FormeMois) -> Unit, onFermer: () -> Unit) {
    val c = Kit.couleurs
    Panneau(stringResource(R.string.forme_mois), onFermer, sousTitre = stringResource(R.string.forme_exemple, annee.toString())) { refermer ->
        Column(Modifier.selectableGroup()) {
            FormeMois.entries.forEachIndexed { i, forme ->
                if (i > 0) Separateur()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp)
                        .selectable(selected = forme == choisie, role = Role.RadioButton, onClick = { refermer { onChoix(forme) } })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(forme.ecrire(LocalDate.of(annee, 1, 1), langue), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                        Aide(
                            stringResource(
                                when (forme) {
                                    FormeMois.ANNEE_MOIS, FormeMois.ANNEE_MOIS_NOM -> R.string.forme_ordre
                                    FormeMois.MOIS_ANNEE -> R.string.forme_annees_melees
                                    FormeMois.NOM_ANNEE -> R.string.forme_alphabetique
                                },
                            ),
                        )
                    }
                    if (forme == choisie) {
                        Icon(KitIcones.Fait, contentDescription = null, tint = c.accent, modifier = Modifier.padding(start = 12.dp).size(22.dp))
                    }
                }
            }
        }
    }
}

private const val NOUVEAU = "nouveau"
