package io.github.auborddulit.scanface.nextcloud

import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.kit.nextcloud.authBasic
import java.io.IOException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLPeerUnverifiedException
import okhttp3.ConnectionSpec
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response

/** Pourquoi le Nextcloud n'a pas répondu comme prévu. Le papier, lui, reste sur le téléphone. */
enum class Panne {
    SANS_RESEAU,
    SERVEUR_MUET,
    CERTIFICAT_REFUSE,

    /** Le mot de passe d'application n'est plus accepté : il faut se reconnecter. */
    IDENTIFIANTS_REFUSES,

    /** Le dossier n'accepte pas de nouveau fichier. */
    ACCES_REFUSE,
    PLUS_DE_PLACE,

    /** Le serveur n'accepte pas un fichier aussi gros. */
    TROP_GROS,

    /** Le fichier demandé n'est plus là. */
    ABSENT,

    /** Le fichier reçu ne tient pas sur le téléphone. */
    TELEPHONE_PLEIN,
    AUTRE,
}

/** Ce qui est demandé au Nextcloud réussit avec une valeur, ou rate avec une [Panne]. */
sealed interface Resultat<out T> {
    data class Reussi<T>(val valeur: T) : Resultat<T>
    data class Rate(val panne: Panne) : Resultat<Nothing>
}

/** Un échec, entre les fonctions de ce dossier seulement. */
internal class EchecDav(val panne: Panne) : Exception()

/**
 * Les demandes WebDAV au Nextcloud du compte (repris de Magnum P.A.). Le client HTTP du kit ne connaît
 * ni PROPFIND, ni MKCOL, ni l'envoi d'un fichier : d'où OkHttp.
 * - Toujours en https, avec vérification du certificat.
 * - Le mot de passe et les papiers ne partent que vers le serveur du compte : une redirection vers un
 *   autre serveur, ou vers une adresse non chiffrée, arrête tout.
 * - Rien n'est écrit dans un journal.
 */
class Dav(client: OkHttpClient = clientSur(), private val agent: String = "Scanface (Android)") {
    // OkHttp renvoie parfois de lui-même une demande dont la liaison a coupé : chaque passage est compté.
    private val client = client.newBuilder()
        .addNetworkInterceptor { it.request().tag(Passages::class.java)?.let { p -> p.nombre++ }; it.proceed(it.request()) }
        .build()

    /** Combien de fois une demande est vraiment partie vers le serveur. */
    internal class Passages {
        @Volatile var nombre = 0
    }

    /** Envoie une demande et donne la réponse à [lire]. Les refus qui valent pour tout le compte arrêtent tout. */
    internal fun <T> demander(
        ident: Identifiants, methode: String, adresse: HttpUrl,
        entetes: Map<String, String> = emptyMap(), corps: RequestBody? = null, passages: Passages? = null, lire: (Response, HttpUrl) -> T,
    ): T {
        val serveur = ident.serveur.toHttpUrl()
        var cible = adresse
        try {
            repeat(REDIRECTIONS + 1) {
                if (!cible.isHttps || cible.host != serveur.host || cible.port != serveur.port) throw EchecDav(Panne.AUTRE)
                val demande = Request.Builder().url(cible).method(methode, corps)
                entetes.forEach { (nom, valeur) -> demande.header(nom, valeur) }
                passages?.let { demande.tag(Passages::class.java, it) }
                demande.header("Authorization", authBasic(ident.utilisateur, ident.motDePasse)).header("User-Agent", agent)
                client.newCall(demande.build()).execute().use { reponse ->
                    when (reponse.code) {
                        301, 302, 303, 307, 308 ->
                            cible = reponse.header("Location")?.let { cible.resolve(it) } ?: throw EchecDav(Panne.AUTRE)
                        401 -> throw EchecDav(Panne.IDENTIFIANTS_REFUSES)
                        403 -> throw EchecDav(Panne.ACCES_REFUSE)
                        413 -> throw EchecDav(Panne.TROP_GROS)
                        // Trop de demandes, maintenance, ou serveur en panne derrière son portier : plus tard.
                        429, 502, 503, 504 -> throw EchecDav(Panne.SERVEUR_MUET)
                        507 -> throw EchecDav(Panne.PLUS_DE_PLACE)
                        else -> return lire(reponse, cible)
                    }
                }
            }
            throw EchecDav(Panne.AUTRE) // trop de redirections
        } catch (e: IOException) {
            throw EchecDav(panne(e))
        }
    }

    companion object {
        private const val REDIRECTIONS = 5

        /** Envoyer un gros PDF depuis un réseau lent prend du temps. Aucune redirection n'est suivie d'office. */
        fun clientSur(): OkHttpClient = OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
            .followRedirects(false).followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.MINUTES) // Android coupe un travail de fond au bout de dix minutes
            .build()

        internal fun panne(e: IOException): Panne {
            val causes = (listOf<Throwable>(e) + e.suppressed).flatMap { c -> generateSequence(c) { it.cause }.take(8) }
            return when {
                causes.any { it is CertificateException || it is SSLPeerUnverifiedException } -> Panne.CERTIFICAT_REFUSE
                causes.any { it is UnknownHostException } -> Panne.SANS_RESEAU
                else -> Panne.SERVEUR_MUET
            }
        }
    }
}
