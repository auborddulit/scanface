package io.github.auborddulit.scanface

import android.graphics.Bitmap
import android.graphics.Color
import io.github.auborddulit.kit.code.Chiffre
import io.github.auborddulit.kit.code.Rangement
import io.github.auborddulit.kit.nextcloud.Http
import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.kit.nextcloud.Reponse
import io.github.auborddulit.scanface.nextcloud.Dav
import io.github.auborddulit.scanface.papiers.FichierRefuse
import io.github.auborddulit.scanface.papiers.LecteurAndroid
import io.github.auborddulit.scanface.papiers.LecteurPdf
import io.github.auborddulit.scanface.papiers.Refus
import java.io.File
import java.net.URLEncoder
import java.util.TreeMap
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

/** Un PDF inventé. [LecteurDEssai] compte une page par « /Page ». */
fun pdfDEssai(texte: String = "Facture inventée", pages: Int = 1) = ("%PDF-1.4\n$texte\n" + "/Page\n".repeat(pages)).toByteArray()

/** Remplace le lecteur de PDF d'Android, qui n'existe que sur un téléphone. */
object LecteurDEssai : LecteurPdf {
    override fun pages(pdf: File): Int {
        if (!LecteurAndroid.commencePar(pdf, "%PDF-")) throw FichierRefuse(Refus.PAS_UN_PDF)
        val texte = pdf.readText()
        if ("/Encrypt" in texte) throw FichierRefuse(Refus.PROTEGE)
        return Regex("/Page").findAll(texte).count().takeIf { it > 0 } ?: throw FichierRefuse(Refus.ABIME)
    }

    override fun vignette(pdf: File, largeur: Int): Bitmap =
        Bitmap.createBitmap(largeur, largeur * 4 / 3, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.WHITE) }
}

/** Le chiffrement du téléphone n'existe pas sur l'ordinateur des essais. */
class ChiffreDEssai : Chiffre {
    override fun chiffrer(clair: String, nom: String): String = clair.reversed()
    override fun dechiffrer(chiffre: String, nom: String): String = chiffre.reversed()
}

class RangementDEssai : Rangement {
    private val ecrit = HashMap<String, String>()
    override fun lire(cle: String): String? = ecrit[cle]
    override fun ecrire(cle: String, valeur: String?) {
        if (valeur == null) ecrit.remove(cle) else ecrit[cle] = valeur
    }
}

/**
 * Un faux Nextcloud, sur l'ordinateur, en https avec un certificat d'essai (d'après celui de Magnum P.A.).
 * Tout y est inventé. Le compte se connecte avec une adresse mail, mais ses fichiers sont au nom de « camille ».
 */
class FauxNextcloud : AutoCloseable {
    private val autorite = HeldCertificate.Builder().certificateAuthority(0).commonName("Autorité d'essai").build()
    private val certificat = HeldCertificate.Builder().signedBy(autorite).addSubjectAlternativeName("localhost").build()
    private val serveur = MockWebServer()

    /** Les fichiers, par chemin : « Factures/2027-01/Facture.pdf ». Un dossier finit par « / ». */
    val fichiers = TreeMap<String, ByteArray>()

    /** Tout ce que le serveur a reçu : « PUT Factures/2027-01/Facture.pdf ». */
    val recues = mutableListOf<String>()
    val methodes: Set<String> get() = synchronized(recues) { recues.map { it.substringBefore(' ') }.toSet() }

    /** Une réponse à donner aux envois de fichiers à la place de la vraie. */
    var auLieuDeRanger: ((chemin: String) -> MockResponse?)? = null

    /** Le fichier arrive, mais la liaison coupe avant la réponse : le téléphone ne sait pas qu'il est arrivé. Le nombre de coupures à venir. */
    var coupures = 0
    var accepteLeMotDePasse = true

    /** Un intermédiaire perd la condition « seulement si ce nom est libre » : le serveur écraserait. */
    var oublieLaCondition = false

    init {
        serveur.useHttps(HandshakeCertificates.Builder().heldCertificate(certificat).build().sslSocketFactory())
        serveur.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = repondre(request)
        }
        serveur.start()
    }

    val adresse get() = "https://localhost:${serveur.port}"
    val compte get() = Identifiants(adresse, "camille@exemple.org", MOT_DE_PASSE)

    fun client(): OkHttpClient {
        val confiance = HandshakeCertificates.Builder().addTrustedCertificate(autorite.certificate).build()
        return Dav.clientSur().newBuilder().sslSocketFactory(confiance.sslSocketFactory(), confiance.trustManager).build()
    }

    /** Ce qui porte les demandes de connexion du kit jusqu'à ce serveur. */
    fun http(): Http {
        val client = client()
        return Http { r ->
            val demande = Request.Builder().url(r.url).method(r.methode, if (r.methode == "POST") r.corps.orEmpty().toRequestBody() else null)
            r.entetes.forEach { (nom, valeur) -> demande.header(nom, valeur) }
            client.newCall(demande.build()).execute().use { Reponse(it.code, it.headers.toMap(), it.body.string()) }
        }
    }

    /** Dépose un fichier comme le ferait « camille » depuis son ordinateur, avec ses dossiers. */
    fun deposer(chemin: String, octets: ByteArray = ByteArray(10)) = synchronized(fichiers) {
        val morceaux = chemin.split('/')
        for (i in 1 until morceaux.size) fichiers.putIfAbsent(morceaux.take(i).joinToString("/") + "/", ByteArray(0))
        if (!chemin.endsWith("/")) fichiers[chemin] = octets
    }

    override fun close() = serveur.close()

    private fun repondre(demande: RecordedRequest): MockResponse {
        val chemin = demande.url.encodedPath
        val lieu = if (chemin.startsWith("$FICHIERS/")) demande.url.pathSegments.drop(4).joinToString("/") else chemin
        synchronized(recues) { recues += "${demande.method} $lieu" }
        if (!accepteLeMotDePasse || demande.headers["Authorization"] != Credentials.basic(compte.utilisateur, MOT_DE_PASSE, Charsets.UTF_8)) {
            return MockResponse(code = 401)
        }
        return when {
            chemin.startsWith("$FICHIERS/") -> fichier(demande, lieu)
            demande.method == "PROPFIND" && chemin == "/remote.php/dav/" ->
                plusieurs(element(chemin, "<d:current-user-principal><d:href>/remote.php/dav/principals/users/camille/</d:href></d:current-user-principal>"))
            else -> MockResponse(code = 404)
        }
    }

    private fun fichier(demande: RecordedRequest, chemin: String): MockResponse = synchronized(fichiers) {
        val dossier = if (chemin.isEmpty() || chemin.endsWith("/")) chemin else "$chemin/"
        fun existe(d: String) = d.isEmpty() || d in fichiers
        fun parent(c: String) = c.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        when (demande.method) {
            "PROPFIND" -> if (chemin in fichiers && !chemin.endsWith("/")) plusieurs(element(adresseDe(chemin), "<d:resourcetype/>"))
            else if (!existe(dossier)) MockResponse(code = 404) else plusieurs(
                element(adresseDe(dossier), DOSSIER),
                *fichiers.keys.filter { demande.headers["Depth"] == "1" && it != dossier && parent(it) == dossier }
                    .map { element(adresseDe(it), if (it.endsWith("/")) DOSSIER else "<d:resourcetype/>") }.toTypedArray(),
            )
            "MKCOL" -> when {
                dossier in fichiers -> MockResponse(code = 405)
                !existe(parent(dossier)) -> MockResponse(code = 409)
                else -> { fichiers[dossier] = ByteArray(0); MockResponse(code = 201) }
            }
            "PUT" -> auLieuDeRanger?.invoke(chemin) ?: when {
                !existe(parent(chemin)) -> MockResponse(code = 409)
                chemin in fichiers && demande.headers["If-None-Match"] == "*" && !oublieLaCondition -> MockResponse(code = 412)
                else -> { fichiers[chemin] = demande.body?.toByteArray() ?: ByteArray(0); MockResponse(code = 201) }
            }.let {
                if (coupures-- > 0) MockResponse.Builder().onResponseStart(SocketEffect.ShutdownConnection).build() else it
            }
            "GET" -> fichiers[chemin]?.let { MockResponse.Builder().code(200).body(okio.Buffer().write(it)).build() } ?: MockResponse(code = 404)
            else -> MockResponse(code = 405)
        }
    }

    private fun adresseDe(chemin: String) = "$FICHIERS/" + chemin.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    companion object {
        const val MOT_DE_PASSE = "mot-de-passe-inventé"
        const val FICHIERS = "/remote.php/dav/files/camille"
        private const val DOSSIER = "<d:resourcetype><d:collection/></d:resourcetype>"

        private fun element(chemin: String, proprietes: String) =
            "<d:response><d:href>$chemin</d:href><d:propstat><d:prop>$proprietes</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"

        private fun plusieurs(vararg elements: String) =
            MockResponse(code = 207, body = """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">${elements.joinToString("")}</d:multistatus>""")
    }
}
