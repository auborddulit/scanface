package io.github.auborddulit.scanface

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.auborddulit.kit.Bibliotheque
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.kit.CadreEcran
import io.github.auborddulit.kit.EcranAPropos
import io.github.auborddulit.kit.EcranQuoiDeNeuf
import io.github.auborddulit.kit.EnvoiInternet
import io.github.auborddulit.kit.EtatConnexion
import io.github.auborddulit.kit.FicheAPropos
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.montrer
import io.github.auborddulit.kit.nextcloud.EcranConnexionNextcloud
import io.github.auborddulit.scanface.papiers.Etat
import io.github.auborddulit.scanface.papiers.Papier
import io.github.auborddulit.scanface.papiers.Refus
import kotlinx.coroutines.launch

/** Ce que dit « À propos ». [FicheAPropos.envois] : toutes les connexions à Internet, sans exception ; un essai le vérifie. */
@Suppress("FunctionName")
fun FICHE(textes: Resources) = FicheAPropos(
    version = BuildConfig.VERSION_NAME,
    licence = "GPL-3.0",
    codeSource = "https://github.com/auborddulit/scanface",
    envois = listOf(EnvoiInternet(textes.getString(R.string.envoi_nextcloud), textes.getString(R.string.envoi_nextcloud_detail))),
    bibliotheques = listOf(
        Bibliotheque("OkHttp, Okio", "Apache 2.0", "https://github.com/square/okhttp"),
        Bibliotheque("WorkManager", "Apache 2.0", "https://developer.android.com/jetpack/androidx/releases/work"),
    ),
)

/** Les écrans, et celui sur lequel ramène le retour. « Connexion » et « Vérifier » passent devant quand il le faut. */
enum class Ecran(val avant: Ecran?) { ACCUEIL(null), REGLAGES(ACCUEIL), A_PROPOS(REGLAGES), QUOI_DE_NEUF(A_PROPOS) }

@Composable
fun Appli(atelier: Atelier) {
    val textes = LocalResources.current
    val portee = rememberCoroutineScope()
    val bandeau = remember { SnackbarHostState() }
    var ecran by rememberSaveable { mutableStateOf(Ecran.ACCUEIL) }
    var corrige by rememberSaveable { mutableStateOf<String?>(null) }
    var reconnexion by rememberSaveable { mutableStateOf(false) }

    val comptes by atelier.pilote.comptes.collectAsState()
    val connexion by atelier.pilote.etat.collectAsState()
    val papiers by atelier.depot.papiers.collectAsState()
    val compte = comptes.firstOrNull()

    // Le papier à vérifier : celui qu'on corrige, sinon le dernier reçu.
    val enCorrection = corrige?.let { id -> papiers.firstOrNull { it.id == id } }
    val aVerifier = enCorrection ?: papiers.lastOrNull { it.etat == Etat.A_VERIFIER }

    // Après une fermeture par Android, la correction reprend : le papier est remis de côté.
    LaunchedEffect(corrige) { corrige?.let { if (!atelier.expediteur.mettreDeCote(it)) corrige = null } }
    LaunchedEffect(reconnexion, connexion) { if (reconnexion && connexion == EtatConnexion.Saisie()) reconnexion = false }
    // Dans un « launch » : un nouveau refus remplace aussitôt le message du précédent, au lieu d'attendre son tour.
    LaunchedEffect(Unit) { atelier.importRefuse.collect { launch { bandeau.montrer(textes.getString(it.message()), long = true) } } }
    LaunchedEffect(Unit) {
        atelier.expediteur.arrivee.collect {
            bandeau.montrer(
                if (it.renomme) textes.getString(R.string.arrive_renomme, it.nom)
                else textes.getString(R.string.arrive, it.papier.nomAffiche, cheminAffiche(it.papier.dossierFinal)),
                long = it.renomme,
            )
        }
    }

    var remplace by remember { mutableStateOf<Papier?>(null) }
    val choisirPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { adresse ->
        if (adresse != null) atelier.importer(adresse, remplace)
        remplace = null
    }

    val retour = { ecran = ecran.avant ?: Ecran.ACCUEIL }
    BackHandler(enabled = ecran.avant != null, onBack = retour)

    val connecte = compte != null && !reconnexion
    val surAccueil = connecte && aVerifier == null && ecran == Ecran.ACCUEIL
    Box(Modifier.fillMaxSize().background(Kit.couleurs.fond).windowInsetsPadding(WindowInsets.safeDrawing)) {
        CadreEcran(
            bandeau = bandeau,
            boutonFlottant = if (surAccueil) {
                { BoutonFlottant(stringResource(R.string.importer), onClick = { choisirPdf.launch(arrayOf(PDF)) }, icone = Icones.Importer) }
            } else {
                null
            },
        ) { marges ->
            Box(Modifier.fillMaxSize().padding(marges)) {
                when {
                    !connecte -> EcranConnexionNextcloud(
                        atelier.pilote, painterResource(R.drawable.ic_trait), stringResource(R.string.nom_debut), stringResource(R.string.nom_fin),
                        phrase = stringResource(if (aVerifier != null) R.string.connexion_phrase_papier else R.string.connexion_phrase),
                        appServeur = NEXTCLOUD, adresseDeDepart = compte?.serveur.orEmpty(),
                        onFermer = if (compte != null) { { reconnexion = false } } else null,
                    )
                    aVerifier != null -> key(aVerifier.id) {
                        EcranVerifier(
                            atelier, aVerifier, correction = enCorrection != null,
                            onAutrePdf = { remplace = it; choisirPdf.launch(arrayOf(PDF)) },
                            onEnvoyer = { papier ->
                                portee.launch {
                                    if (atelier.ranger(papier)) { ecran = Ecran.ACCUEIL; corrige = null }
                                    else bandeau.montrer(textes.getString(R.string.refus_place), long = true)
                                }
                            },
                            onRetour = {
                                if (enCorrection != null) { atelier.expediteur.remettre(); corrige = null; atelier.envoyer() }
                                else atelier.depot.retirer(aVerifier.id)
                            },
                        )
                    }
                    ecran == Ecran.ACCUEIL -> EcranAccueil(
                        atelier,
                        onReglages = { ecran = Ecran.REGLAGES },
                        onReconnecter = { reconnexion = true; atelier.pilote.demarrer(compte.serveur) },
                        onCorriger = { id ->
                            if (atelier.expediteur.mettreDeCote(id)) corrige = id
                            else portee.launch { bandeau.montrer(textes.getString(R.string.envoi_deja_commence)) }
                        },
                        onSupprimer = { id ->
                            if (!atelier.expediteur.supprimer(id)) portee.launch { bandeau.montrer(textes.getString(R.string.envoi_deja_commence)) }
                        },
                    )
                    ecran == Ecran.REGLAGES -> EcranReglages(atelier, onAPropos = { ecran = Ecran.A_PROPOS }, onRetour = retour)
                    ecran == Ecran.A_PROPOS -> EcranAPropos(
                        painterResource(R.drawable.ic_trait), stringResource(R.string.nom_debut), stringResource(R.string.nom_fin),
                        stringResource(R.string.signature), FICHE(textes), onRetour = retour, onQuoiDeNeuf = { ecran = Ecran.QUOI_DE_NEUF },
                    )
                    else -> EcranQuoiDeNeuf(onRetour = retour)
                }
            }
        }
    }
}

private fun Refus.message() = when (this) {
    Refus.PAS_UN_PDF -> R.string.refus_pas_pdf
    Refus.PROTEGE -> R.string.refus_protege
    Refus.ABIME -> R.string.refus_abime
    Refus.ILLISIBLE -> R.string.refus_illisible
    Refus.PLUS_DE_PLACE -> R.string.refus_place
}

private const val PDF = "application/pdf"
private const val NEXTCLOUD = "Nextcloud"
