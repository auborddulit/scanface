package io.github.auborddulit.scanface.nextcloud

import io.github.auborddulit.kit.nextcloud.Identifiants
import java.io.File
import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Ce que contient un dossier : les noms de ses dossiers et de ses PDF, sans ce qui est caché. */
class Contenu(val dossiers: List<String>, val pdf: List<String>)

/**
 * Les fichiers du Nextcloud, par WebDAV. L'app y crée des dossiers et y ajoute des fichiers ; elle ne
 * supprime, ne déplace et ne remplace jamais rien (règle 3).
 * Un dossier s'écrit « Maison/Travaux », depuis la racine des fichiers ; la racine est « ».
 */
class Fichiers(private val dav: Dav = Dav()) {
    @Volatile private var racine: Pair<Identifiants, HttpUrl>? = null

    /** Les dossiers que contient [dossier], par ordre alphabétique, sans les dossiers cachés. */
    fun dossiers(ident: Identifiants, dossier: String): Resultat<List<String>> = tenter {
        val ici = adresse(ident, morceaux(dossier), dossier = true)
        proprietes(ident, ici, 1)?.filter { it.dossier && it.chemin.size > ici.chemin().size }
            ?.map { it.chemin.last() }?.filterNot { it.startsWith(".") }?.sortedWith(String.CASE_INSENSITIVE_ORDER)
            ?: throw EchecDav(Panne.AUTRE)
    }

    /** Les dossiers et les PDF que contient [dossier]. Un dossier qui n'existe pas encore est vide. */
    fun contenu(ident: Identifiants, dossier: String): Resultat<Contenu> = tenter {
        val ici = adresse(ident, morceaux(dossier), dossier = true)
        val (dossiers, autres) = proprietes(ident, ici, 1).orEmpty().filter { it.chemin.size > ici.chemin().size && !it.chemin.last().startsWith(".") }
            .partition { it.dossier }
        Contenu(dossiers.map { it.chemin.last() }, autres.map { it.chemin.last() }.filter { it.endsWith(".pdf", ignoreCase = true) })
    }

    /** Vrai si le fichier [nom] est toujours dans [dossier]. */
    fun existe(ident: Identifiants, dossier: String, nom: String): Resultat<Boolean> = tenter {
        proprietes(ident, adresse(ident, morceaux(dossier) + nom, dossier = false), 0) != null
    }

    /** Copie le fichier [nom] de [dossier] dans [vers], en entier ou pas du tout. */
    fun telecharger(ident: Identifiants, dossier: String, nom: String, vers: File): Resultat<Unit> = tenter {
        var entier = false
        try {
            dav.demander(ident, "GET", adresse(ident, morceaux(dossier) + nom, dossier = false)) { r, _ ->
                if (r.code == 404) throw EchecDav(Panne.ABSENT)
                if (r.code != 200) throw EchecDav(Panne.AUTRE)
                copier(r, vers)
            }
            entier = true
        } finally {
            if (!entier) vers.delete()
        }
    }

    /** Une lecture qui rate vient du réseau, une écriture qui rate vient du téléphone. */
    private fun copier(r: Response, vers: File) {
        val source = r.body.byteStream()
        val tampon = ByteArray(64 * 1024)
        val sortie = surLeTelephone { vers.outputStream() }
        sortie.use {
            while (true) {
                val lus = source.read(tampon)
                if (lus < 0) break
                surLeTelephone { sortie.write(tampon, 0, lus) }
            }
        }
    }

    private fun <T> surLeTelephone(ecrire: () -> T): T = try {
        ecrire()
    } catch (_: IOException) {
        throw EchecDav(Panne.TELEPHONE_PLEIN)
    }

    /**
     * Range [fichier] dans [dossier], créé au besoin, sous le nom [nom] (« Facture EDF 2027-01-12.pdf »).
     * Un fichier déjà là n'est jamais remplacé : le nouveau prend un numéro. Rend le nom sous lequel il est rangé.
     *
     * [incertain] : un envoi précédent de ce papier est peut-être arrivé sans que le téléphone l'apprenne. Alors, et
     * alors seulement, un fichier du même nom et de même contenu est ce papier : il n'est pas rangé une deuxième fois.
     * [avantEnvoi] est appelé juste avant que le fichier parte.
     */
    fun ranger(
        ident: Identifiants, dossier: String, nom: String, fichier: File, incertain: Boolean = false, avantEnvoi: () -> Unit = {},
    ): Resultat<String> = tenter {
        val chemin = morceaux(dossier)
        var doute = incertain
        creer(ident, chemin)
        for (numero in 1..NUMEROS) {
            val essai = if (numero == 1) nom else numerote(nom, numero)
            val ici = adresse(ident, chemin + essai, dossier = false)
            // Deux protections valent mieux qu'une : l'app regarde d'abord si le nom est libre, et le serveur refuse
            // d'écrire si un fichier est apparu entre-temps (« If-None-Match: * », qu'un intermédiaire pourrait perdre).
            if (proprietes(ident, ici, 0) == null) {
                avantEnvoi()
                val passages = Dav.Passages()
                val code = dav.demander(ident, "PUT", ici, mapOf("If-None-Match" to "*"), fichier.asRequestBody(PDF), passages) { r, _ -> r.code }
                if (code == 201 || code == 204) return@tenter essai
                if (code != 412) throw EchecDav(Panne.AUTRE)
                // Parti deux fois : le fichier qui occupe ce nom est sans doute le premier passage.
                if (passages.nombre > 1) doute = true
            }
            if (doute && identique(ident, ici, fichier)) return@tenter essai
        }
        throw EchecDav(Panne.AUTRE)
    }

    private fun identique(ident: Identifiants, ici: HttpUrl, fichier: File): Boolean =
        dav.demander(ident, "GET", ici, mapOf("Accept-Encoding" to "identity")) { r, _ ->
            val taille = r.body.contentLength()
            if (r.code != 200 || (taille >= 0 && taille != fichier.length())) return@demander false
            fichier.inputStream().buffered().use { a -> memeContenu(a, r.body.byteStream().buffered()) }
        }

    private fun memeContenu(a: java.io.InputStream, b: java.io.InputStream): Boolean {
        while (true) {
            val octet = a.read()
            if (octet != b.read()) return false
            if (octet < 0) return true
        }
    }

    /** Crée les dossiers qui manquent, du plus haut au plus bas, sans rien demander pour ceux qui existent. */
    private fun creer(ident: Identifiants, chemin: List<String>) {
        var existants = chemin.size
        while (existants > 0 && proprietes(ident, adresse(ident, chemin.take(existants), dossier = true), 0) == null) existants--
        for (n in existants + 1..chemin.size) {
            val code = dav.demander(ident, "MKCOL", adresse(ident, chemin.take(n), dossier = true)) { r, _ -> r.code }
            // 405 : il vient d'être créé par ailleurs, ce qui convient aussi.
            if (code != 201 && code != 405) throw EchecDav(Panne.AUTRE)
        }
    }

    private class Entree(val chemin: List<String>, val dossier: Boolean)

    /** Ce qu'il y a à cette adresse ([profondeur] 0) et dedans (1). Null si elle n'existe pas. */
    private fun proprietes(ident: Identifiants, ici: HttpUrl, profondeur: Int): List<Entree>? =
        dav.demander(ident, "PROPFIND", ici, mapOf("Depth" to "$profondeur"), TYPE.toRequestBody(XML)) { r, cible ->
            if (r.code == 404) null else reponses(r).mapNotNull { (lien, lues) ->
                val lieu = cible.resolve(lien) ?: return@mapNotNull null
                Entree(lieu.chemin(), lues.any { it.nom == "resourcetype" && it.enfant("collection") != null })
            }
        }

    /** Chaque élément de la réponse : son lien, et les propriétés que le serveur a su donner. */
    private fun reponses(r: Response): List<Pair<String, List<Noeud>>> {
        if (r.code != 207) throw EchecDav(Panne.AUTRE)
        val source = r.body.source()
        if (source.request(REPONSE_MAX + 1)) throw EchecDav(Panne.AUTRE)
        val xml = lireXml(source.buffer.readUtf8())?.takeIf { it.espace == DAV && it.nom == "multistatus" } ?: throw EchecDav(Panne.AUTRE)
        return xml.enfants("response").mapNotNull { e ->
            val lien = e.enfant("href")?.texte?.trim() ?: return@mapNotNull null
            lien to e.enfants("propstat").filter { " 200" in it.enfant("status")?.texte.orEmpty() }.flatMap { it.enfant("prop")?.enfants.orEmpty() }
        }
    }

    private fun adresse(ident: Identifiants, chemin: List<String>, dossier: Boolean): HttpUrl {
        val constructeur = racine(ident).newBuilder()
        chemin.forEach { constructeur.addPathSegment(sur(it)) }
        if (dossier) constructeur.addPathSegment("")
        return constructeur.build()
    }

    /** Un nom ne peut pas faire remonter ni descendre dans d'autres dossiers. */
    private fun sur(nom: String): String = nom.takeIf { it.isNotBlank() && it != "." && it != ".." && '/' !in it } ?: throw EchecDav(Panne.AUTRE)

    private fun morceaux(dossier: String) = dossier.split('/').filter { it.isNotBlank() }

    private fun HttpUrl.chemin() = pathSegments.filter { it.isNotEmpty() }

    /**
     * L'adresse des fichiers du compte : « …/remote.php/dav/files/<compte> ». Le nom du compte est demandé au
     * serveur : ce n'est pas toujours celui avec lequel on se connecte (une adresse mail, par exemple).
     */
    private fun racine(ident: Identifiants): HttpUrl {
        racine?.let { (pour, adresse) -> if (pour == ident) return adresse }
        val base = "${ident.serveur}/remote.php/dav/".toHttpUrl()
        val qui = dav.demander(ident, "PROPFIND", base, mapOf("Depth" to "0"), QUI.toRequestBody(XML)) { r, cible ->
            reponses(r).flatMap { it.second }.firstOrNull { it.nom == "current-user-principal" }
                ?.enfant("href")?.texte?.trim()?.let { cible.resolve(it) }?.chemin()?.lastOrNull()
        } ?: throw EchecDav(Panne.AUTRE)
        return base.newBuilder().setPathSegment(base.pathSize - 1, "files").addPathSegment(qui).build().also { racine = ident to it }
    }

    private fun <T> tenter(travail: () -> T): Resultat<T> = try {
        Resultat.Reussi(travail())
    } catch (e: EchecDav) {
        Resultat.Rate(e.panne)
    }

    companion object {
        private const val NUMEROS = 99
        private const val REPONSE_MAX = 8L * 1024 * 1024
        private val PDF = "application/pdf".toMediaType()
        private val XML = "application/xml; charset=utf-8".toMediaType()
        private const val TYPE = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/></d:prop></d:propfind>"""
        private const val QUI = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:current-user-principal/></d:prop></d:propfind>"""

        /** « Facture EDF 2027-01-12.pdf » → « Facture EDF 2027-01-12 (2).pdf ». */
        fun numerote(nom: String, numero: Int): String = "${nom.removeSuffix(".pdf")} ($numero).pdf"
    }
}
