package io.github.auborddulit.scanface

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.auborddulit.kit.nextcloud.Coffre
import io.github.auborddulit.kit.nextcloud.Http
import io.github.auborddulit.kit.nextcloud.HttpJava
import io.github.auborddulit.kit.nextcloud.PiloteConnexion
import io.github.auborddulit.scanface.nextcloud.Fichiers
import io.github.auborddulit.scanface.nextcloud.Panne
import io.github.auborddulit.scanface.nextcloud.Resultat
import io.github.auborddulit.scanface.papiers.Depot
import io.github.auborddulit.scanface.papiers.EnvoiDeFond
import io.github.auborddulit.scanface.papiers.Etat
import io.github.auborddulit.scanface.papiers.Expediteur
import io.github.auborddulit.scanface.papiers.FichierRefuse
import io.github.auborddulit.scanface.papiers.LecteurAndroid
import io.github.auborddulit.scanface.papiers.LecteurPdf
import io.github.auborddulit.scanface.papiers.Lecture
import io.github.auborddulit.scanface.papiers.Lectures
import io.github.auborddulit.scanface.papiers.Papier
import io.github.auborddulit.scanface.papiers.Range
import io.github.auborddulit.scanface.papiers.Ranges
import io.github.auborddulit.scanface.papiers.Refus
import io.github.auborddulit.scanface.papiers.TitresDonnes
import io.github.auborddulit.scanface.photo.AppareilCameraX
import io.github.auborddulit.scanface.photo.AppareilPhoto
import io.github.auborddulit.scanface.photo.Numeriseur
import io.github.auborddulit.scanface.photo.NumeriseurAndroid
import io.github.auborddulit.scanface.photo.LecteurDeTexte
import io.github.auborddulit.scanface.photo.Photo
import io.github.auborddulit.scanface.photo.Tesseract
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Assemble les morceaux de l'app. Les essais y mettent un faux serveur, un faux coffre et un faux lecteur de PDF. */
class Atelier(
    private val contexte: Context,
    val portee: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    coffre: Coffre = Coffre(contexte),
    http: Http = HttpJava("Scanface (Android)"),
    val fichiers: Fichiers = Fichiers(),
    val lecteur: LecteurPdf = LecteurAndroid(contexte),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val planifier: () -> Unit = { EnvoiDeFond.planifier(contexte) },
    val aujourdhui: () -> LocalDate = LocalDate::now,
    private val numeriseur: Numeriseur = NumeriseurAndroid(contexte),
    val appareil: AppareilPhoto = AppareilCameraX(numeriseur),
    texte: LecteurDeTexte = Tesseract(contexte),
) {
    val reglages = Reglages(contexte)
    val depot = Depot(File(contexte.filesDir, "papiers"))
    val pilote = PiloteConnexion(coffre, http, portee, unSeulCompte = true, io = io)
    private val titres = TitresDonnes(File(contexte.filesDir, "titres.json"))
    private val lectures = Lectures(depot, lecteur, texte, aujourdhui, io) { titres.tous }
    val ranges = Ranges(File(contexte.filesDir, "accueil.json"), fichiers, { pilote.compte }, aujourdhui, io)
    val expediteur = Expediteur(depot, fichiers, { pilote.compte }, io, lectures::lire) { arrivee ->
        if (pilote.compte != null) titres.retenir(arrivee.papier)
        ranges.noter(Range(arrivee.papier.dossierFinal, arrivee.nom), ailleurs = arrivee.papier.bouton !in setOf(Bouton.FACTURES, Bouton.GARANTIES))
    }

    private val refus = Channel<Refus>(Channel.CONFLATED)

    /** Pourquoi le dernier fichier reçu a été refusé, à annoncer une fois. */
    val importRefuse: Flow<Refus> = refus.receiveAsFlow()

    /** Un PDF est en train d'être copié : depuis un autre serveur, cela peut prendre un moment. */
    var importEnCours by mutableStateOf(false)
        private set

    /** Une photo vient d'être prise, et n'est pas encore un papier. */
    var scanEnCours by mutableStateOf(false)
        private set

    /** Le papier de l'accueil en train d'être pris dans le Nextcloud, pour l'ouvrir. */
    var ouverture by mutableStateOf<Range?>(null)
        private set

    init {
        // Chaque papier qui arrive est lu ; et, à l'ouverture, celui qui ne l'avait pas été jusqu'au bout.
        portee.launch {
            depot.papiers.collect { papiers -> papiers.lastOrNull { it.lecture == Lecture.A_FAIRE }?.let { lectures.lire(it.id) } }
        }
        // Connexion faite ou refaite : ce qui attendait peut partir.
        portee.launch {
            var avant = pilote.compte
            pilote.comptes.drop(1).collect {
                val compte = it.firstOrNull()
                if (compte == null || avant?.memeCompte(compte) == false) {
                    ranges.oublier()
                    titres.oublier()
                    withContext(io) { effacerLesOuverts() }
                }
                avant = compte ?: avant
                if (compte != null) {
                    expediteur.connexionRefaite()
                    ranges.signaler()
                    envoyer()
                }
            }
        }
    }

    /** Relit dans le Nextcloud ce que montre l'accueil. */
    suspend fun revoir() {
        val dossiers = reglages.boutons.associate { it.id to it.dossier }
        ranges.revoir(dossiers.getValue(Bouton.FACTURES), dossiers.getValue(Bouton.GARANTIES))
    }

    /** Prend un papier rangé dans le Nextcloud, pour le lecteur de PDF du téléphone. Null si un autre est déjà en route. */
    suspend fun prendre(papier: Range): Resultat<File>? {
        if (ouverture != null) return null
        ouverture = papier
        try {
            return withContext(io) {
                effacerLesOuverts()
                val ident = pilote.compte ?: return@withContext Resultat.Rate(Panne.IDENTIFIANTS_REFUSES)
                val copie = File(LecteurDuTelephone.dossier(contexte).apply { mkdirs() }, papier.nom)
                when (val r = fichiers.telecharger(ident, papier.dossier, papier.nom, copie)) {
                    is Resultat.Rate -> r
                    is Resultat.Reussi -> Resultat.Reussi(copie)
                }
            }
        } finally {
            ouverture = null
        }
    }

    private fun effacerLesOuverts() {
        LecteurDuTelephone.dossier(contexte).deleteRecursively()
    }

    /** L'app revient à l'écran : ce qui attend part, la copie du papier ouvert s'efface, et l'accueil se relit. */
    fun revenir() {
        envoyer()
        // Sur-le-champ : plus tard, ce serait peut-être la copie suivante.
        if (ouverture == null) effacerLesOuverts()
        ranges.signaler()
    }

    /** Garde ce qui est tapé sur « Vérifier » pendant qu'on refait la photo. Un téléphone plein n'y change rien : le papier, lui, est déjà écrit. */
    fun retenir(papier: Papier) {
        depot.modifier(papier.id) { garde ->
            // La lecture a pu finir entre-temps : elle reste, sauf là où l'utilisateur a tapé.
            papier.copy(
                titre = if (papier.titreTape) papier.titre else garde.titre, date = if (papier.dateTapee) papier.date else garde.date,
            ).avecLectureDe(garde)
        }
    }

    /**
     * Lance l'envoi de ce qui attend. Android en est chargé d'abord, au cas où l'app serait fermée en
     * route ; puis l'app s'y met elle-même, tout de suite.
     */
    fun envoyer() {
        if (depot.papiers.value.none { it.etat == Etat.EN_ATTENTE }) return
        planifier()
        portee.launch { expediteur.envoyerTout() }
    }

    /** « Envoyer » : le papier est gardé tel que l'utilisateur l'a validé, puis part. Faux si le téléphone n'a pas pu l'écrire. */
    suspend fun ranger(papier: Papier): Boolean {
        // Corrigé sous un autre nom : ce qui a pu arriver sous l'ancien ne compte plus.
        val garde = depot.papier(papier.id)
        val memeNom = garde?.let { it.dossierFinal == papier.dossierFinal && it.nomDuFichier == papier.nomDuFichier } == true
        val pret = papier.copy(etat = Etat.EN_ATTENTE, envoiIncertain = papier.envoiIncertain && memeNom).avecLectureDe(garde ?: papier)
        try {
            withContext(io) { depot.enregistrer(pret) }
        } catch (_: IOException) {
            return false
        }
        reglages.retenirChoix(papier.bouton, papier.dossier)
        expediteur.remettre()
        envoyer()
        return true
    }

    /** Les dossiers que contient [dossier] sur le Nextcloud. */
    suspend fun dossiers(dossier: String): Resultat<List<String>> = withContext(io) {
        pilote.compte?.let { fichiers.dossiers(it, dossier) } ?: Resultat.Rate(Panne.IDENTIFIANTS_REFUSES)
    }

    /** La première page d'un papier, en image. */
    suspend fun vignette(id: String, largeur: Int): Bitmap? = withContext(io) { lecteur.vignette(depot.pdf(id), largeur) }

    /** La même, assez fine pour juger si le papier se lit bien. Null si elle ne se dessine pas. */
    suspend fun enGrand(id: String): Bitmap? = withContext(io) {
        try {
            lecteur.image(depot.pdf(id), Lectures.POINTS)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /**
     * Copie le PDF choisi ou partagé, puis l'ouvre sur « Vérifier ». L'original n'est ni modifié ni effacé.
     * [remplace] : le papier dont on change le PDF ; il garde son dossier, et ce qui y a été tapé.
     */
    fun importer(adresse: Uri, remplace: Papier? = null) {
        portee.launch {
            importEnCours = true
            try {
                withContext(io) { copier(adresse, remplace) }
                if (remplace != null) depot.retirer(remplace.id)
            } catch (e: FichierRefuse) {
                refus.trySend(e.refus)
            } finally {
                importEnCours = false
            }
        }
    }

    /**
     * Fait un PDF de la [photo], puis l'ouvre sur « Vérifier ». Le travail continue même si l'écran se ferme.
     * [photo] : null si elle a raté. [remplace] : le papier dont on refait la photo ; il reste tant que la nouvelle n'est pas écrite.
     */
    fun scanner(photo: Photo?, remplace: Papier? = null) {
        if (photo == null) {
            refus.trySend(Refus.PHOTO_RATEE)
            return
        }
        if (scanEnCours) return
        scanEnCours = true
        portee.launch {
            try {
                withContext(io) {
                    val scan = numeriseur.scanner(photo)
                    depot.ajouter(scan.pdf.inputStream()) { _, id ->
                        (remplace?.aRelire(aujourdhui()) ?: nouveau(id, "", 1)).copy(id = id, nomDOrigine = "", pages = 1, photo = true, pageTrouvee = scan.pageTrouvee)
                    }
                }
                if (remplace != null) depot.retirer(remplace.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                refus.trySend(if (e.telephonePlein()) Refus.PLUS_DE_PLACE else Refus.PHOTO_RATEE)
            } catch (_: OutOfMemoryError) {
                refus.trySend(Refus.PHOTO_RATEE)
            } catch (_: LinkageError) {
                refus.trySend(Refus.PHOTO_RATEE) // Téléphone sans la bonne version des bibliothèques.
            } finally {
                scanEnCours = false
            }
        }
    }

    /** Un papier qui arrive, avec le dernier choix de « Ranger dans ». */
    private fun nouveau(id: String, nom: String, pages: Int): Papier {
        val choix = reglages.dernierChoix()
        return Papier(id, "", aujourdhui(), choix.dossier, choix.id, nom, pages, Etat.A_VERIFIER, System.currentTimeMillis(), mois = choix.mois, lecture = Lecture.A_FAIRE)
    }

    private fun Throwable.telephonePlein() = generateSequence(this) { it.cause }.take(8).any { it is ErrnoException && it.errno == OsConstants.ENOSPC }

    private fun copier(adresse: Uri, remplace: Papier?): Papier {
        // Seulement ce qu'une autre app prête : jamais un chemin de fichier, qui pourrait viser les fichiers de Scanface.
        if (adresse.scheme != ContentResolver.SCHEME_CONTENT) throw FichierRefuse(Refus.ILLISIBLE)
        try {
            val source = contexte.contentResolver.openInputStream(adresse) ?: throw FichierRefuse(Refus.ILLISIBLE)
            return source.use { flux ->
                depot.ajouter(flux) { copie, id ->
                    val pages = lecteur.pages(copie)
                    val nom = nomDe(adresse)
                    (remplace?.aRelire(aujourdhui()) ?: nouveau(id, nom, pages)).copy(id = id, nomDOrigine = nom, pages = pages, photo = false, pageTrouvee = true)
                }
            }
        } catch (e: IOException) {
            throw FichierRefuse(if (e.telephonePlein()) Refus.PLUS_DE_PLACE else Refus.ILLISIBLE)
        } catch (_: SecurityException) {
            throw FichierRefuse(Refus.ILLISIBLE)
        }
    }

    private fun nomDe(adresse: Uri): String = try {
        contexte.contentResolver.query(adresse, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Exception) {
        null // Une app qui ne sait pas dire le nom du fichier ne doit pas empêcher de le ranger.
    }.orEmpty()
}
