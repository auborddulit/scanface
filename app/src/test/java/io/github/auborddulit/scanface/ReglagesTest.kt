package io.github.auborddulit.scanface

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.auborddulit.scanface.papiers.DossierMois
import io.github.auborddulit.scanface.papiers.FormeMois
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Les boutons de « Ranger dans », quand la langue de l'app change. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class ReglagesTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = app.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    private fun enFrancais() = RuntimeEnvironment.setQualifiers("+fr")
    private fun lus(r: Reglages) = r.boutons.map { it.nom to it.dossier }

    @Test fun `les noms et les dossiers de depart suivent la langue, sans rouvrir l'app`() {
        val reglages = Reglages(app)
        assertEquals(listOf("Invoices" to "Invoices", "Warranties" to "Warranties"), lus(reglages))
        enFrancais()
        assertEquals(listOf("Factures" to "Factures", "Garanties" to "Garanties"), lus(reglages))
    }

    @Test fun `un dossier choisi, ou qui a servi, ne change plus`() {
        val reglages = Reglages(app)
        reglages.changerDossier(Bouton.FACTURES, "Maison")
        reglages.retenirChoix(Bouton.GARANTIES, "Warranties")
        enFrancais()
        val attendus = listOf("Factures" to "Maison", "Garanties" to "Warranties")
        assertEquals(attendus, lus(reglages))
        assertEquals(attendus, lus(Reglages(app)))
    }

    @Test fun `les boutons de la version 0_1_8 sont repris, et le dossier reste en anglais est corrige`() {
        prefs.edit().putString("dernier_choix", "factures").putString(
            "boutons",
            """[{"id":"factures","nom":"Invoices","dossier":"Maison"},{"id":"garanties","nom":"Warranties","dossier":"Warranties"},{"id":"x","nom":"Travaux","dossier":"Maison/Travaux"}]""",
        ).commit()
        enFrancais()
        val attendus = listOf("Factures" to "Maison", "Garanties" to "Garanties", "Travaux" to "Maison/Travaux")
        assertEquals(attendus, lus(Reglages(app)))
        Reglages(app).retenirChoix(Bouton.FACTURES, "Maison")
        assertEquals(attendus, lus(Reglages(app)))
    }

    @Test fun `le dossier du mois est propre a chaque bouton, et garde la langue de ses mois`() {
        enFrancais()
        val fevrier = java.time.LocalDate.of(2027, 2, 1)
        Reglages(app).apply {
            changerMois(Bouton.FACTURES, DossierMois(FormeMois.NOM_ANNEE, langueDesMois()))
            changerMois(Bouton.GARANTIES, null)
            changerMois(Bouton.AUTRE, null)
        }
        RuntimeEnvironment.setQualifiers("+en")
        val relus = Reglages(app)
        assertEquals(listOf("février 2027", null), relus.boutons.map { it.mois?.nom(fevrier) })
        assertEquals(null, relus.autreMois)
        relus.changerDossier(Bouton.GARANTIES, "Maison")
        assertEquals(listOf("février 2027", null), Reglages(app).boutons.map { it.mois?.nom(fevrier) })
    }
}
