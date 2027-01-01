package io.github.auborddulit.scanface.papiers

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Comment s'écrit le dossier du mois. [cle] est la valeur enregistrée : elle ne change jamais. */
enum class FormeMois(val cle: String, private val modele: String) {
    ANNEE_MOIS("annee-mois", "uuuu-MM"),
    ANNEE_MOIS_NOM("annee-mois-nom", "uuuu-MM MMMM"),
    MOIS_ANNEE("mois-annee", "MM-uuuu"),
    NOM_ANNEE("nom-annee", "MMMM uuuu");

    fun ecrire(date: LocalDate, langue: String): String = DateTimeFormatter.ofPattern(modele, Locale.forLanguageTag(langue)).format(date)
}

/**
 * Le dossier du mois d'un bouton ou d'un papier. [langue] : celle des noms de mois, gardée avec le choix,
 * pour que « 2027-02 février » ne devienne pas « 2027-02 February » quand la langue de l'app change.
 */
data class DossierMois(val forme: FormeMois, val langue: String) {
    fun nom(date: LocalDate): String = forme.ecrire(date, langue)

    fun cle(): String = "${forme.cle}:$langue"

    companion object {
        /** « 2027-01 », sans nom de mois : la langue n'y change rien. */
        val DEFAUT = DossierMois(FormeMois.ANNEE_MOIS, "en")

        /** L'inverse de [cle]. Vide : pas de dossier du mois. Absent ou inconnu : la forme de départ. */
        fun lire(cle: String?): DossierMois? {
            if (cle != null && cle.isEmpty()) return null
            val forme = FormeMois.entries.firstOrNull { it.cle == cle?.substringBefore(':') } ?: return DEFAUT
            return DossierMois(forme, cle.orEmpty().substringAfter(':', "en"))
        }
    }
}

/** Ce qui s'enregistre : la clé, ou rien quand il n'y a pas de dossier du mois. */
fun DossierMois?.enCle(): String = this?.cle().orEmpty()
