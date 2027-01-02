package io.github.auborddulit.scanface.nextcloud

import android.app.Application
import io.github.auborddulit.scanface.FauxNextcloud
import io.github.auborddulit.scanface.pdfDEssai
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException
import mockwebserver3.MockResponse
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Le rangement dans le Nextcloud : au bon endroit, sans jamais rien écraser. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = Application::class)
class FichiersTest {
    @get:Rule val dossier = TemporaryFolder()
    private val faux = FauxNextcloud()
    private val fichiers = Fichiers(Dav(faux.client()))

    @After fun fermer() = faux.close()

    private fun pdf(texte: String = "Facture inventée"): File = dossier.newFile().apply { writeBytes(pdfDEssai(texte)) }
    private fun ranger(fichier: File = pdf(), ou: String = "Factures/2027-01", nom: String = NOM) = fichiers.ranger(faux.compte, ou, nom, fichier)
    private fun pdfRanges() = faux.fichiers.keys.filter { it.endsWith(".pdf") }.map { it.substringAfterLast('/') }

    @Test fun `le PDF arrive intact, et les dossiers qui manquent sont crees`() {
        val f = pdf()
        assertEquals(Resultat.Reussi(NOM), ranger(f))
        assertArrayEquals(f.readBytes(), faux.fichiers["Factures/2027-01/$NOM"])
        assertEquals(setOf("Factures/", "Factures/2027-01/", "Factures/2027-01/$NOM"), faux.fichiers.keys)
    }

    @Test fun `un dossier qui existe deja n'est pas recree`() {
        faux.deposer("Maison/Travaux/2027-01/")
        assertEquals(Resultat.Reussi(NOM), ranger(ou = "Maison/Travaux/2027-01"))
        assertFalse("MKCOL" in faux.methodes)
    }

    @Test fun `un fichier deja la n'est jamais ecrase, le nouveau prend un numero`() {
        faux.deposer("Factures/2027-01/$NOM", byteArrayOf(1, 2, 3))
        assertEquals(Resultat.Reussi("Facture EDF 2027-01-12 (2).pdf"), ranger(pdf("un")))
        assertEquals(Resultat.Reussi("Facture EDF 2027-01-12 (3).pdf"), ranger(pdf("de")))
        assertArrayEquals(byteArrayOf(1, 2, 3), faux.fichiers["Factures/2027-01/$NOM"])
    }

    @Test fun `le meme PDF envoye deux fois donne deux fichiers`() {
        val f = pdf()
        assertEquals(Resultat.Reussi(NOM), ranger(f))
        assertEquals(Resultat.Reussi("Facture EDF 2027-01-12 (2).pdf"), ranger(f))
        assertEquals(listOf("Facture EDF 2027-01-12 (2).pdf", NOM), pdfRanges())
    }

    @Test fun `un fichier deja la n'est pas ecrase, meme si la condition se perd en route`() {
        faux.oublieLaCondition = true
        faux.deposer("Factures/2027-01/$NOM", byteArrayOf(1, 2, 3))
        assertEquals(Resultat.Reussi("Facture EDF 2027-01-12 (2).pdf"), ranger())
        assertArrayEquals(byteArrayOf(1, 2, 3), faux.fichiers["Factures/2027-01/$NOM"])
    }

    @Test fun `un PDF deja arrive n'est pas range deux fois`() {
        val f = pdf()
        var partis = 0
        faux.coupures = 1_000 // la liaison coupe à chaque envoi, même quand l'app réessaie d'elle-même
        assertEquals(Resultat.Rate(Panne.SERVEUR_MUET), fichiers.ranger(faux.compte, "Factures/2027-01", NOM, f) { partis++ })
        assertEquals(1, partis)
        faux.coupures = 0
        assertEquals(Resultat.Reussi(NOM), fichiers.ranger(faux.compte, "Factures/2027-01", NOM, f, incertain = true))
        assertEquals(listOf(NOM), pdfRanges())
    }

    @Test fun `une seule coupure pendant l'envoi ne fait ni echec ni doublon`() {
        faux.coupures = 1
        assertEquals(Resultat.Reussi(NOM), ranger())
        assertEquals(1, faux.fichiers.keys.count { it.endsWith(".pdf") })
    }

    @Test fun `l'app ne fait que lire, creer un dossier et ajouter un fichier`() {
        ranger(); ranger(pdf("autre")); fichiers.dossiers(faux.compte, "")
        assertTrue((faux.methodes - setOf("PROPFIND", "MKCOL", "PUT", "GET")).isEmpty())
    }

    @Test fun `un papier se recupere en entier, ou pas du tout`() {
        faux.deposer("Factures/2027-01/$NOM", pdfDEssai())
        val vers = File(dossier.root, "copie.pdf")
        assertEquals(Resultat.Reussi(Unit), fichiers.telecharger(faux.compte, "Factures/2027-01", NOM, vers))
        assertArrayEquals(pdfDEssai(), vers.readBytes())
        assertEquals(Resultat.Rate(Panne.ABSENT), fichiers.telecharger(faux.compte, "Factures", NOM, vers))
        assertFalse(vers.exists())
        assertEquals(Resultat.Rate(Panne.TELEPHONE_PLEIN), fichiers.telecharger(faux.compte, "Factures/2027-01", NOM, File(vers, "impossible.pdf")))
        assertEquals(Resultat.Rate(Panne.AUTRE), fichiers.telecharger(faux.compte, "Factures", "../ailleurs.pdf", vers))
    }

    @Test fun `un nom ne fait pas sortir du dossier choisi`() {
        assertEquals(Resultat.Rate(Panne.AUTRE), ranger(ou = "Factures/../Prive"))
        assertEquals(Resultat.Rate(Panne.AUTRE), ranger(nom = "../ailleurs.pdf"))
        assertTrue(faux.fichiers.keys.none { it.endsWith(".pdf") })
    }

    @Test fun `les dossiers sont listes sans les fichiers ni les dossiers caches`() {
        for (c in listOf("Travaux/", "assurance & banque/", "Impôts/", ".cache/", "note.pdf", "Travaux/Devis/")) faux.deposer(c)
        assertEquals(Resultat.Reussi(listOf("assurance & banque", "Impôts", "Travaux")), fichiers.dossiers(faux.compte, ""))
        assertEquals(Resultat.Reussi(listOf("Devis")), fichiers.dossiers(faux.compte, "Travaux"))
        assertEquals(Resultat.Rate(Panne.AUTRE), fichiers.dossiers(faux.compte, "Absent"))
    }

    @Test fun `chaque refus du serveur a sa raison`() {
        for ((code, panne) in mapOf(403 to Panne.ACCES_REFUSE, 413 to Panne.TROP_GROS, 507 to Panne.PLUS_DE_PLACE, 503 to Panne.SERVEUR_MUET, 200 to Panne.AUTRE, 423 to Panne.AUTRE)) {
            faux.auLieuDeRanger = { MockResponse(code = code) }
            assertEquals("$code", Resultat.Rate(panne), ranger())
        }
        faux.accepteLeMotDePasse = false
        assertEquals(Resultat.Rate(Panne.IDENTIFIANTS_REFUSES), ranger())
    }

    @Test fun `rien ne part vers un autre serveur`() {
        FauxNextcloud().use { autre ->
            faux.auLieuDeRanger = { MockResponse.Builder().code(307).addHeader("Location", "${autre.adresse}/vol.pdf").build() }
            assertEquals(Resultat.Rate(Panne.AUTRE), ranger())
            assertTrue(autre.recues.isEmpty())
        }
    }

    @Test fun `un certificat inconnu arrete tout`() {
        val sansConfiance = Fichiers(Dav(OkHttpClient()))
        assertEquals(Resultat.Rate(Panne.CERTIFICAT_REFUSE), sansConfiance.ranger(faux.compte, "Factures", NOM, pdf()))
        assertTrue(faux.recues.isEmpty())
    }

    @Test fun `les pannes de liaison sont reconnues`() {
        assertEquals(Panne.SANS_RESEAU, Dav.panne(UnknownHostException()))
        assertEquals(Panne.CERTIFICAT_REFUSE, Dav.panne(SSLHandshakeException("x").apply { initCause(CertificateException()) } as IOException))
        assertEquals(Panne.SERVEUR_MUET, Dav.panne(IOException()))
    }

    private companion object {
        const val NOM = "Facture EDF 2027-01-12.pdf"
    }
}
