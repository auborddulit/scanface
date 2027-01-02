package io.github.auborddulit.scanface.papiers

import android.app.Application
import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.scanface.FauxNextcloud
import io.github.auborddulit.scanface.nextcloud.Dav
import io.github.auborddulit.scanface.nextcloud.Fichiers
import io.github.auborddulit.scanface.nextcloud.Panne
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Ce que l'accueil lit dans le Nextcloud. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = Application::class)
class RangesTest {
    @get:Rule val dossier = TemporaryFolder()
    private val faux = FauxNextcloud()
    private var compte: Identifiants? = faux.compte
    private var jour = LocalDate.of(2027, 1, 15)
    private val memoire by lazy { File(dossier.root, "accueil.json") }
    private val ranges by lazy { nouveau() }

    private fun nouveau() = Ranges(memoire, Fichiers(Dav(faux.client())), { compte }, { jour }, maintenant = { 1_000L })
    private fun revoir(r: Ranges = ranges, factures: String = "Factures") = runBlocking { r.revoir(factures, "Garanties") }

    @After fun fermer() = faux.close()

    @Test fun `le titre et la date se relisent dans le nom`() {
        fun lu(nom: String) = Range("Factures", nom).let { it.titre to it.date }
        val date = LocalDate.of(2027, 1, 12)
        assertEquals("Facture EDF" to date, lu("Facture EDF 2027-01-12.pdf"))
        assertEquals("Facture EDF (2)" to date, lu("Facture EDF 2027-01-12 (2).pdf"))
        assertEquals("2027-01-12" to date, lu("2027-01-12.pdf"))
        assertEquals("notice" to null, lu("notice.PDF"))
        assertEquals("Eau 2027-02-31" to null, lu("Eau 2027-02-31.pdf"))
    }

    @Test fun `un dossier du mois se reconnait sous toutes ses formes`() {
        val janvier = YearMonth.of(2027, 1)
        for (nom in listOf("2027-01", "2027-01 janvier", "01-2027", "janvier 2027", "January 2027")) assertEquals(nom, janvier, DossierMois.moisDe(nom))
        for (nom in listOf("Travaux", "2027", "2027-13", "2027-01 travaux", "Impôts 2027", "12027-01")) assertNull(nom, DossierMois.moisDe(nom))
    }

    @Test fun `les factures du mois, la plus recente d'abord`() {
        for (c in listOf(
            "2027-01/Quincaillerie 2027-01-05.pdf", "2027-01/EDF 2027-01-12.pdf", "2027-01/scan de la mairie.pdf", "2027-01/note.txt",
            "janvier 2027/Téléphone 2027-01-08.pdf", // la forme du nom a changé en cours de mois
            "Eau 2027-01-02.pdf", "Ancienne 2026-12-30.pdf", "2026-12/Vieille 2026-12-28.pdf", "Travaux/Devis 2027-01-03.pdf",
        )) faux.deposer("Factures/$c")
        revoir()
        assertEquals(listOf("EDF", "Téléphone", "Quincaillerie", "Eau", "scan de la mairie"), ranges.vue.value.factures.map { it.titre })
        assertEquals(1_000L, ranges.vue.value.vuLe)
        assertEquals(setOf("PROPFIND"), faux.methodes) // l'accueil ne fait que regarder
    }

    @Test fun `les trois dernieres garanties, sans ouvrir tous les mois`() {
        for (c in listOf("2027-01/Bouilloire 2027-01-02.pdf", "2026-12/Lave-linge 2026-12-28.pdf", "2026-03/Perceuse 2026-03-14.pdf", "2025-11/Casque 2025-11-19.pdf"))
            faux.deposer("Garanties/$c")
        revoir()
        assertEquals(listOf("Bouilloire", "Lave-linge", "Perceuse"), ranges.vue.value.garanties.map { it.titre })
        assertFalse(faux.recues.any { "2025-11" in it })
    }

    @Test fun `sans dossier Factures ni Garanties, la liste est vide mais a jour`() {
        revoir()
        assertEquals(VueDuNextcloud(mois = YearMonth.of(2027, 1), vuLe = 1_000L), ranges.vue.value)
        assertNull(ranges.panne.value)
    }

    @Test fun `les autres papiers sont ceux que l'app a envoyes, tant qu'ils y sont`() {
        for (nom in listOf("A", "B", "C", "D", "E")) {
            faux.deposer("Maison/$nom 2027-01-01.pdf")
            ranges.noter(Range("Maison", "$nom 2027-01-01.pdf"), ailleurs = true)
        }
        ranges.noter(Range("Factures/2027-01", "EDF 2027-01-12.pdf"), ailleurs = false)
        faux.deposer("Maison/pas envoyé par l'app 2027-01-01.pdf")
        faux.fichiers.remove("Maison/E 2027-01-01.pdf")
        revoir()
        assertEquals(listOf("D", "C", "B", "A"), ranges.vue.value.autres.map { it.titre })
    }

    @Test fun `sans serveur, la derniere liste vue reste, meme app fermee`() {
        faux.deposer("Factures/2027-01/EDF 2027-01-12.pdf")
        faux.deposer("Maison/Devis 2027-01-09.pdf")
        ranges.noter(Range("Maison", "Devis 2027-01-09.pdf"), ailleurs = true)
        revoir()
        val vue = ranges.vue.value
        faux.close()
        val relu = nouveau()
        revoir(relu)
        assertEquals(vue, relu.vue.value)
        assertEquals(Panne.SERVEUR_MUET, relu.panne.value)
    }

    @Test fun `un dossier illisible n'empeche pas de voir le reste`() {
        faux.deposer("Garanties/2027-01/Bouilloire 2027-01-02.pdf")
        revoir(factures = "Factures/../Prive")
        assertEquals(listOf("Bouilloire"), ranges.vue.value.garanties.map { it.titre })
        assertEquals(Panne.AUTRE, ranges.panne.value)
        assertNull(ranges.vue.value.vuLe)
    }

    @Test fun `la deconnexion efface tout`() {
        faux.deposer("Factures/2027-01/EDF 2027-01-12.pdf")
        revoir()
        compte = null
        ranges.oublier()
        revoir()
        assertEquals(VueDuNextcloud(), ranges.vue.value)
        assertEquals(VueDuNextcloud(), nouveau().vue.value)
        assertFalse(memoire.exists())
    }
}
