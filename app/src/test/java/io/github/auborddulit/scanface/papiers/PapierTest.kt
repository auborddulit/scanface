package io.github.auborddulit.scanface.papiers

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PapierTest {
    private val jour = LocalDate.of(2027, 1, 1)
    private fun papier(titre: String, date: LocalDate = LocalDate.of(2027, 1, 12), dossier: String = "Factures") =
        Papier("1", titre, date, dossier, "factures", "x.pdf", 1, Etat.EN_ATTENTE, 0)

    @Test fun `le nom est le titre puis la date`() {
        assertEquals("Facture EDF 2027-01-12.pdf", papier("Facture EDF").nomDuFichier)
        assertEquals("2027-01-12.pdf", papier("  ").nomDuFichier)
    }

    @Test fun `le mois est celui du papier, pas celui de l'envoi`() {
        assertEquals("Factures/2026-12", papier("x", LocalDate.of(2026, 12, 28)).dossierFinal)
        assertEquals("Maison/Travaux/2027-01", papier("x", dossier = "Maison/Travaux").dossierFinal)
    }

    @Test fun `le dossier du mois s'ecrit de quatre facons, ou pas du tout`() {
        fun ou(forme: FormeMois, langue: String) = papier("x", LocalDate.of(2027, 2, 3)).copy(mois = DossierMois(forme, langue)).dossierFinal
        assertEquals("Factures/2027-02", ou(FormeMois.ANNEE_MOIS, "fr"))
        assertEquals("Factures/2027-02 février", ou(FormeMois.ANNEE_MOIS_NOM, "fr"))
        assertEquals("Factures/2027-02 February", ou(FormeMois.ANNEE_MOIS_NOM, "en"))
        assertEquals("Factures/02-2027", ou(FormeMois.MOIS_ANNEE, "fr"))
        assertEquals("Factures/février 2027", ou(FormeMois.NOM_ANNEE, "fr"))
        assertEquals("Factures", papier("x").copy(mois = null).dossierFinal)
    }

    @Test fun `le choix du dossier du mois se garde`() {
        for (m in FormeMois.entries.map { DossierMois(it, "fr") } + null) assertEquals(m, DossierMois.lire(m.enCle()))
        assertEquals("avant ce réglage", DossierMois.DEFAUT, DossierMois.lire(null))
    }

    @Test fun `le titre donne toujours un nom de fichier valable`() {
        assertEquals("Facture 12 2026 2027-01-12.pdf", papier("Facture 12/2026 ?").nomDuFichier)
        assertEquals("EDF 3.2 2027-01-12.pdf", papier("..EDF 3.2..").nomDuFichier)
        val long = papier("🧾".repeat(200)).nomDuFichier
        assertEquals("🧾".repeat(80) + " 2027-01-12.pdf", long)
    }

    @Test fun `un papier ne s'ecrit pas dans un journal`() {
        assertFalse("EDF" in papier("Facture EDF").toString())
    }

    @Test fun `la date se tape en chiffres`() {
        assertEquals(LocalDate.of(2027, 1, 12), DateTapee.lire("12012027", jour))
        assertEquals("12012027", DateTapee.ecrire(LocalDate.of(2027, 1, 12)))
        assertEquals(LocalDate.of(2024, 2, 29), DateTapee.lire("29022024", jour))
        for (faux in listOf("", "1201202", "31022027", "12132027", "12012072", "12010027")) assertNull(faux, DateTapee.lire(faux, jour))
    }

    @Test fun `la marque d'un PDF se reconnait`() {
        val f = java.io.File.createTempFile("essai", null).apply { deleteOnExit() }
        f.writeText("\n\n%PDF-1.7"); assertTrue(LecteurAndroid.commencePar(f, "%PDF-"))
        f.writeText("PK..."); assertFalse(LecteurAndroid.commencePar(f, "%PDF-"))
        f.writeText(""); assertFalse(LecteurAndroid.commencePar(f, "%PDF-"))
    }
}
