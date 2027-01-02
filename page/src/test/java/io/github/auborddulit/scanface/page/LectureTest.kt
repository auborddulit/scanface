package io.github.auborddulit.scanface.page

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Les papiers de `resources/lecture` sont inventés, puis lus par le vrai Tesseract, en français et en anglais. */
class LectureTest {
    private val aujourdhui = LocalDate.of(2027, 1, 15)

    private fun papier(nom: String): List<Mot> = tsv(javaClass.getResource("/lecture/$nom.tsv")!!.readText())

    private val erreurs = mutableListOf<String>()

    private fun attendre(nom: String, titre: String?, date: String?) {
        val lu = LectureDuPapier.lire(papier(nom), aujourdhui)
        if (lu.titre != titre || lu.date != date?.let(LocalDate::parse)) erreurs += "$nom : $lu"
    }

    @Test fun `douze papiers, chacun sa mise en page`() {
        attendre("energie", "Électra Énergie", "2026-12-28")
        attendre("plombier", "Facture Plomberie Dupont-Test", "2026-11-05")
        attendre("ticket", "BRICO TEST", "2026-12-28")
        attendre("mobile", "Mobilis", "2026-12-03")
        attendre("garantie", "Certificat de garantie", "2027-01-12")
        attendre("anglais", "Invoice Acme Test Ltd", "2026-12-28")
        attendre("us", "Sample Store", "2026-12-28")
        attendre("assurance", "Mutuelle des Essais", "2026-12-02")
        attendre("sansdate", "Garage du Test", null)
        attendre("boutique", "Facture boutique-exemple", "2026-12-28")
        attendre("echeance", "Eau du Test", null) // la seule date est celle du paiement
        attendre("deuxlignes", "Attestation d'assurance habitation", "2026-02-01")
        assertEquals(emptyList<String>(), erreurs) // tout montrer d'un coup
    }

    /** Photographiés de biais, flous et mal éclairés, puis redressés par l'app avant d'être lus. */
    @Test fun `dix papiers photographies`() {
        attendre("photo-telecom", "Facture Nuage Télécom", "2026-12-04")
        attendre("photo-boulangerie", "Boulangerie Fictive", "2026-11-30")
        attendre("photo-controle", "Attestation de contrôle technique", "2026-10-09")
        attendre("photo-commande", "Order confirmation", "2026-12-21")
        attendre("photo-taxe", "AVIS DE TAXE FONCIÈRE 2026", "2026-08-31")
        attendre("photo-ateliers", "ATELIERS MODÈLE", "2026-12-15")
        attendre("photo-clinique", "Clinique Fictive", "2026-09-22")
        attendre("photo-loyer", "Quittance de loyer", "2026-12-01")
        attendre("photo-velo", "Maison du Vélo", "2026-06-03")
        attendre("photo-warranty", "Warranty card", "2026-07-02")
        assertEquals(emptyList<String>(), erreurs)
    }

    /** Le nom de l'entreprise est un dessin, illisible : il se retrouve ailleurs sur le papier. */
    @Test fun `vingt papiers dont le nom est un logo`() {
        attendre("logo-electricite", "Facture Voltexemple", "2027-01-04")
        attendre("logo-bonjour", "Facture Luna Mobile", "2027-01-02")
        attendre("logo-eau", "Facture Aqua Fictive", "2026-12-18")
        attendre("logo-bricolage", "Facture Bricofaux", "2026-12-27")
        attendre("logo-mutuelle", "Avis d'échéance", "2026-12-10")
        attendre("logo-devis", "Devis Plomberie Témoin", "2026-11-20")
        attendre("logo-marche", "Facture Marchefictif", "2026-12-29")
        attendre("logo-fibre", "Facture Fibrexemple", "2027-01-05")
        attendre("logo-garage", "Facture Garage Témoin", "2026-12-11")
        attendre("logo-gaz", "Facture Gaz du Test", "2026-12-15")
        attendre("logo-chaussures", "Facture Chaussures Fictives", "2026-12-22")
        attendre("logo-optique", "Optique Témoin", "2026-12-08")
        attendre("logo-gadgets", "Invoice Example Gadgets", "2026-12-19")
        attendre("logo-fonds", "Appel de fonds - 1er trimestre 2027", "2026-12-28")
        attendre("logo-internet", "Facture Téléfictif", "2027-01-06")
        attendre("logo-mobilier", "Facture Mobilier Lambda", "2026-10-30")
        attendre("logo-serrurerie", "Facture Serrurerie Bidon", "2026-09-14")
        attendre("logo-train", "Facture Trainfictif", "2026-11-08")
        attendre("logo-ecole", "Attestation de scolarité", "2026-09-03")
        attendre("logo-electromenager", "Facture Electro Zéta", "2026-12-05")
        assertEquals(emptyList<String>(), erreurs)
    }

    private fun lire(nom: String, vararg connus: TitreConnu) = LectureDuPapier.lire(papier(nom), aujourdhui, connus.toList())

    @Test fun `les autres titres possibles sont proposes, celui choisi en premier`() {
        assertEquals(listOf("Facture Gaz du Test", "Facture de gaz naturel", "L'énergie proche de vous", "Gaz du Test", "Facture"), lire("logo-gaz").autres)
        assertEquals(emptyList<String>(), LectureDuPapier.lire(emptyList(), aujourdhui).autres)
    }

    @Test fun `un titre deja donne revient pour la meme entreprise`() {
        // Le titre ne se lit pas sur le papier : il faut l'avoir donné deux fois pour qu'il s'impose.
        assertEquals("Chauffage maison", lire("logo-gaz", TitreConnu("Chauffage maison", "gazdutest", 2)).titre)
        val une = lire("logo-gaz", TitreConnu("Chauffage maison", "gazdutest", 1))
        assertEquals("Facture Gaz du Test" to true, une.titre to ("Chauffage maison" in une.autres))
        assertEquals("Gaz du Test maison", lire("logo-gaz", TitreConnu("Gaz du Test maison", "gazdutest", 2)).titre)
    }

    @Test fun `un titre deja donne se reconnait a ses mots, meme sans entreprise`() {
        assertEquals("Fictif Immobilier", lire("logo-fonds", TitreConnu("Fictif Immobilier", null)).titre)
    }

    @Test fun `le titre d'une autre entreprise, ou trop banal, ne sert pas`() {
        for (connu in listOf(TitreConnu("Abonnement", "voltexemple", 5), TitreConnu("Facture", null, 5), TitreConnu("Gaz du Test novembre", "gazdutest", 5), TitreConnu("Dentiste", null, 9))) {
            val lu = lire("logo-gaz", connu)
            assertEquals(connu.titre, lire("logo-gaz").let { it.titre to it.autres }, lu.titre to lu.autres)
        }
    }

    /** Une page écrite à la main : chaque ligne fait 20 points de haut, et chaque lettre 10 de large. */
    private fun page(vararg lignes: String) = lignes.flatMapIndexed { i, ligne ->
        val place = Boite(0, i * 40, ligne.length * 10, i * 40 + 20)
        Regex("""\S+""").findAll(ligne).map { Mot(it.value, Boite(it.range.first * 10, place.haut, it.range.last * 10 + 10, place.bas), place, 95f) }
    }

    private fun date(vararg lignes: String) = LectureDuPapier.lire(page(*lignes), aujourdhui).date?.toString()

    @Test fun `toutes les facons d'ecrire une date`() {
        for (ecrit in listOf(
            "28/12/2026", "28.12.2026", "28-12-2026", "28/12/26", "28 / 12 / 2026", "2026-12-28", "28 décembre 2026", "28 DÉCEMBRE 2026",
            "28 déc. 2026", "December 28, 2026", "Dec 28th, 2026", "28 December 2026", "12/28/2026", "28-Dec-2026",
        )) assertEquals(ecrit, "2026-12-28", date("Date : $ecrit"))
        assertEquals("2026-08-01", date("Le 1er août 2026"))
        assertEquals("2026-02-03", date("Le 3 fevrier 2026"))
        assertEquals("2026-07-14", date("Le 14 juillet 2026"))
        assertEquals("2026-06-14", date("Le 14 juin 2026"))
    }

    @Test fun `ce qui ressemble a une date n'en est pas une`() {
        for (ecrit in listOf("Tél. 01.02.03.04.05", "31/02/2026", "Version 12.10.3", "Réf. 2026-118", "45/12/2026", "12/2026", "IBAN 0012 12 2026")) assertNull(ecrit, date(ecrit))
    }

    @Test fun `la bonne date parmi plusieurs`() {
        assertEquals("2026-12-28", date("Échéance : 10/01/2027", "Commande du 20/12/2026", "Facture du 28/12/2026", "Livraison le 30/12/2026"))
        assertEquals("2026-12-20", date("Commande du 20/12/2026", "À payer avant le 10/01/2027"))
        assertEquals("2026-12-28", date("Né le 14/03/1980", "Période du 01/11/2026 au 30/11/2026", "Exempleville, le 28/12/2026"))
        assertEquals("2026-12-28", date("Facture n° 2026-118 du 28/12/2026 payable le 15/01/2027"))
        assertNull(date("Loi n° 86-1290 du 23 décembre 1986"))
        assertNull(date("Prochain contrôle 15/06/2027"))
        assertNull(date("Contrat 01/01/2028"))
    }

    @Test fun `une page de texte sans titre n'en recoit pas`() {
        assertNull(LectureDuPapier.lire(page("Une première ligne de texte", "Une deuxième ligne de texte", "Une troisième ligne"), aujourdhui).titre)
        assertEquals(Lecture(null, null), LectureDuPapier.lire(emptyList(), aujourdhui))
    }
}

/** Le tableau que rend Tesseract sur ordinateur, avec une ligne par mot. */
internal fun tsv(texte: String): List<Mot> {
    val lignes = texte.lines().drop(1).map { it.split('\t') }.filter { it.size == 12 }
    fun List<String>.boite() = Boite(this[6].toInt(), this[7].toInt(), this[6].toInt() + this[8].toInt(), this[7].toInt() + this[9].toInt())
    val places = lignes.filter { it[0] == "4" }.associate { it.subList(1, 5) to it.boite() }
    return lignes.filter { it[0] == "5" }.map { Mot(it[11], it.boite(), places.getValue(it.subList(1, 5)), it[10].toFloat()) }
}
