package io.github.auborddulit.scanface

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.PanneauActions
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.code.Dates
import io.github.auborddulit.scanface.nextcloud.Panne
import io.github.auborddulit.scanface.papiers.Etat
import io.github.auborddulit.scanface.papiers.Range
import io.github.auborddulit.scanface.papiers.Ranges
import io.github.auborddulit.scanface.papiers.VueDuNextcloud
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import io.github.auborddulit.kit.base.R as KitR

/** L'accueil : les papiers qui attendent de partir, puis ceux du Nextcloud : les factures du mois, les dernières garanties et les derniers autres papiers. */
@Composable
fun EcranAccueil(atelier: Atelier, onReglages: () -> Unit, onReconnecter: () -> Unit, onCorriger: (String) -> Unit, onSupprimer: (String) -> Unit, onOuvrir: suspend (Range) -> Unit) {
    val papiers by atelier.depot.papiers.collectAsState()
    val enCours by atelier.expediteur.enCours.collectAsState()
    val pannes by atelier.expediteur.pannes.collectAsState()
    val refuse by atelier.expediteur.refuse.collectAsState()
    val vue by atelier.ranges.vue.collectAsState()
    val panne by atelier.ranges.panne.collectAsState()
    val aRevoir by atelier.ranges.aRevoir.collectAsState()
    val portee = rememberCoroutineScope()
    LaunchedEffect(aRevoir) { atelier.revoir() }

    val aujourdhui = atelier.aujourdhui()
    val factures = if (vue.mois == YearMonth.from(aujourdhui)) vue.factures else emptyList()
    // Un papier envoyé avec « Autre… » dans « Factures » ne s'affiche pas deux fois.
    val autres = (vue.autres - factures.toSet() - vue.garanties.toSet()).take(Ranges.MONTRES)
    val attente = papiers.filter { it.etat == Etat.EN_ATTENTE }
    var choisi by rememberSaveable { mutableStateOf<String?>(null) }
    var aSupprimer by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        EnTeteAccueil(painterResource(R.drawable.ic_trait), stringResource(R.string.nom_debut), stringResource(R.string.nom_fin), onReglages)
        val cartes = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)
        if (refuse || panne == Panne.IDENTIFIANTS_REFUSES) CarteReconnexion(onReconnecter, cartes, stringResource(R.string.reconnexion_detail))
        if (atelier.importEnCours) CarteEtat(stringResource(R.string.import_en_cours), cartes)
        etatDeLaListe(vue, panne)?.let { Aide(it, Modifier.padding(start = 26.dp, end = 16.dp, top = 4.dp)) }
        if (attente.isEmpty() && factures.isEmpty() && vue.garanties.isEmpty() && autres.isEmpty()) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EcranVide(painterResource(R.drawable.ic_trait), stringResource(R.string.vide_titre), texte = stringResource(R.string.vide_texte))
            }
        } else {
            // La marge du bas laisse la dernière ligne passer au-dessus du bouton flottant.
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
                if (attente.isNotEmpty()) Bloc(stringResource(R.string.en_attente), attente) { papier ->
                    val raison = if (papier.id == enCours) R.string.raison_en_cours else pannes[papier.id].raison()
                    LigneReglage(
                        papier.nomAffiche,
                        sousTitre = stringResource(R.string.ligne_papier, cheminAffiche(papier.dossierFinal), stringResource(raison)),
                        onClick = { choisi = papier.id }, chevron = false,
                    )
                }
                val ligne: @Composable (Range, String?) -> Unit = { papier, detail ->
                    LigneReglage(
                        papier.titre,
                        sousTitre = if (papier == atelier.ouverture) stringResource(R.string.import_en_cours) else detail,
                        onClick = { portee.launch { onOuvrir(papier) } }, chevron = false,
                    )
                }
                if (vue.mois != null) {
                    Bloc(titreDesFactures(aujourdhui), factures, vide = stringResource(R.string.factures_aucune)) { ligne(it, it.date?.ecrite(annee = false)) }
                }
                if (vue.garanties.isNotEmpty()) Bloc(stringResource(R.string.garanties_dernieres), vue.garanties) { ligne(it, it.date?.ecrite(annee = true)) }
                if (autres.isNotEmpty()) Bloc(stringResource(R.string.autres_derniers), autres) { papier ->
                    val dossier = cheminAffiche(papier.dossier)
                    ligne(papier, papier.date?.let { stringResource(R.string.ligne_papier, dossier, it.ecrite(annee = it.year != aujourdhui.year)) } ?: dossier)
                }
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

/** Un titre, et sa carte d'une ligne par papier. [vide] : ce que dit la carte quand il n'y en a pas. */
@Composable
private fun <T> Bloc(titre: String, papiers: List<T>, vide: String? = null, ligne: @Composable (T) -> Unit) {
    TitreSection(titre)
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        if (papiers.isEmpty() && vide != null) LigneReglage(vide, couleurTitre = Kit.couleurs.texteSecondaire)
        papiers.forEachIndexed { i, papier ->
            if (i > 0) Separateur()
            ligne(papier)
        }
    }
}

/** Pourquoi la liste n'est pas celle d'à l'instant, et de quand elle date. Null si elle est à jour, ou s'il faut se reconnecter. */
@Composable
private fun etatDeLaListe(vue: VueDuNextcloud, panne: Panne?): String? {
    val vuLe = vue.vuLe?.let { Dates.quand(LocalContext.current, it) }
    val raison = when (panne) {
        null -> return if (vuLe == null) stringResource(R.string.liste_en_cours) else null
        Panne.IDENTIFIANTS_REFUSES -> return null // la carte pour se reconnecter le dit déjà
        Panne.SANS_RESEAU -> R.string.liste_reseau
        Panne.SERVEUR_MUET -> R.string.liste_serveur
        Panne.CERTIFICAT_REFUSE -> R.string.liste_certificat
        else -> R.string.liste_incomplete
    }
    return if (vuLe == null) stringResource(R.string.liste_jamais_vue, stringResource(raison)) else stringResource(R.string.liste_vue, stringResource(raison), vuLe)
}

/** « Factures de janvier 2027 », « Factures d'avril 2027 ». */
@Composable
private fun titreDesFactures(jour: LocalDate): String {
    val mois = jour.ecrite("MMMMy")
    return stringResource(if (mois.first().lowercaseChar() in "aeiou") R.string.factures_du_mois_voyelle else R.string.factures_du_mois, mois)
}

/** « 12 janvier », ou « 12 janvier 2027 » : le kit n'a que « 12 janv. » ou « mardi 12 janvier ». */
@Composable
private fun LocalDate.ecrite(annee: Boolean): String = ecrite(if (annee) "dMMMMy" else "dMMMM")

@Composable
private fun LocalDate.ecrite(champs: String): String {
    val langue = Locale.forLanguageTag(stringResource(R.string.langue_des_mois))
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(langue, champs), langue).format(this)
}

fun Panne?.raison() = when (this) {
    null, Panne.SANS_RESEAU -> R.string.raison_reseau
    Panne.SERVEUR_MUET -> R.string.raison_serveur
    Panne.CERTIFICAT_REFUSE -> R.string.raison_certificat
    Panne.IDENTIFIANTS_REFUSES -> R.string.raison_connexion
    Panne.ACCES_REFUSE -> R.string.raison_dossier
    Panne.PLUS_DE_PLACE -> R.string.raison_plein
    Panne.TROP_GROS -> R.string.raison_trop_gros
    Panne.ABSENT, Panne.TELEPHONE_PLEIN, Panne.AUTRE -> R.string.raison_autre
}
