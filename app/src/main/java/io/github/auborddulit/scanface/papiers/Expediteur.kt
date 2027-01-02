package io.github.auborddulit.scanface.papiers

import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.scanface.nextcloud.Fichiers
import io.github.auborddulit.scanface.nextcloud.Panne
import io.github.auborddulit.scanface.nextcloud.Resultat
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Un papier bien arrivé, et le nom sous lequel il est rangé. */
class Arrivee(val papier: Papier, val nom: String) {
    val renomme: Boolean get() = nom != papier.nomDuFichier
}

/** Ce qui reste après une tournée d'envoi. */
enum class Bilan {
    TOUT_EST_PARTI,

    /** Il en reste : réessayer plus tard. */
    A_REPRENDRE,

    /** Personne n'est connecté, ou le serveur refuse : seul l'utilisateur peut y faire quelque chose. */
    CONNEXION_A_REFAIRE,
}

/**
 * Envoie les papiers en attente, un par un. Une seule tournée à la fois, qu'elle vienne de l'écran ou du
 * travail de fond. Un papier n'est effacé du téléphone qu'une fois sa réception confirmée (règle 3).
 */
class Expediteur(
    private val depot: Depot,
    private val fichiers: Fichiers,
    private val compte: () -> Identifiants?,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Finit de lire un papier photographié : le texte doit être dans son PDF avant qu'il parte. */
    private val lire: suspend (id: String) -> Unit = {},
    /** Un papier est arrivé, même si l'app est fermée. */
    private val onArrivee: (Arrivee) -> Unit = {},
) {
    private val tournee = Mutex()
    private val arrivees = Channel<Arrivee>(Channel.CONFLATED)
    private val _enCours = MutableStateFlow<String?>(null)
    private val _pannes = MutableStateFlow<Map<String, Panne>>(emptyMap())
    private val _refuse = MutableStateFlow(false)

    /** Le papier en train de partir. */
    val enCours: StateFlow<String?> = _enCours

    /** Pourquoi un papier n'est pas parti, au dernier essai. */
    val pannes: StateFlow<Map<String, Panne>> = _pannes

    /** Le serveur n'accepte plus le mot de passe d'application. */
    val refuse: StateFlow<Boolean> = _refuse

    /** Le dernier papier arrivé, à annoncer une fois. */
    val arrivee: Flow<Arrivee> = arrivees.receiveAsFlow()

    /** Le papier que l'utilisateur est en train de corriger : il ne part pas pendant ce temps. */
    @Volatile var misDeCote: String? = null
        private set

    /** Met un papier en attente de côté, pour le corriger. Faux s'il est en train de partir, ou déjà parti. */
    fun mettreDeCote(id: String): Boolean = entreDeuxTournees(id) { misDeCote = id }

    /** Efface un papier pas encore envoyé. Faux s'il est en train de partir, ou déjà parti. */
    fun supprimer(id: String): Boolean = entreDeuxTournees(id) {
        depot.retirer(id)
        _pannes.value -= id
    }

    private fun entreDeuxTournees(id: String, action: () -> Unit): Boolean {
        if (!tournee.tryLock()) return false
        try {
            if (depot.papier(id) == null) return false
            action()
            return true
        } finally {
            tournee.unlock()
        }
    }

    fun remettre() {
        misDeCote = null
    }

    fun connexionRefaite() {
        _refuse.value = false
    }

    /** Attend que le papier [id] soit parti, et rend null ; ou, s'il n'a pas pu partir, pourquoi. */
    suspend fun raisonDAttente(id: String): Panne? =
        combine(depot.papiers, _pannes) { papiers, pannes -> papiers.none { it.id == id } to pannes[id] }.first { (parti, panne) -> parti || panne != null }
            .let { (parti, panne) -> panne.takeUnless { parti } }

    suspend fun envoyerTout(): Bilan = tournee.withLock {
        val vus = mutableSetOf<String>()
        while (true) {
            // Relu à chaque tour : un papier a pu s'ajouter, ou être supprimé, entre-temps.
            val suivant = enAttente().firstOrNull { it.id !in vus } ?: break
            vus += suivant.id
            val ident = compte() ?: return Bilan.CONNEXION_A_REFAIRE
            val papier = lu(suivant) ?: continue
            val panne = envoyer(ident, papier) ?: continue
            _pannes.value += papier.id to panne
            when (panne) {
                Panne.IDENTIFIANTS_REFUSES -> {
                    _refuse.value = true
                    return Bilan.CONNEXION_A_REFAIRE
                }
                // Les suivants auraient le même sort.
                Panne.SANS_RESEAU, Panne.SERVEUR_MUET, Panne.CERTIFICAT_REFUSE -> {
                    _pannes.value += enAttente().associate { it.id to panne }
                    return Bilan.A_REPRENDRE
                }
                // Celui-ci seulement : un dossier qui refuse n'empêche pas les autres de partir.
                else -> Unit
            }
        }
        if (enAttente().isEmpty()) Bilan.TOUT_EST_PARTI else Bilan.A_REPRENDRE
    }

    private suspend fun lu(papier: Papier): Papier? {
        if (!papier.photo || papier.lecture != Lecture.A_FAIRE) return papier // un PDF importé part tel quel, sans attendre
        _enCours.value = papier.id
        try {
            lire(papier.id)
        } finally {
            _enCours.value = null
        }
        return depot.papier(papier.id)
    }

    private fun enAttente() = depot.papiers.value.filter { it.etat == Etat.EN_ATTENTE && it.id != misDeCote }

    private fun noter(papier: Papier, incertain: Boolean) {
        if (depot.papier(papier.id)?.envoiIncertain == incertain) return
        try {
            depot.enregistrer(papier.copy(envoiIncertain = incertain))
        } catch (_: IOException) {
            // Téléphone plein : mieux vaut un doublon possible qu'un papier qui ne part pas.
        }
    }

    /** Un envoi commencé va à son terme : sinon, le papier serait arrivé sans que l'app le sache. */
    private suspend fun envoyer(ident: Identifiants, papier: Papier): Panne? = withContext(NonCancellable + io) {
        _enCours.value = papier.id
        try {
            val resultat = fichiers.ranger(
                ident, papier.dossierFinal, papier.nomDuFichier, depot.pdf(papier.id), papier.envoiIncertain,
                avantEnvoi = { noter(papier, incertain = true) },
            )
            when (val r = resultat) {
                is Resultat.Rate -> {
                    // Un refus net : rien n'est arrivé. Sinon, le doute reste noté, même si l'app se ferme.
                    if (r.panne != Panne.SERVEUR_MUET && r.panne != Panne.AUTRE) noter(papier, papier.envoiIncertain)
                    r.panne
                }
                is Resultat.Reussi -> {
                    depot.retirer(papier.id)
                    _pannes.value -= papier.id
                    val arrivee = Arrivee(papier, r.valeur)
                    onArrivee(arrivee)
                    arrivees.trySend(arrivee)
                    null
                }
            }
        } finally {
            _enCours.value = null
        }
    }
}
