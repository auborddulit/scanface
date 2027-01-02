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
import io.github.auborddulit.kit.BoiteConfirmation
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
import io.github.auborddulit.scanface.nextcloud.Panne
import io.github.auborddulit.scanface.nextcloud.Resultat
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
        Bibliotheque("FairScan", "GPL-3.0", "https://github.com/pynicolas/FairScan"),
        Bibliotheque("OpenCV", "Apache 2.0", "https://github.com/opencv/opencv"),
        Bibliotheque("LiteRT", "Apache 2.0", "https://github.com/google-ai-edge/LiteRT"),
        Bibliotheque("Tesseract4Android, Tesseract", "Apache 2.0", "https://github.com/adaptech-cz/Tesseract4Android"),
        Bibliotheque("Leptonica", "BSD 2-Clause", "http://www.leptonica.org"),
        Bibliotheque("PdfBox-Android", "Apache 2.0", "https://github.com/TomRoush/PdfBox-Android"),
        Bibliotheque("CameraX", "Apache 2.0", "https://developer.android.com/jetpack/androidx/releases/camera"),
        Bibliotheque("OkHttp, Okio", "Apache 2.0", "https://github.com/square/okhttp"),
        Bibliotheque("WorkManager", "Apache 2.0", "https://developer.android.com/jetpack/androidx/releases/work"),
    ),
)

/** Les écrans, et celui sur lequel ramène le retour. « Connexion » et « Vérifier » passent devant quand il le faut. */
enum class Ecran(val avant: Ecran?) { ACCUEIL(null), PHOTO(ACCUEIL), REGLAGES(ACCUEIL), A_PROPOS(REGLAGES), QUOI_DE_NEUF(A_PROPOS) }

@Composable
fun Appli(atelier: Atelier) {
    val textes = LocalResources.current
    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    val bandeau = remember { SnackbarHostState() }
    var ecran by rememberSaveable { mutableStateOf(Ecran.PHOTO) }
    /** L'app vient de s'ouvrir sur la photo : le retour la quitte, au lieu de passer par l'accueil. */
    var ouverture by rememberSaveable { mutableStateOf(true) }
    /** Le papier dont on refait la photo. */
    var reprend by rememberSaveable { mutableStateOf<String?>(null) }
    var abandon by rememberSaveable { mutableStateOf(false) }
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
    LaunchedEffect(ecran) { if (ecran != Ecran.PHOTO) ouverture = false }
    // La nouvelle photo a remplacé l'ancienne.
    LaunchedEffect(papiers) { if (papiers.none { it.id == reprend }) reprend = null }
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
        reprend = null
    }

    val retour = { ecran = ecran.avant ?: Ecran.ACCUEIL }
    BackHandler(enabled = ecran.avant != null && !(ecran == Ecran.PHOTO && ouverture), onBack = retour)

    val connecte = compte != null && !reconnexion
    // Pendant l'ouverture d'un PDF, l'accueil dit qu'elle est en cours : un partage n'allume pas l'appareil photo.
    val accueil = ecran == Ecran.ACCUEIL || ecran == Ecran.PHOTO
    val surAccueil = connecte && aVerifier == null && accueil
    val aReprendre = aVerifier?.takeIf { it.id == reprend }
    if (connecte && !atelier.importEnCours && (aReprendre != null || (aVerifier == null && ecran == Ecran.PHOTO))) {
        BackHandler(enabled = aReprendre != null) { reprend = null }
        EcranPhoto(
            atelier, bandeau, aReprendre,
            onQuitter = { if (aReprendre != null) reprend = null else ecran = Ecran.ACCUEIL },
            onImporter = { remplace = aReprendre; choisirPdf.launch(arrayOf(PDF)) },
        )
        return
    }
    Box(Modifier.fillMaxSize().background(Kit.couleurs.fond).windowInsetsPadding(WindowInsets.safeDrawing)) {
        CadreEcran(
            bandeau = bandeau,
            boutonFlottant = if (surAccueil) {
                { BoutonFlottant(stringResource(R.string.scanner), onClick = { ecran = Ecran.PHOTO }, icone = Icones.Scanner) }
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
                            onAutre = {
                                if (it.photo) { atelier.retenir(it); reprend = it.id }
                                else { remplace = it; choisirPdf.launch(arrayOf(PDF)) }
                            },
                            onEnvoyer = { papier ->
                                portee.launch {
                                    if (atelier.ranger(papier)) {
                                        val enchainer = atelier.reglages.photoApresEnvoi && enCorrection == null
                                        ecran = if (enchainer) Ecran.PHOTO else Ecran.ACCUEIL
                                        corrige = null
                                        // Sur la photo, rien ne montre les papiers en attente : un bandeau le dit.
                                        if (enchainer) atelier.expediteur.raisonDAttente(papier.id)?.let { panne ->
                                            bandeau.montrer(textes.getString(R.string.attente_photo, papier.nomAffiche, textes.getString(panne.raison())), long = true)
                                        }
                                    }
                                    else bandeau.montrer(textes.getString(R.string.refus_place), long = true)
                                }
                            },
                            onRetour = {
                                if (enCorrection != null) { atelier.expediteur.remettre(); corrige = null; atelier.envoyer() }
                                else if (aVerifier.photo) abandon = true // le seul exemplaire : jamais effacé d'un simple retour (règle 3)
                                else atelier.depot.retirer(aVerifier.id)
                            },
                        )
                    }
                    accueil -> EcranAccueil(
                        atelier,
                        onReglages = { ecran = Ecran.REGLAGES },
                        onOuvrir = { papier ->
                            val message = when (val r = atelier.prendre(papier)) {
                                null -> null
                                is Resultat.Reussi -> if (LecteurDuTelephone.ouvrir(contexte, r.valeur)) null else R.string.ouvrir_sans_lecteur
                                is Resultat.Rate -> {
                                    atelier.ranges.signaler() // l'accueil se relit : le papier a pu partir, ou la connexion être à refaire
                                    when (r.panne) {
                                        Panne.ABSENT -> R.string.ouvrir_absent
                                        Panne.TELEPHONE_PLEIN -> R.string.refus_place
                                        else -> R.string.ouvrir_rate
                                    }
                                }
                            }
                            if (message != null) portee.launch { bandeau.montrer(textes.getString(message), long = true) }
                        },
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
    if (abandon && aVerifier != null) {
        BoiteConfirmation(
            stringResource(R.string.supprimer_titre), stringResource(R.string.abandon_texte), stringResource(R.string.supprimer),
            onConfirmer = { abandon = false; atelier.depot.retirer(aVerifier.id) }, onAnnuler = { abandon = false }, efface = true,
        )
    }
}

private fun Refus.message() = when (this) {
    Refus.PAS_UN_PDF -> R.string.refus_pas_pdf
    Refus.PROTEGE -> R.string.refus_protege
    Refus.ABIME -> R.string.refus_abime
    Refus.ILLISIBLE -> R.string.refus_illisible
    Refus.PLUS_DE_PLACE -> R.string.refus_place
    Refus.PHOTO_RATEE -> R.string.photo_ratee
}

private const val PDF = "application/pdf"
private const val NEXTCLOUD = "Nextcloud"
