package io.github.auborddulit.scanface

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.Journal
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.kit.nextcloud.Coffre
import io.github.auborddulit.scanface.nextcloud.Dav
import io.github.auborddulit.scanface.nextcloud.Fichiers
import io.github.auborddulit.scanface.papiers.Depot
import io.github.auborddulit.scanface.papiers.FormeMois
import java.io.File
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

/** L'app essayée comme sur un téléphone, face à un faux Nextcloud : on appuie, et on regarde ce qui s'affiche. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = Application::class, qualifiers = "fr-w412dp-h915dp-xhdpi")
class AppliTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val faux = FauxNextcloud()
    private var planifies = 0

    @get:Rule(order = 0)
    val activite = object : TestWatcher() {
        override fun starting(description: Description?) {
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name))
        }
    }

    @get:Rule(order = 1)
    val regle = createComposeRule()

    @After fun fermer() = faux.close()

    private val appareil = AppareilDEssai()
    private val numeriseur = NumeriseurDEssai()
    private val lecteurDeTexte = LecteurDeTexteDEssai()

    /** Ouvre l'app. Elle s'ouvre sur la photo ; [surPhoto] faux : on touche aussitôt la maison, pour être à l'accueil. */
    private fun ouvrir(connecte: Boolean = true, surPhoto: Boolean = false, permise: Boolean = true, io: CoroutineDispatcher = Dispatchers.Unconfined, jour: LocalDate = LocalDate.of(2027, 1, 15)): Atelier {
        if (permise) shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        val coffre = Coffre(RangementDEssai(), ChiffreDEssai())
        if (connecte) coffre.garderCompte(faux.compte)
        val atelier = Atelier(
            app, coffre = coffre, http = faux.http(), fichiers = Fichiers(Dav(faux.client())), lecteur = LecteurDEssai,
            io = io, planifier = { planifies++ }, aujourdhui = { jour },
            numeriseur = numeriseur, appareil = appareil, texte = lecteurDeTexte,
        )
        regle.setContent { KitTheme(atelier.reglages.theme, atelier.reglages.accent) { Appli(atelier) } }
        if (connecte && !surPhoto) regle.onNodeWithContentDescription(texte(R.string.accueil)).performClick()
        return atelier
    }

    private fun texte(id: Int, vararg mots: Any) = app.getString(id, *mots)

    private fun Atelier.recevoir(octets: ByteArray = pdfDEssai(pages = 3)) {
        val adresse = Uri.parse("content://mail.exemple/piece/1")
        shadowOf(app.contentResolver).registerInputStream(adresse, octets.inputStream())
        regle.runOnIdle { importer(adresse) }
        regle.waitForIdle()
    }

    private fun taper(titre: String, date: String? = null) {
        regle.onNodeWithContentDescription(texte(R.string.titre)).performTextInput(titre)
        if (date != null) regle.onNodeWithContentDescription(texte(R.string.date)).performTextReplacement(date)
    }

    @Test fun `un PDF partage est range au bon endroit, sous le bon nom`() {
        val atelier = ouvrir()
        atelier.recevoir()
        regle.onNodeWithText("3 pages").assertIsDisplayed()
        taper("Facture EDF", "28122026")
        regle.onNodeWithText("Factures / 2026-12 /").assertIsDisplayed()
        regle.onNodeWithText("Facture EDF 2026-12-28.pdf").assertIsDisplayed()
        assertEquals(setOf("PROPFIND"), faux.methodes) // l'accueil a regardé, mais rien ne part avant « Envoyer »
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.onNodeWithText(texte(R.string.arrive, "Facture EDF", "Factures / 2026-12")).assertIsDisplayed()
        assertArrayEquals(pdfDEssai(pages = 3), faux.fichiers["Factures/2026-12/Facture EDF 2026-12-28.pdf"])
        assertTrue(atelier.depot.papiers.value.isEmpty())
        assertEquals(1, planifies)
    }

    @Test fun `une date impossible bloque l'envoi, une date vide vaut aujourd'hui`() {
        ouvrir().recevoir()
        taper("EDF", "31022027")
        regle.onNodeWithText(texte(R.string.date_erreur)).assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.envoyer)).assertIsNotEnabled()
        taper("", "")
        regle.onNodeWithText("EDF 2027-01-15.pdf").assertIsDisplayed()
    }

    @Test fun `un nom deja pris est annonce`() {
        faux.deposer("Factures/2027-01/EDF 2027-01-15.pdf")
        ouvrir().recevoir()
        taper("EDF")
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.onNodeWithText(texte(R.string.arrive_renomme, "EDF 2027-01-15 (2).pdf")).assertIsDisplayed()
    }

    @Test fun `Autre ouvre les dossiers du Nextcloud, et le choix reste coche`() {
        faux.deposer("Maison/Travaux/")
        val atelier = ouvrir()
        atelier.recevoir()
        regle.onNodeWithText(texte(R.string.autre)).performClick()
        regle.onNodeWithText("Maison").performClick()
        regle.onNodeWithText("Travaux").performClick()
        regle.onNodeWithText(texte(R.string.ranger_ici, "Travaux")).performClick()
        regle.onNodeWithText("Maison / Travaux / 2027-01 /").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.waitForIdle()
        assertTrue("Maison/Travaux/2027-01/2027-01-15.pdf" in faux.fichiers)
        atelier.recevoir()
        regle.onNodeWithText("Maison / Travaux / 2027-01 /").assertIsDisplayed()
    }

    @Test fun `sans reseau, le papier attend, se corrige, puis part`() {
        faux.auLieuDeRanger = { MockResponse(code = 503) }
        val atelier = ouvrir()
        atelier.recevoir()
        taper("EDF")
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.onNodeWithText(texte(R.string.en_attente)).assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.ligne_papier, "Factures / 2027-01", texte(R.string.raison_serveur))).assertIsDisplayed()

        regle.onNodeWithText("EDF").performClick()
        regle.onNodeWithText(texte(R.string.corriger)).performClick()
        regle.onNodeWithContentDescription(texte(R.string.titre)).performTextReplacement("Eau")
        faux.auLieuDeRanger = null
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.onNodeWithText("Eau").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.en_attente)).assertDoesNotExist()
        assertEquals(listOf("Factures/2027-01/Eau 2027-01-15.pdf"), faux.fichiers.keys.filter { it.endsWith(".pdf") })
    }

    @Test fun `quitter une correction ne perd pas le papier, le supprimer demande confirmation`() {
        faux.auLieuDeRanger = { MockResponse(code = 503) }
        val atelier = ouvrir()
        atelier.recevoir()
        taper("EDF")
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.onNodeWithText("EDF").performClick()
        regle.onNodeWithText(texte(R.string.corriger)).performClick()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("EDF").performClick()
        regle.onNodeWithText(texte(R.string.supprimer)).performClick()
        regle.onNodeWithText(texte(R.string.supprimer_titre)).assertIsDisplayed()
        assertEquals(1, atelier.depot.papiers.value.size)
        regle.onNode(hasText(texte(R.string.supprimer)) and hasClickAction()).performClick()
        regle.onNodeWithText(texte(R.string.vide_titre)).assertIsDisplayed()
        assertTrue(atelier.depot.papiers.value.isEmpty())
    }

    @Test fun `un serveur qui refuse propose de se reconnecter`() {
        faux.accepteLeMotDePasse = false
        ouvrir().recevoir()
        taper("EDF")
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.onNodeWithText("Ton serveur refuse la connexion").assertIsDisplayed()
        regle.onNodeWithText("EDF").assertIsDisplayed()
    }

    @Test fun `un fichier qui ne convient pas est refuse avec un message clair`() {
        val atelier = ouvrir()
        for ((octets, message) in listOf(
            "une photo".toByteArray() to R.string.refus_pas_pdf,
            pdfDEssai("/Encrypt") to R.string.refus_protege,
            pdfDEssai(pages = 0) to R.string.refus_abime,
        )) {
            atelier.recevoir(octets)
            regle.onNodeWithText(texte(message)).assertIsDisplayed()
        }
        regle.runOnIdle { atelier.importer(Uri.parse("file://" + app.filesDir + "/secret.pdf")) }
        regle.onNodeWithText(texte(R.string.refus_illisible)).assertIsDisplayed()
        assertTrue(atelier.depot.papiers.value.isEmpty())
    }

    @Test fun `sans compte, le PDF partage attend la connexion`() {
        val atelier = ouvrir(connecte = false)
        regle.onNodeWithText(texte(R.string.connexion_phrase)).assertIsDisplayed()
        atelier.recevoir()
        regle.onNodeWithText(texte(R.string.connexion_phrase_papier)).assertIsDisplayed()
        assertEquals(1, atelier.depot.papiers.value.size)
    }

    @Test fun `on ajoute et on retire un bouton de Ranger dans`() {
        faux.deposer("Maison/Travaux/")
        val atelier = ouvrir()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText(texte(R.string.ajouter_bouton)).performClick()
        regle.onNodeWithText("Maison").performClick()
        regle.onNodeWithText(texte(R.string.ranger_ici, "Maison")).performClick()
        regle.onNodeWithText("Fichiers / Maison / 2027-01").assertIsDisplayed()
        assertEquals(listOf("Factures", "Garanties", "Maison"), Reglages(app).boutons.map { it.dossier })
        regle.onNodeWithText("Maison").performClick()
        regle.onNodeWithText(texte(R.string.retirer_bouton)).performClick()
        regle.waitForIdle()
        assertEquals(2, atelier.reglages.boutons.size)
        assertTrue("Maison/Travaux/" in faux.fichiers)
    }

    @Test fun `un bouton se passe du dossier du mois, ou change la forme de son nom`() {
        val atelier = ouvrir()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Fichiers / Garanties / 2027-01").performClick()
        regle.onNodeWithText(texte(R.string.par_mois)).performClick()
        regle.onNodeWithText(texte(R.string.par_mois_non)).assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.forme_mois)).assertDoesNotExist()
        regle.onNodeWithText(texte(R.string.par_mois)).performClick()
        regle.onNodeWithText(texte(R.string.forme_mois)).performClick()
        regle.onNodeWithText("2027-01 janvier").performClick()
        regle.onNodeWithText("Fichiers / Garanties / 2027-01 janvier").assertIsDisplayed()
        regle.onNodeWithText("Fichiers / Factures / 2027-01").performClick()
        regle.onNodeWithText(texte(R.string.par_mois)).performClick()
        regle.runOnIdle { assertEquals(listOf(null, FormeMois.ANNEE_MOIS_NOM), Reglages(app).boutons.map { it.mois?.forme }) }
        regle.runOnIdle { atelier.reglages.changerMois(Bouton.AUTRE, null) }

        atelier.recevoir()
        taper("EDF", "28122026")
        regle.onNodeWithText("Factures /").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.date_aide)).assertDoesNotExist()
        regle.onNodeWithText("Garanties").performClick()
        regle.onNodeWithText("Garanties / 2026-12 décembre /").assertIsDisplayed()
        regle.onNodeWithText("Factures").performClick()
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.waitForIdle()
        assertEquals(listOf("Factures/EDF 2026-12-28.pdf"), faux.fichiers.keys.filter { it.endsWith(".pdf") })
    }

    @Test fun `se deconnecter garde les papiers en attente`() {
        faux.auLieuDeRanger = { MockResponse(code = 503) }
        val atelier = ouvrir()
        atelier.recevoir()
        regle.onNodeWithText(texte(R.string.envoyer)).performClick()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Se déconnecter").performClick()
        regle.onNodeWithText("1 papier attend encore", substring = true).assertIsDisplayed()
        regle.onAllNodesWithText("Se déconnecter")[1].performClick()
        regle.onNodeWithText(texte(R.string.connexion_phrase)).assertIsDisplayed()
        assertEquals(1, atelier.depot.papiers.value.size)
    }

    @Test fun `on va de l'accueil a Quoi de neuf, et on revient`() {
        ouvrir()
        regle.onNodeWithText(app.getString(R.string.vide_titre)).assertIsDisplayed()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Sombre").performScrollTo().performClick()
        assertEquals(ModeTheme.SOMBRE, Reglages(app).theme)
        regle.onNodeWithText("À propos").performScrollTo().performClick()
        regle.onNodeWithText(app.getString(R.string.signature)).assertIsDisplayed()
        regle.onNodeWithText("Quoi de neuf").performClick()
        regle.onNodeWithText("0.1", substring = true).assertIsDisplayed()
        repeat(3) { regle.onNodeWithContentDescription("Retour").performClick() }
        regle.onNodeWithText(app.getString(R.string.vide_titre)).assertIsDisplayed()
    }

    private fun photographier() {
        regle.onNodeWithContentDescription(texte(R.string.photo_prendre)).performClick()
        regle.waitForIdle()
    }

    private fun toucher(id: Int) = regle.onNodeWithText(texte(id)).performClick()

    @Test fun `ouvrir, photographier, envoyer`() {
        val atelier = ouvrir(surPhoto = true)
        regle.onNodeWithText(texte(R.string.page_cadrer)).assertIsDisplayed()
        regle.runOnIdle { appareil.viseur!!.contour = AppareilDEssai.PAGE }
        regle.onNodeWithText(texte(R.string.page_trouvee)).assertIsDisplayed()
        photographier()
        assertNull(appareil.viseur) // éteint dès que la photo est prise
        regle.onNodeWithText(texte(R.string.photo_reprendre)).assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.page_non_trouvee)).assertDoesNotExist()
        taper("EDF")
        toucher(R.string.envoyer)
        regle.onNodeWithText(texte(R.string.arrive, "EDF", "Factures / 2027-01")).assertIsDisplayed()
        regle.onNodeWithText("Factures de janvier 2027").assertIsDisplayed() // l'accueil, par défaut : le papier y est déjà
        regle.onNodeWithText("EDF").assertIsDisplayed()
        assertArrayEquals(pdfDEssai("Photo 1"), faux.fichiers["Factures/2027-01/EDF 2027-01-15.pdf"])
        assertTrue(atelier.depot.papiers.value.isEmpty())
        regle.onNodeWithContentDescription(texte(R.string.scanner)).performClick()
        regle.onNodeWithContentDescription(texte(R.string.photo_prendre)).assertIsDisplayed()
    }

    @Test @Config(fontScale = 2f) fun `en gros texte, l'image en direct ne change pas de taille`() {
        ouvrir(surPhoto = true)
        val lumiere = regle.onNodeWithContentDescription(texte(R.string.lumiere_allumer))
        val avant = lumiere.getUnclippedBoundsInRoot()
        regle.runOnIdle { appareil.viseur!!.contour = AppareilDEssai.PAGE }
        regle.onNodeWithText(texte(R.string.page_trouvee)).assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.page_cadrer_aide)).assertDoesNotExist()
        assertEquals(avant, lumiere.getUnclippedBoundsInRoot())
    }

    @Test fun `sans page trouvee, la photo est gardee entiere et l'app le dit`() {
        numeriseur.pageTrouvee = false
        val atelier = ouvrir(surPhoto = true)
        photographier()
        regle.onNodeWithText(texte(R.string.page_non_trouvee)).assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.page_non_trouvee_aide)).assertIsDisplayed()
        assertEquals(1, atelier.depot.papiers.value.size)
        // Retrouvé tel quel si Android ferme l'app.
        val relu = Depot(File(app.filesDir, "papiers")).papiers.value.single()
        assertTrue(relu.photo && !relu.pageTrouvee)
    }

    @Test fun `reprendre la photo garde ce qui est tape, et l'ancienne jusqu'a la nouvelle`() {
        val atelier = ouvrir(surPhoto = true)
        photographier()
        taper("EDF", "28122026")
        val ancien = atelier.depot.papiers.value.single().id
        toucher(R.string.photo_reprendre)
        assertEquals(listOf(ancien), atelier.depot.papiers.value.map { it.id })
        regle.onNodeWithContentDescription(texte(R.string.photo_annuler)).performClick()
        regle.onNodeWithText("EDF 2026-12-28.pdf").assertIsDisplayed()

        toucher(R.string.photo_reprendre)
        numeriseur.panne = IllegalStateException()
        photographier()
        assertEquals(listOf(ancien), atelier.depot.papiers.value.map { it.id })
        numeriseur.panne = null
        photographier()
        regle.onNodeWithText("EDF 2026-12-28.pdf").assertIsDisplayed()
        val nouveau = atelier.depot.papiers.value.single()
        assertNotEquals(ancien, nouveau.id)
        assertArrayEquals(pdfDEssai("Photo 2"), atelier.depot.pdf(nouveau.id).readBytes())
    }

    private val papierLisible = listOf("Eau du Test", "Facture du 28/12/2026", "Merci de votre confiance, à bientôt")

    private fun attendre(texte: String) {
        regle.waitUntil(5_000) { regle.onAllNodesWithText(texte).fetchSemanticsNodes().isNotEmpty() }
        regle.onNodeWithText(texte).assertIsDisplayed()
    }

    @Test fun `le titre et la date se remplissent tout seuls`() {
        lecteurDeTexte.lignes = papierLisible
        ouvrir(surPhoto = true)
        photographier()
        regle.onNodeWithText(texte(R.string.titre_et_date_lus)).assertIsDisplayed()
        regle.onNodeWithText("Eau du Test 2026-12-28.pdf").assertIsDisplayed()
        regle.onNodeWithText("28/12/2026").assertIsDisplayed()
        // Corriger le titre : il ne reste que la date à signaler.
        regle.onNodeWithContentDescription(texte(R.string.titre)).performTextReplacement("Eau")
        regle.onNodeWithText(texte(R.string.date_lue)).assertIsDisplayed()
        toucher(R.string.envoyer)
        regle.onNodeWithText(texte(R.string.arrive, "Eau", "Factures / 2026-12")).assertIsDisplayed()
    }

    @Test fun `une date non trouvee se signale, jusqu'a ce qu'on y touche`() {
        lecteurDeTexte.lignes = listOf("Eau du Test", "À payer avant le 30/01/2027")
        ouvrir(surPhoto = true)
        photographier()
        regle.onNodeWithText(texte(R.string.date_absente)).assertIsDisplayed()
        regle.onNodeWithText("Eau du Test 2027-01-15.pdf").assertIsDisplayed()
        regle.onNodeWithContentDescription(texte(R.string.date)).performClick()
        regle.onNodeWithText(texte(R.string.date_absente)).assertDoesNotExist()
        regle.onNodeWithText(texte(R.string.date_aide)).assertIsDisplayed()
        regle.onNodeWithText("Eau du Test 2027-01-15.pdf").assertIsDisplayed()
    }

    @Test fun `ce qu'on tape pendant la lecture reste`() {
        lecteurDeTexte.lignes = papierLisible
        lecteurDeTexte.barriere = CountDownLatch(1)
        ouvrir(surPhoto = true, io = Dispatchers.IO)
        photographier()
        attendre(texte(R.string.lecture_en_cours))
        regle.onNodeWithText("15/01/2027").assertIsDisplayed() // grisée, en exemple
        taper("À moi")
        regle.onNodeWithText("À moi 2027-01-15.pdf").assertIsDisplayed()
        lecteurDeTexte.barriere!!.countDown()
        attendre(texte(R.string.date_lue))
        regle.onNodeWithText("À moi 2026-12-28.pdf").assertIsDisplayed()
    }

    @Test fun `envoyer sans attendre la fin de la lecture garde le nom affiche`() {
        lecteurDeTexte.lignes = papierLisible
        lecteurDeTexte.barriere = CountDownLatch(1)
        ouvrir(surPhoto = true, io = Dispatchers.IO)
        photographier()
        attendre(texte(R.string.lecture_en_cours))
        toucher(R.string.envoyer)
        regle.waitForIdle()
        assertTrue(faux.fichiers.keys.none { it.endsWith(".pdf") }) // il attend son texte
        lecteurDeTexte.barriere!!.countDown()
        attendre(texte(R.string.arrive, "2027-01-15", "Factures / 2027-01"))
        assertEquals(listOf("Factures/2027-01/2027-01-15.pdf"), faux.fichiers.keys.filter { it.endsWith(".pdf") })
    }

    @Test fun `reprendre la photo relit le papier`() {
        lecteurDeTexte.lignes = papierLisible
        ouvrir(surPhoto = true)
        photographier()
        lecteurDeTexte.lignes = listOf("Garage Essai", "Merci de votre confiance, à bientôt")
        toucher(R.string.photo_reprendre)
        photographier()
        regle.onNodeWithText("Garage Essai 2027-01-15.pdf").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.date_absente)).assertIsDisplayed()
    }

    private val factureSansNomLisible = listOf("Merci pour votre achat", "Facture du 28/12/2026", "Gaz du Test, service clients", "gazdutest.fr")

    @Test fun `un autre titre se choisit d'un appui`() {
        lecteurDeTexte.lignes = factureSansNomLisible
        ouvrir(surPhoto = true)
        photographier()
        regle.onNodeWithText("Facture Gaz du Test 2026-12-28.pdf").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.titres_possibles)).assertIsDisplayed()
        regle.onNode(hasText("Gaz du Test") and isSelectable()).assertIsNotSelected().performClick().assertIsSelected()
        regle.onNodeWithText("Gaz du Test 2026-12-28.pdf").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.date_lue)).assertIsDisplayed() // c'est lui qui a choisi le titre
        toucher(R.string.envoyer)
        assertTrue("Factures/2026-12/Gaz du Test 2026-12-28.pdf" in faux.fichiers)
    }

    @Test fun `sans autre titre a proposer, la rangee n'apparait pas`() {
        lecteurDeTexte.lignes = listOf("Eau du Test", "Le 28/12/2026")
        ouvrir(surPhoto = true)
        photographier()
        regle.onNodeWithText(texte(R.string.titres_possibles)).assertDoesNotExist()
    }

    @Test fun `un titre donne revient pour la meme entreprise, jusqu'a la deconnexion`() {
        lecteurDeTexte.lignes = factureSansNomLisible
        val atelier = ouvrir(surPhoto = true)
        regle.runOnIdle { atelier.reglages.choisirPhotoApresEnvoi(true) }
        repeat(2) {
            photographier()
            regle.onNodeWithText("Facture Gaz du Test 2026-12-28.pdf").assertIsDisplayed()
            regle.onNodeWithContentDescription(texte(R.string.titre)).performTextReplacement("Chauffage")
            toucher(R.string.envoyer)
            regle.waitForIdle()
        }
        photographier()
        regle.onNodeWithText("Chauffage 2026-12-28.pdf").assertIsDisplayed()
        val memoire = File(app.filesDir, "titres.json")
        assertTrue(memoire.exists())
        toucher(R.string.envoyer)
        regle.onNodeWithContentDescription(texte(R.string.accueil)).performClick()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Se déconnecter").performClick()
        regle.onAllNodesWithText("Se déconnecter")[1].performClick()
        regle.waitForIdle()
        assertFalse(memoire.exists())
    }

    @Test fun `l'apercu s'ouvre en grand, s'agrandit, et se referme sans rien perdre`() {
        ouvrir(surPhoto = true)
        photographier()
        taper("À moi")
        val grand = { regle.onNodeWithContentDescription(texte(R.string.apercu)) }
        regle.onNodeWithContentDescription(texte(R.string.apercu_voir)).performClick()
        grand().assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.apercu_aide)).assertIsDisplayed()
        val avant = grand().fetchSemanticsNode().size
        grand().performTouchInput { doubleClick() }
        grand().performTouchInput { pinch(center - Offset(50f, 0f), center - Offset(200f, 0f), center + Offset(50f, 0f), center + Offset(200f, 0f)) }
        grand().performTouchInput { swipeLeft() }
        assertEquals(avant, grand().fetchSemanticsNode().size) // la page bouge, pas l'écran
        regle.onNodeWithContentDescription(texte(R.string.apercu_fermer)).performClick()
        grand().assertDoesNotExist()
        regle.onNodeWithText("À moi 2027-01-15.pdf").assertIsDisplayed()

        regle.onNodeWithContentDescription(texte(R.string.apercu_voir)).performClick()
        regle.onNode(hasText(texte(R.string.photo_reprendre)) and hasAnyAncestor(isDialog())).performClick()
        photographier()
        grand().assertDoesNotExist()
        regle.onNodeWithText("À moi 2027-01-15.pdf").assertIsDisplayed()
    }

    @Test fun `quitter une photo pas envoyee demande confirmation`() {
        val atelier = ouvrir(surPhoto = true)
        photographier()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText(texte(R.string.abandon_texte)).assertIsDisplayed()
        regle.onNodeWithText("Annuler").performClick()
        assertEquals(1, atelier.depot.papiers.value.size)
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNode(hasText(texte(R.string.supprimer)) and hasClickAction()).performClick()
        regle.onNodeWithContentDescription(texte(R.string.photo_prendre)).assertIsDisplayed()
        assertTrue(atelier.depot.papiers.value.isEmpty())
    }

    @Test fun `une photo ratee est annoncee, et on peut recommencer`() {
        val atelier = ouvrir(surPhoto = true)
        val bonne = appareil.photo
        for (rate in listOf<() -> Unit>({ appareil.photo = null }, { appareil.photo = bonne; numeriseur.panne = OutOfMemoryError() })) {
            rate()
            photographier()
            regle.onNodeWithText(texte(R.string.photo_ratee)).assertIsDisplayed()
            regle.onNodeWithContentDescription(texte(R.string.photo_prendre)).assertIsEnabled()
        }
        assertTrue(atelier.depot.papiers.value.isEmpty())
        numeriseur.panne = null
        photographier()
        assertEquals(1, atelier.depot.papiers.value.size)
    }

    @Test fun `on peut choisir de revenir a la photo apres l'envoi`() {
        val atelier = ouvrir()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText(texte(R.string.photo)).performScrollTo().performClick()
        assertTrue(Reglages(app).photoApresEnvoi)
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithContentDescription(texte(R.string.scanner)).performClick()
        photographier()
        taper("EDF")
        toucher(R.string.envoyer)
        regle.onNodeWithText(texte(R.string.arrive, "EDF", "Factures / 2027-01")).assertIsDisplayed()
        regle.onNodeWithContentDescription(texte(R.string.photo_prendre)).assertIsDisplayed()

        // Un papier qui ne part pas ne passe pas inaperçu.
        faux.auLieuDeRanger = { MockResponse(code = 503) }
        photographier()
        regle.onNodeWithText(texte(R.string.arrive, "EDF", "Factures / 2027-01")).assertDoesNotExist() // il cacherait « Envoyer »
        taper("Eau")
        toucher(R.string.envoyer)
        // Le bandeau vient quand l'envoi a échoué, un instant après l'écran : on l'attend, mais pas pour toujours.
        val attente = texte(R.string.attente_photo, "Eau", texte(R.string.raison_serveur))
        regle.waitUntil(5_000) { regle.onAllNodesWithText(attente).fetchSemanticsNodes().isNotEmpty() }
        regle.onNodeWithText(attente).assertIsDisplayed()
        regle.onNodeWithContentDescription(texte(R.string.photo_prendre)).assertIsDisplayed()
        assertEquals(1, atelier.depot.papiers.value.size)
    }

    @Test fun `l'appareil photo bloque s'explique, et l'accueil reste accessible`() {
        ouvrir(surPhoto = true, permise = false)
        regle.onNodeWithText(texte(R.string.photo_bloquee)).assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.photo_autoriser)).assertIsDisplayed()
        regle.onNodeWithContentDescription(texte(R.string.photo_prendre)).assertDoesNotExist()
        assertNull(appareil.viseur)
        assertTrue(Reglages(app).photoDemandee)
        regle.onNodeWithContentDescription(texte(R.string.accueil)).performClick()
        regle.onNodeWithText(texte(R.string.vide_titre)).assertIsDisplayed()
    }

    @Test fun `un appareil photo en panne se relance, la lumiere s'allume`() {
        ouvrir(surPhoto = true)
        regle.onNodeWithContentDescription(texte(R.string.lumiere_allumer)).performClick()
        regle.onNodeWithContentDescription(texte(R.string.lumiere_eteindre)).assertIsDisplayed()
        regle.runOnIdle { appareil.viseur!!.enPanne = true }
        regle.onNodeWithText(texte(R.string.photo_panne)).assertIsDisplayed()
        toucher(R.string.photo_reessayer)
        regle.onNodeWithContentDescription(texte(R.string.photo_prendre)).assertIsEnabled()
    }

    @Test fun `un PDF partage n'allume pas l'appareil photo`() {
        val atelier = ouvrir(surPhoto = true)
        atelier.recevoir()
        assertNull(appareil.viseur)
        regle.onNodeWithText(texte(R.string.autre_pdf)).assertIsDisplayed()
        regle.onNodeWithContentDescription("Retour").performClick() // l'original existe ailleurs : pas de question
        assertTrue(atelier.depot.papiers.value.isEmpty())
    }

    @Test fun `l'accueil montre les papiers du Nextcloud`() {
        for (c in listOf("Factures/2027-01/Facture EDF 2027-01-12.pdf", "Factures/2026-12/Vieille 2026-12-28.pdf", "Garanties/2026-12/Lave-linge 2026-12-28.pdf", "Maison/Travaux/"))
            faux.deposer(c)
        val atelier = ouvrir()
        regle.onNodeWithText("Factures de janvier 2027").assertIsDisplayed()
        regle.onNodeWithText("Facture EDF").assertIsDisplayed()
        regle.onNodeWithText("12 janvier").assertIsDisplayed()
        regle.onNodeWithText("Vieille").assertDoesNotExist()
        regle.onNodeWithText("28 décembre 2026").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.autres_derniers)).assertDoesNotExist()

        atelier.recevoir()
        taper("Devis toiture", "09012027")
        regle.onNodeWithText(texte(R.string.autre)).performClick()
        regle.onNodeWithText("Maison").performClick()
        regle.onNodeWithText("Travaux").performClick()
        regle.onNodeWithText(texte(R.string.ranger_ici, "Travaux")).performClick()
        toucher(R.string.envoyer)
        regle.onNodeWithText(texte(R.string.autres_derniers)).assertIsDisplayed()
        regle.onNodeWithText("Maison / Travaux / 2027-01 · 9 janvier").assertIsDisplayed()
    }

    @Test fun `un mois sans facture le dit, avec le bon article`() {
        faux.deposer("Garanties/2027-01/Bouilloire 2027-01-02.pdf")
        ouvrir(jour = LocalDate.of(2027, 4, 1))
        regle.onNodeWithText("Factures d'avril 2027").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.factures_aucune)).assertIsDisplayed()
    }

    @Test fun `sans serveur, l'accueil montre la derniere liste et le dit`() {
        faux.deposer("Factures/2027-01/Facture EDF 2027-01-12.pdf")
        val atelier = ouvrir()
        regle.onNodeWithText("Facture EDF").assertIsDisplayed()
        faux.close()
        regle.runOnIdle { atelier.revenir() }
        regle.onNodeWithText(texte(R.string.liste_serveur), substring = true).assertIsDisplayed()
        regle.onNodeWithText("Facture EDF").assertIsDisplayed()
    }

    @Test fun `des garanties illisibles ne cachent pas les factures`() {
        faux.deposer("Factures/2027-01/Facture EDF 2027-01-12.pdf")
        Reglages(app).changerDossier(Bouton.GARANTIES, "Prive/../Garanties")
        ouvrir()
        regle.onNodeWithText("Facture EDF").assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.liste_incomplete), substring = true).assertIsDisplayed()
    }

    private fun installer(paquet: String) {
        val lecteur = ComponentName(paquet, "$paquet.Lecteur")
        shadowOf(app.packageManager).addActivityIfNotPresent(lecteur)
        shadowOf(app.packageManager).addIntentFilterForActivity(
            lecteur, IntentFilter(Intent.ACTION_VIEW).apply { addCategory(Intent.CATEGORY_DEFAULT); addDataScheme("content"); addDataType("application/pdf") },
        )
    }

    private fun demande(): Intent? = shadowOf(app).nextStartedActivity
    private fun copies() = LecteurDuTelephone.dossier(app).list().orEmpty().toList()

    @Test fun `toucher un papier l'ouvre dans le lecteur de PDF, et la copie s'efface au retour`() {
        faux.deposer("Factures/2027-01/Facture EDF 2027-01-12.pdf", pdfDEssai())
        val atelier = ouvrir()
        // Scanface sait recevoir un PDF, mais ne se propose pas elle-même.
        regle.onNodeWithText("Facture EDF").performClick()
        regle.onNodeWithText(texte(R.string.ouvrir_sans_lecteur)).assertIsDisplayed()
        assertNull(demande())

        installer("lecteur.un")
        regle.onNodeWithText("Facture EDF").performClick()
        regle.waitForIdle()
        val ouvert = demande()!!
        assertEquals("lecteur.un", ouvert.component!!.packageName)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, ouvert.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
        assertEquals("content://${app.packageName}.fichiers/ouverts/Facture EDF 2027-01-12.pdf", Uri.decode(ouvert.dataString))
        assertEquals(listOf("Facture EDF 2027-01-12.pdf"), copies())
        assertArrayEquals(pdfDEssai(), File(LecteurDuTelephone.dossier(app), copies().single()).readBytes())

        regle.runOnIdle { atelier.revenir() }
        assertTrue(copies().isEmpty())
        assertArrayEquals(pdfDEssai(), faux.fichiers["Factures/2027-01/Facture EDF 2027-01-12.pdf"])

        installer("lecteur.deux") // deux lecteurs, aucun choisi d'habitude : Android demande, sans proposer Scanface
        regle.onNodeWithText("Facture EDF").performClick()
        regle.waitForIdle()
        val choix = demande()!!
        if (choix.action == Intent.ACTION_CHOOSER) {
            assertEquals(MainActivity::class.java.name, (choix.getParcelableArrayExtra(Intent.EXTRA_EXCLUDE_COMPONENTS)!!.single() as ComponentName).className)
        } else {
            assertNotEquals(app.packageName, choix.component!!.packageName)
        }
    }

    @Test fun `un papier disparu du Nextcloud le dit, et quitte l'accueil`() {
        faux.deposer("Factures/2027-01/Facture EDF 2027-01-12.pdf")
        ouvrir()
        regle.onNodeWithText("Facture EDF").assertIsDisplayed()
        faux.fichiers.remove("Factures/2027-01/Facture EDF 2027-01-12.pdf")
        regle.onNodeWithText("Facture EDF").performClick()
        regle.onNodeWithText(texte(R.string.ouvrir_absent)).assertIsDisplayed()
        regle.onNodeWithText("Facture EDF").assertDoesNotExist()
        assertTrue(copies().isEmpty())
    }

    @Test fun `les reglages se retrouvent`() {
        Reglages(app).choisirAccent(Accent.SAPIN)
        assertEquals(Accent.SAPIN, Reglages(app).accent)
    }

    /** « À propos » ne peut pas dire « Rien » si l'app a accès à Internet, ni l'inverse. Ici : le Nextcloud, et lui seul. */
    @Test fun `A propos dit vrai sur Internet`() {
        val permissions = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        val envois = FICHE(app.resources).envois
        assertEquals(Manifest.permission.INTERNET in permissions, envois.isNotEmpty())
        assertEquals(listOf("Ton Nextcloud"), envois.map { it.vers })
    }

    @Test fun `Scanface est propose pour un PDF, et seulement pour un PDF`() {
        fun propose(action: String, type: String) = app.packageManager.queryIntentActivities(
            Intent(action).setDataAndType(if (action == Intent.ACTION_VIEW) Uri.parse("content://mail/1") else null, type).setPackage(app.packageName), 0,
        ).any { it.activityInfo.name == MainActivity::class.java.name }
        assertTrue(propose(Intent.ACTION_SEND, "application/pdf"))
        assertTrue(propose(Intent.ACTION_VIEW, "application/pdf"))
        assertTrue(!propose(Intent.ACTION_SEND, "image/jpeg"))
    }

    @Test fun `le journal a les memes lignes dans les deux langues`() {
        val texte = app.assets.open(Journal.FICHIER).bufferedReader().use { it.readText() }
        val (fr, en) = Journal.lire(texte, francais = true) to Journal.lire(texte, francais = false)
        assertTrue(fr.isNotEmpty())
        assertEquals(fr.map { it.changements.size }, en.map { it.changements.size })
    }
}
