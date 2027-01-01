package io.github.auborddulit.scanface.papiers

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.auborddulit.scanface.page.Boite
import io.github.auborddulit.scanface.page.LectureDuPapier
import io.github.auborddulit.scanface.page.Mot
import io.github.auborddulit.scanface.page.PageLue
import io.github.auborddulit.scanface.page.PageScannee
import io.github.auborddulit.scanface.page.PdfUnePage
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** De vrais PDF, au contenu inventé. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TexteDuPdfTest {
    private val lecteur = LecteurAndroid(ApplicationProvider.getApplicationContext())

    private fun lire(nom: String) = lecteur.texte(File(javaClass.getResource("/pdf/$nom.pdf")!!.toURI()))
    private val aujourdhui = LocalDate.of(2027, 1, 15)

    @Test fun `une facture recue en PDF donne son titre et sa date`() {
        // « protege » : le même, chiffré (AES-256) mais sans mot de passe à l'ouverture, comme certaines factures.
        for (nom in listOf("texte", "protege")) {
            val lu = LectureDuPapier.lire(lire(nom)!!.mots, aujourdhui)
            assertEquals(nom, "Facture Électricité du Test" to LocalDate.of(2026, 12, 4), lu.titre to lu.date)
        }
    }

    @Test fun `un PDF presque sans texte sera lu comme une photo`() = assertNull(lire("image"))

    /** Le PDF d'une photo, relu par un autre logiciel que celui qui l'a écrit. */
    @Test fun `le texte ajoute au PDF d'une photo se retrouve, a sa place`() {
        val place = Boite(100, 200, 900, 240)
        val lue = PageLue(listOf(Mot("Électricité", Boite(100, 200, 400, 240), place, 90f), Mot("Exempleville", Boite(450, 200, 900, 240), place, 90f)), 1000, 1414)
        val pdf = File.createTempFile("essai", ".pdf")
        pdf.writeBytes(PdfUnePage.ecrire(PageScannee(ByteArray(50), 1000, 1414, grise = true, trouvee = true), lue))
        val relu = lecteur.texte(pdf)!!
        assertEquals(listOf("Électricité", "Exempleville"), relu.mots.map { it.texte })
        assertEquals(450.0 / 1000, relu.mots[1].boite.gauche.toDouble() / relu.largeur, 0.01)
        assertEquals(900.0 / 1000, relu.mots[1].boite.droite.toDouble() / relu.largeur, 0.03)
    }
}
