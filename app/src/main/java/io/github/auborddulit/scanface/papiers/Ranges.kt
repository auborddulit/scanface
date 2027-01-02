package io.github.auborddulit.scanface.papiers

import android.util.AtomicFile
import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.scanface.nextcloud.Contenu
import io.github.auborddulit.scanface.nextcloud.Fichiers
import io.github.auborddulit.scanface.nextcloud.Panne
import io.github.auborddulit.scanface.nextcloud.Resultat
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Un papier déjà dans le Nextcloud : son dossier, « Factures/2027-01 », et son nom, « Facture EDF 2027-01-12.pdf ». */
data class Range(val dossier: String, val nom: String) {
    private val lu = NOM.matchEntire(nom)

    /** La date écrite dans le nom. Null pour un fichier que Scanface n'a pas nommé. */
    val date: LocalDate? = lu?.let {
        try {
            LocalDate.parse(it.groupValues[2])
        } catch (_: DateTimeException) {
            null
        }
    }

    /** « Facture EDF », ou « Facture EDF (2) ». Sans titre, le nom du fichier. */
    val titre: String = nom.dropLast(SUFFIXE).let { entier ->
        if (date == null || lu == null || lu.groupValues[1].isBlank()) entier else lu.groupValues[1].trim() + lu.groupValues[3]
    }

    /** Rien d'un papier ne va dans un journal (règle 4). */
    override fun toString() = "Range(…)"

    private companion object {
        const val SUFFIXE = 4 // « .pdf »
        val NOM = Regex("""(.*?)(\d{4}-\d{2}-\d{2})( \(\d+\))?\.pdf""", RegexOption.IGNORE_CASE)
    }
}

/**
 * Ce que l'accueil montre du Nextcloud. [factures] : celles de [mois]. [autres] : les derniers papiers envoyés
 * ailleurs que dans « Factures » et « Garanties », le plus récent d'abord. [vuLe] : quand le Nextcloud a répondu, ou null.
 */
data class VueDuNextcloud(
    val factures: List<Range> = emptyList(),
    val garanties: List<Range> = emptyList(),
    val autres: List<Range> = emptyList(),
    val mois: YearMonth? = null,
    val vuLe: Long? = null,
) {
    override fun toString() = "VueDuNextcloud(…)"
}

/**
 * Les papiers déjà rangés, lus dans le Nextcloud. La dernière liste vue est gardée dans [memoire], pour l'accueil
 * sans réseau : des noms de fichiers seulement, effacés à la déconnexion.
 *
 * Les dossiers choisis avec « Autre… » contiennent bien d'autres fichiers : l'app retient donc elle-même ce
 * qu'elle y a envoyé, et vérifie que c'est toujours là.
 */
class Ranges(
    private val memoire: File,
    private val fichiers: Fichiers,
    private val compte: () -> Identifiants?,
    private val aujourdhui: () -> LocalDate = LocalDate::now,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val maintenant: () -> Long = System::currentTimeMillis,
) {
    private val tour = Mutex()
    private val _vue = MutableStateFlow(relire())
    private val _panne = MutableStateFlow<Panne?>(null)
    private val _aRevoir = MutableStateFlow(0)

    val vue: StateFlow<VueDuNextcloud> = _vue

    /** Pourquoi la liste affichée n'est pas celle d'à l'instant. */
    val panne: StateFlow<Panne?> = _panne

    /** Change quand la liste a pu changer : l'accueil, s'il est affiché, la redemande. */
    val aRevoir: StateFlow<Int> = _aRevoir

    @Synchronized
    fun signaler() {
        _aRevoir.value++
    }

    /** Un papier vient d'arriver. [ailleurs] : ni dans « Factures », ni dans « Garanties ». */
    fun noter(papier: Range, ailleurs: Boolean) {
        if (ailleurs) changer { v -> v.copy(autres = (listOf(papier) + (v.autres - papier)).take(RETENUS)) }
        signaler()
    }

    /** L'utilisateur s'est déconnecté : plus rien de son Nextcloud ne reste ici. */
    @Synchronized
    fun oublier() {
        _vue.value = VueDuNextcloud()
        _panne.value = null
        AtomicFile(memoire).delete()
    }

    /** Relit le Nextcloud. Ce qui ne peut pas être lu garde son ancien contenu, et [panne] dit pourquoi. */
    suspend fun revoir(dossierFactures: String, dossierGaranties: String) = withContext(io) {
        tour.withLock {
            val ident = compte() ?: return@withLock
            val mois = YearMonth.from(aujourdhui())
            val factures = facturesDu(mois, ident, dossierFactures)
            val garanties = if (factures.perdu()) factures else dernieres(ident, dossierGaranties)
            val disparus = if (garanties.perdu()) garanties else disparus(ident)
            if (compte() != ident) return@withLock // déconnecté entre-temps : ne rien garder
            val pannes = listOf(factures, garanties, disparus).mapNotNull { (it as? Resultat.Rate)?.panne }
            changer { v ->
                v.copy(
                    factures = factures.ou(if (v.mois == mois) v.factures else emptyList()),
                    garanties = garanties.ou(v.garanties),
                    autres = v.autres - disparus.ou(emptyList()).toSet(),
                    mois = if (factures is Resultat.Reussi) mois else v.mois,
                    vuLe = if (pannes.isEmpty()) maintenant() else v.vuLe,
                )
            }
            _panne.value = pannes.firstOrNull()
        }
    }

    private fun <T> Resultat<T>.ou(sinon: T): T = if (this is Resultat.Reussi) valeur else sinon

    /** Une panne qui vaut pour tout le serveur : inutile de continuer à demander. */
    private fun Resultat<*>.perdu() = this is Resultat.Rate &&
        panne in setOf(Panne.SANS_RESEAU, Panne.SERVEUR_MUET, Panne.CERTIFICAT_REFUSE, Panne.IDENTIFIANTS_REFUSES)

    /** Ce que contient le dossier de départ d'un bouton, et ses dossiers du mois, quelle que soit la forme de leur nom. */
    private class Base(val papiers: List<Range>, val mois: Map<YearMonth, List<String>>)

    private fun ouvrir(ident: Identifiants, dossier: String): Resultat<Base> = when (val r = fichiers.contenu(ident, dossier)) {
        is Resultat.Rate -> r
        is Resultat.Reussi -> Resultat.Reussi(
            Base(
                r.valeur.dans(dossier),
                r.valeur.dossiers.mapNotNull { nom -> DossierMois.moisDe(nom)?.let { it to listOf(dossier, nom).filter(String::isNotEmpty).joinToString("/") } }
                    .groupBy({ it.first }, { it.second }),
            ),
        )
    }

    private fun Contenu.dans(dossier: String) = pdf.map { Range(dossier, it) }

    private fun facturesDu(mois: YearMonth, ident: Identifiants, dossier: String): Resultat<List<Range>> {
        val base = when (val r = ouvrir(ident, dossier)) {
            is Resultat.Rate -> return r
            is Resultat.Reussi -> r.valeur
        }
        val trouves = base.papiers.filter { p -> p.date?.let(YearMonth::from) == mois }.toMutableList()
        for (chemin in base.mois[mois].orEmpty()) {
            when (val r = fichiers.contenu(ident, chemin)) {
                is Resultat.Rate -> return r
                is Resultat.Reussi -> trouves += r.valeur.dans(chemin)
            }
        }
        return Resultat.Reussi(trouves.recents { null })
    }

    /** Les derniers papiers d'un dossier : les mois sont ouverts du plus récent au plus ancien, et seulement ce qu'il faut. */
    private fun dernieres(ident: Identifiants, dossier: String): Resultat<List<Range>> {
        val base = when (val r = ouvrir(ident, dossier)) {
            is Resultat.Rate -> return r
            is Resultat.Reussi -> r.valeur
        }
        val rangs = mutableMapOf<Range, LocalDate?>()
        for ((mois, chemins) in base.mois.entries.sortedByDescending { it.key }.take(MOIS_OUVERTS)) {
            for (chemin in chemins) {
                when (val r = fichiers.contenu(ident, chemin)) {
                    is Resultat.Rate -> return r
                    is Resultat.Reussi -> r.valeur.dans(chemin).associateWithTo(rangs) { mois.atDay(1) }
                }
            }
            if (rangs.size >= MONTRES) break
        }
        return Resultat.Reussi((rangs.keys + base.papiers).toList().recents { rangs[it] }.take(MONTRES))
    }

    /** Du plus récent au plus ancien. [sinon] : la date d'un papier dont le nom n'en a pas. */
    private fun List<Range>.recents(sinon: (Range) -> LocalDate?) =
        sortedWith(compareByDescending<Range> { it.date ?: sinon(it) ?: LocalDate.MIN }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.nom })

    /** Parmi les papiers envoyés ailleurs, ceux qui n'y sont plus. S'arrête dès qu'il y en a assez à montrer. */
    private fun disparus(ident: Identifiants): Resultat<List<Range>> {
        val absents = mutableListOf<Range>()
        var presents = 0
        for (papier in _vue.value.autres) {
            when (val r = fichiers.existe(ident, papier.dossier, papier.nom)) {
                is Resultat.Rate -> if (r.perdu()) return r else presents++
                is Resultat.Reussi -> if (r.valeur) presents++ else absents += papier
            }
            if (presents == MONTRES) break
        }
        return Resultat.Reussi(absents)
    }

    @Synchronized
    private fun changer(nouvelle: (VueDuNextcloud) -> VueDuNextcloud) {
        _vue.value = nouvelle(_vue.value)
        val fichier = AtomicFile(memoire)
        try {
            val sortie = fichier.startWrite()
            try {
                sortie.write(_vue.value.enJson().toByteArray())
                fichier.finishWrite(sortie)
            } catch (_: IOException) {
                fichier.failWrite(sortie)
            }
        } catch (_: IOException) {
            // Téléphone plein : la liste vaut jusqu'à la fermeture de l'app.
        }
    }

    private fun VueDuNextcloud.enJson() = JSONObject().put("factures", factures.enJson()).put("garanties", garanties.enJson())
        .put("autres", autres.enJson()).putOpt("mois", mois?.toString()).putOpt("vuLe", vuLe).toString()

    private fun List<Range>.enJson() = JSONArray(map { JSONObject().put("dossier", it.dossier).put("nom", it.nom) })

    private fun relire(): VueDuNextcloud = try {
        val j = JSONObject(AtomicFile(memoire).readFully().decodeToString())
        fun liste(cle: String) = j.getJSONArray(cle).let { l -> List(l.length()) { l.getJSONObject(it).run { Range(getString("dossier"), getString("nom")) } } }
        VueDuNextcloud(
            liste("factures"), liste("garanties"), liste("autres"),
            if (j.has("mois")) YearMonth.parse(j.getString("mois")) else null, if (j.has("vuLe")) j.getLong("vuLe") else null,
        )
    } catch (_: Exception) {
        VueDuNextcloud() // Jamais vue, ou abîmée : elle se relit dans le Nextcloud.
    }

    companion object {
        /** Combien de garanties et d'autres papiers l'accueil montre. */
        const val MONTRES = 3

        /** Plus que ce qui est montré : un papier supprimé du Nextcloud laisse sa place au précédent. */
        private const val RETENUS = 10

        /** Au plus tant de dossiers du mois ouverts à la recherche des dernières garanties. */
        private const val MOIS_OUVERTS = 12
    }
}
