package io.github.auborddulit.scanface.papiers

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.scanface.FauxNextcloud
import io.github.auborddulit.scanface.nextcloud.Dav
import io.github.auborddulit.scanface.nextcloud.Fichiers
import io.github.auborddulit.scanface.nextcloud.Panne
import io.github.auborddulit.scanface.pdfDEssai
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Règle 3 : ne jamais perdre un papier. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = Application::class)
class EnvoiTest {
    private val lieu = File(ApplicationProvider.getApplicationContext<Application>().filesDir, "papiers")
    private val faux = FauxNextcloud()
    private var compte: Identifiants? = faux.compte
    private var depot = Depot(lieu)
    private var expediteur = expediteur(depot)
    private var numero = 0L

    private fun expediteur(d: Depot) = Expediteur(d, Fichiers(Dav(faux.client())), { compte })

    @After fun fermer() = faux.close()

    private fun ajouter(titre: String, dossier: String = "Factures", etat: Etat = Etat.EN_ATTENTE): Papier =
        depot.ajouter(pdfDEssai(titre).inputStream()) { _, id -> Papier(id, titre, LocalDate.of(2026, 12, 28), dossier, "factures", "$titre.pdf", 1, etat, numero++) }

    @Test fun `un papier arrive ne laisse rien sur le telephone`() = runBlocking {
        ajouter("EDF")
        assertEquals(Bilan.TOUT_EST_PARTI, expediteur.envoyerTout())
        assertArrayEquals(pdfDEssai("EDF"), faux.fichiers["Factures/2026-12/EDF 2026-12-28.pdf"])
        assertEquals(emptyList<String>(), lieu.list()!!.toList())
        assertEquals("EDF 2026-12-28.pdf", expediteur.arrivee.first().nom)
    }

    @Test fun `une photo pas encore lue l'est avant de partir, un PDF importe n'attend pas`() = runBlocking {
        val papier = ajouter("EDF")
        depot.modifier(papier.id) { it.copy(photo = true, lecture = Lecture.A_FAIRE) }
        val lus = mutableListOf<String>()
        val expediteur = Expediteur(depot, Fichiers(Dav(faux.client())), { compte }, lire = { id ->
            assertTrue(faux.recues.isEmpty())
            lus += id
            depot.remplacerPdf(id, pdfDEssai("avec son texte"))
            depot.modifier(id) { it.copy(lecture = Lecture.DATE_ABSENTE) }
        })
        assertEquals(Bilan.TOUT_EST_PARTI, expediteur.envoyerTout())
        assertEquals(listOf(papier.id), lus)
        assertArrayEquals(pdfDEssai("avec son texte"), faux.fichiers["Factures/2026-12/EDF 2026-12-28.pdf"])
        val importe = ajouter("Eau")
        depot.modifier(importe.id) { it.copy(lecture = Lecture.A_FAIRE) }
        assertEquals(Bilan.TOUT_EST_PARTI, expediteur.envoyerTout())
        assertEquals(listOf(papier.id), lus)
        assertArrayEquals(pdfDEssai("Eau"), faux.fichiers["Factures/2026-12/Eau 2026-12-28.pdf"])
    }

    @Test fun `sans reseau, le papier reste, meme apres une fermeture, puis part`() = runBlocking {
        val papier = ajouter("EDF")
        faux.auLieuDeRanger = { MockResponse(code = 503) }
        assertEquals(Bilan.A_REPRENDRE, expediteur.envoyerTout())
        assertEquals(Panne.SERVEUR_MUET, expediteur.pannes.value[papier.id])

        depot = Depot(lieu) // l'app redémarre
        assertEquals(listOf(papier.copy(envoiIncertain = true)), depot.papiers.value)
        assertArrayEquals(pdfDEssai("EDF"), depot.pdf(papier.id).readBytes())
        faux.auLieuDeRanger = null
        assertEquals(Bilan.TOUT_EST_PARTI, expediteur(depot).envoyerTout())
        assertTrue(depot.papiers.value.isEmpty())
    }

    @Test fun `le meme papier envoye deux fois recoit un numero, mais pas un papier dont la reponse s'est perdue`() = runBlocking {
        val noms = { faux.fichiers.keys.filter { it.endsWith(".pdf") }.map { it.substringAfterLast('/') } }
        ajouter("EDF")
        faux.coupures = 1_000
        assertEquals(Bilan.A_REPRENDRE, expediteur.envoyerTout())
        faux.coupures = 0
        depot = Depot(lieu) // l'app redémarre : le doute est resté noté
        expediteur = expediteur(depot)
        assertEquals(Bilan.TOUT_EST_PARTI, expediteur.envoyerTout())
        assertEquals(listOf("EDF 2026-12-28.pdf"), noms())
        ajouter("EDF")
        assertEquals(Bilan.TOUT_EST_PARTI, expediteur.envoyerTout())
        assertEquals(listOf("EDF 2026-12-28 (2).pdf", "EDF 2026-12-28.pdf"), noms())
        assertTrue(expediteur.arrivee.first().renomme)
    }

    @Test fun `un papier garde son dossier du mois apres une fermeture`() = runBlocking {
        val sans = ajouter("EDF").copy(mois = null)
        val nomme = ajouter("Eau").copy(mois = DossierMois(FormeMois.ANNEE_MOIS_NOM, "fr"))
        depot.enregistrer(sans); depot.enregistrer(nomme)
        depot = Depot(lieu)
        assertEquals(listOf(sans, nomme), depot.papiers.value)
        assertEquals(Bilan.TOUT_EST_PARTI, expediteur(depot).envoyerTout())
        assertEquals(
            setOf("Factures/EDF 2026-12-28.pdf", "Factures/2026-12 décembre/Eau 2026-12-28.pdf"),
            faux.fichiers.keys.filter { it.endsWith(".pdf") }.toSet(),
        )
    }

    @Test fun `un refus net ne laisse pas de doute`() = runBlocking {
        val papier = ajouter("EDF")
        faux.auLieuDeRanger = { MockResponse(code = 507) }
        expediteur.envoyerTout()
        assertEquals(listOf(papier), depot.papiers.value)
    }

    @Test fun `un dossier refuse n'empeche pas les autres papiers de partir`() = runBlocking {
        val bloque = ajouter("Bloqué", dossier = "Interdit")
        ajouter("EDF")
        faux.auLieuDeRanger = { if (it.startsWith("Interdit")) MockResponse(code = 403) else null }
        assertEquals(Bilan.A_REPRENDRE, expediteur.envoyerTout())
        assertEquals(listOf(bloque), depot.papiers.value)
        assertEquals(mapOf(bloque.id to Panne.ACCES_REFUSE), expediteur.pannes.value)
    }

    @Test fun `un mot de passe refuse arrete l'envoi et le dit, sans rien perdre`() = runBlocking {
        ajouter("EDF"); ajouter("Eau")
        faux.accepteLeMotDePasse = false
        assertEquals(Bilan.CONNEXION_A_REFAIRE, expediteur.envoyerTout())
        assertTrue(expediteur.refuse.value)
        assertEquals(1, faux.recues.size)
        assertEquals(2, depot.papiers.value.size)
    }

    @Test fun `personne n'est connecte`() = runBlocking {
        ajouter("EDF"); compte = null
        assertEquals(Bilan.CONNEXION_A_REFAIRE, expediteur.envoyerTout())
        assertEquals(1, depot.papiers.value.size)
    }

    @Test fun `un papier a verifier ou en correction ne part pas`() = runBlocking {
        ajouter("Brouillon", etat = Etat.A_VERIFIER)
        val corrige = ajouter("EDF")
        assertTrue(expediteur.mettreDeCote(corrige.id))
        assertEquals(Bilan.TOUT_EST_PARTI, expediteur.envoyerTout())
        assertEquals(2, depot.papiers.value.size)
        expediteur.remettre()
        expediteur.envoyerTout()
        assertEquals(listOf("Brouillon"), depot.papiers.value.map { it.titre })
        assertFalse("déjà parti", expediteur.mettreDeCote(corrige.id))
        assertFalse("déjà parti", expediteur.supprimer(corrige.id))
    }

    @Test fun `deux envois en meme temps ne rangent pas deux fois`() = runBlocking {
        repeat(3) { ajouter("Papier $it") }
        List(4) { async { expediteur.envoyerTout() } }.awaitAll()
        assertEquals(3, faux.fichiers.keys.count { it.endsWith(".pdf") })
        assertEquals(3, faux.recues.count { it.startsWith("PUT") })
    }

    @Test fun `une fiche abimee ne fait pas perdre le PDF`() {
        val papier = ajouter("EDF")
        File(lieu, "${papier.id}.json").writeText("{abîmé")
        val relu = Depot(lieu).papiers.value.single()
        assertEquals(papier.id to Etat.A_VERIFIER, relu.id to relu.etat)
        assertArrayEquals(pdfDEssai("EDF"), Depot(lieu).pdf(relu.id).readBytes())
    }

    @Test fun `un fichier refuse ou une copie coupee ne laisse rien`() {
        try {
            depot.ajouter("pas un PDF".byteInputStream()) { _, _ -> throw FichierRefuse(Refus.PAS_UN_PDF) }
            fail()
        } catch (_: FichierRefuse) {
        }
        try {
            depot.ajouter(object : java.io.InputStream() { override fun read(): Int = throw IOException() }) { _, _ -> error("jamais") }
            fail()
        } catch (_: IOException) {
        }
        assertEquals(emptyList<String>(), lieu.list()!!.toList())
    }
}
