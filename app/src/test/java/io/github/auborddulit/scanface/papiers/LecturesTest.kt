package io.github.auborddulit.scanface.papiers

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.auborddulit.scanface.LecteurDEssai
import io.github.auborddulit.scanface.LecteurDeTexteDEssai
import io.github.auborddulit.scanface.page.PageScannee
import io.github.auborddulit.scanface.page.PdfUnePage
import io.github.auborddulit.scanface.page.TitreConnu
import io.github.auborddulit.scanface.pdfDEssai
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LecturesTest {
    private val lieu = File(ApplicationProvider.getApplicationContext<Application>().filesDir, "papiers")
    private val aujourdhui = LocalDate.of(2027, 1, 15)
    private val texte = LecteurDeTexteDEssai().apply { lignes = listOf("Eau du Test", "Facture du 28/12/2026", "Merci de votre confiance, à bientôt") }
    private var depot = Depot(lieu)
    private val photo = PdfUnePage.ecrire(PageScannee(ByteArray(500) { it.toByte() }, 30, 40, grise = true, trouvee = true))

    private fun lectures() = Lectures(depot, LecteurDEssai, texte, { aujourdhui })
    private fun lire(papier: Papier): Papier = runBlocking {
        lectures().lire(papier.id)
        depot.papier(papier.id)!!
    }

    private fun ajouter(pdf: ByteArray = photo, changer: Papier.() -> Papier = { this }): Papier = depot.ajouter(pdf.inputStream()) { _, id ->
        Papier(id, "", aujourdhui, "Factures", "factures", "", 1, Etat.A_VERIFIER, 0, photo = pdf === photo, lecture = Lecture.A_FAIRE).changer()
    }

    private fun aSonTexte(papier: Papier) = "/Font" in depot.pdf(papier.id).readText(Charsets.ISO_8859_1)

    @Test fun `une photo recoit son titre, sa date, et son texte dans le PDF`() {
        val lu = lire(ajouter())
        assertEquals(listOf("Eau du Test", LocalDate.of(2026, 12, 28), Lecture.DATE_TROUVEE), listOf(lu.titre, lu.date, lu.lecture))
        assertTrue(aSonTexte(lu))
        assertEquals(listOf(lu), Depot(lieu).papiers.value) // gardé si l'app se ferme
        lire(lu)
        assertEquals(1, texte.lectures) // jamais deux fois
    }

    @Test fun `les autres titres et l'entreprise restent si l'app se ferme`() {
        texte.lignes = listOf("Merci pour votre achat", "Facture du 28/12/2026", "Gaz du Test, service clients", "gazdutest.fr")
        val lu = lire(ajouter())
        assertEquals(listOf("Facture Gaz du Test", "Gaz du Test", "Facture") to "gazdutest", lu.titresPossibles to lu.emetteur)
        assertEquals(listOf(lu), Depot(lieu).papiers.value)
        assertEquals(emptyList<String>() to null, lu.aRelire(aujourdhui).let { it.titresPossibles to it.emetteur })
    }

    @Test fun `les titres donnes se retiennent, le plus recent d'abord`() {
        val memoire = File(lieu.parentFile, "titres.json")
        val donnes = TitresDonnes(memoire)
        val papier = ajouter { copy(titre = "Chauffage", emetteur = "gazdutest") }
        for (p in listOf(papier, papier.copy(titre = "Eau", emetteur = null), papier.copy(titre = ""), papier.copy(titre = "chauffage"))) donnes.retenir(p)
        val attendus = listOf(TitreConnu("chauffage", "gazdutest", 2), TitreConnu("Eau", null, 1))
        assertEquals(attendus, donnes.tous)
        assertEquals(attendus, TitresDonnes(memoire).tous)
        memoire.writeText("abîmé")
        assertEquals(emptyList<TitreConnu>(), TitresDonnes(memoire).tous)
    }

    @Test fun `un PDF importe reste tel quel, et son propre texte passe avant l'image`() {
        val avecTexte = pdfDEssai("Texte:Garage Essai|Date : 05/11/2026")
        val lu = lire(ajouter(avecTexte))
        assertEquals("Garage Essai" to LocalDate.of(2026, 11, 5), lu.titre to lu.date)
        assertEquals(0, texte.lectures)
        assertArrayEquals(avecTexte, depot.pdf(lu.id).readBytes())

        val sansTexte = lire(ajouter(pdfDEssai()))
        assertEquals("Eau du Test", sansTexte.titre)
        assertArrayEquals(pdfDEssai(), depot.pdf(sansTexte.id).readBytes())
    }

    @Test fun `ce qui a ete tape n'est jamais remplace`() {
        val lu = lire(ajouter { copy(titre = "À moi", titreTape = true) })
        assertEquals("À moi" to LocalDate.of(2026, 12, 28), lu.titre to lu.date)
        val autre = lire(ajouter { copy(date = LocalDate.of(2020, 1, 1), dateTapee = true) })
        assertEquals("Eau du Test" to LocalDate.of(2020, 1, 1), autre.titre to autre.date)
    }

    @Test fun `un papier deja valide garde son nom, et recoit quand meme son texte`() {
        val lu = lire(ajouter { copy(etat = Etat.EN_ATTENTE) })
        assertEquals("" to aujourdhui, lu.titre to lu.date)
        assertTrue(aSonTexte(lu))
    }

    @Test fun `un fichier deja parti, peut-etre arrive, ne change plus`() {
        assertFalse(aSonTexte(lire(ajouter { copy(etat = Etat.EN_ATTENTE, envoiIncertain = true) })))
    }

    @Test fun `une lecture ratee laisse le papier intact`() {
        for (panne in listOf(IllegalStateException(), OutOfMemoryError(), UnsatisfiedLinkError())) {
            texte.panne = panne
            val lu = lire(ajouter())
            assertEquals(listOf("", aujourdhui, Lecture.DATE_ABSENTE), listOf(lu.titre, lu.date, lu.lecture))
            assertArrayEquals(photo, depot.pdf(lu.id).readBytes())
        }
    }

    @Test fun `une lecture qui ferme l'app n'est pas retentee sans fin`() {
        val papier = ajouter { copy(essaisDeLecture = 1) }
        depot = Depot(lieu) // l'app redémarre
        assertEquals("Eau du Test", lire(papier).titre)
        val maudit = ajouter { copy(essaisDeLecture = 2) }
        assertEquals(Lecture.DATE_ABSENTE, lire(maudit).lecture)
        assertEquals(1, texte.lectures)
    }

    @Test fun `un papier supprime pendant sa lecture ne revient pas`() {
        val papier = ajouter()
        depot.retirer(papier.id)
        depot.remplacerPdf(papier.id, photo)
        assertFalse(depot.modifier(papier.id) { it })
        runBlocking { lectures().lire(papier.id) }
        assertEquals(emptyList<String>(), lieu.list()!!.toList())
    }
}
