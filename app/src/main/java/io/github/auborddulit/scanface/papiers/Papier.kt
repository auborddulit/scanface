package io.github.auborddulit.scanface.papiers

import java.time.DateTimeException
import java.time.LocalDate

/** Où en est un papier gardé sur le téléphone. Une fois arrivé dans le Nextcloud, il n'y est plus du tout. */
enum class Etat {
    /** Sur l'écran « Vérifier », pas encore envoyé par l'utilisateur. */
    A_VERIFIER,
    EN_ATTENTE,
}

/** Où en est la lecture du titre et de la date d'un papier. */
enum class Lecture {
    /** Un papier d'une version qui ne lisait pas encore. */
    AUCUNE,
    A_FAIRE,
    DATE_TROUVEE,
    DATE_ABSENTE,
}

/**
 * Un papier à ranger. [dossier] : « Factures » ou « Maison/Travaux », depuis la racine du Nextcloud.
 * [bouton] : le bouton de « Ranger dans » choisi. [nomDOrigine] : le nom du PDF importé, pour le reconnaître.
 */
data class Papier(
    val id: String,
    val titre: String,
    val date: LocalDate,
    val dossier: String,
    val bouton: String,
    val nomDOrigine: String,
    val pages: Int,
    val etat: Etat,
    val cree: Long,
    /** Un envoi a commencé sans que le téléphone sache s'il est arrivé : la liaison a coupé, ou l'app s'est fermée. */
    val envoiIncertain: Boolean = false,
    /** La forme de son dossier du mois. Null : il va directement dans [dossier]. */
    val mois: DossierMois? = DossierMois.DEFAUT,
    /** Photographié avec l'app : le téléphone en a le seul exemplaire. */
    val photo: Boolean = false,
    /** Faux si aucune page n'a été reconnue sur la photo, gardée entière. */
    val pageTrouvee: Boolean = true,
    val lecture: Lecture = Lecture.AUCUNE,
    /** Combien de fois la lecture a commencé : si elle fait fermer l'app, elle n'est pas retentée sans fin. */
    val essaisDeLecture: Int = 0,
    /** L'utilisateur a tapé le titre, ou la date : la lecture n'y touche plus. */
    val titreTape: Boolean = false,
    val dateTapee: Boolean = false,
    /** Les titres que la lecture propose, celui qu'elle a choisi en premier. Vide s'il n'y a pas de choix à faire. */
    val titresPossibles: List<String> = emptyList(),
    /** L'entreprise reconnue sur le papier, en lettres seulement, pour retrouver ses titres. */
    val emetteur: String? = null,
) {
    /** Le même papier, à lire de nouveau parce que son PDF change. Ce qui a été tapé reste. */
    fun aRelire(aujourdhui: LocalDate) = copy(
        titre = if (titreTape) titre else "", date = if (dateTapee) date else aujourdhui, lecture = Lecture.A_FAIRE, essaisDeLecture = 0,
        titresPossibles = emptyList(), emetteur = null,
    )

    /** Le même papier, avec ce que la lecture a pu trouver entre-temps dans [garde]. */
    fun avecLectureDe(garde: Papier) =
        copy(lecture = garde.lecture, essaisDeLecture = garde.essaisDeLecture, titresPossibles = garde.titresPossibles, emetteur = garde.emetteur)

    /** « Factures/2026-12 », selon la date du papier et non celle de l'envoi. « Factures » sans dossier du mois. */
    val dossierFinal: String get() = listOfNotNull(dossier.ifEmpty { null }, mois?.nom(date)).joinToString("/")

    /** « Facture EDF 2026-12-28.pdf », ou « 2026-12-28.pdf » sans titre. */
    val nomDuFichier: String get() = (titreNet(titre) + " " + date).trim() + ".pdf"

    /** Ce qui nomme le papier à l'écran : son titre, ou sa date s'il n'en a pas. */
    val nomAffiche: String get() = titreNet(titre).ifEmpty { date.toString() }

    /** Rien d'un papier ne va dans un journal (règle 4). */
    override fun toString() = "Papier(…)"

    companion object {
        private val INTERDITS = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
        private val BLANCS = Regex("""\s+""")
        private const val LONGUEUR = 80

        /** Le titre, sans les signes qu'un ordinateur refuse dans un nom de fichier, et pas trop long. */
        fun titreNet(titre: String): String {
            val propre = titre.replace(INTERDITS, " ").replace(BLANCS, " ").trim(' ', '.')
            // Compté en caractères entiers, pour ne pas couper un emoji en deux.
            val court = if (propre.codePointCount(0, propre.length) <= LONGUEUR) propre else propre.substring(0, propre.offsetByCodePoints(0, LONGUEUR))
            return court.trim(' ', '.')
        }
    }
}

/** La date tapée en chiffres, jour puis mois puis année : « 12012027 » pour le 12/01/2027. */
object DateTapee {
    const val CHIFFRES = 8

    fun ecrire(date: LocalDate): String = "%02d%02d%04d".format(java.util.Locale.ROOT, date.dayOfMonth, date.monthValue, date.year)

    /** La date, ou null si elle est incomplète, impossible (31/02) ou invraisemblable. */
    fun lire(chiffres: String, aujourdhui: LocalDate): LocalDate? {
        if (chiffres.length != CHIFFRES) return null
        val annee = chiffres.substring(4).toInt()
        if (annee !in 1950..aujourdhui.year + 1) return null
        return try {
            LocalDate.of(annee, chiffres.substring(2, 4).toInt(), chiffres.substring(0, 2).toInt())
        } catch (_: DateTimeException) {
            null
        }
    }
}
