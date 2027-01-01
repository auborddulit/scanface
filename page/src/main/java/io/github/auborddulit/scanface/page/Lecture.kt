package io.github.auborddulit.scanface.page

import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDate

/** Un rectangle dans l'image lue, en points, depuis le coin en haut à gauche. */
data class Boite(val gauche: Int, val haut: Int, val droite: Int, val bas: Int) {
    val largeur get() = droite - gauche
    val hauteur get() = bas - haut
}

/**
 * Un mot reconnu. [ligne] : la place de toute sa ligne. [confiance] : de 0 à 100. [taille] : celle de ses
 * lettres, si elle est connue ; sinon, elle se déduit de sa hauteur.
 */
class Mot(val texte: String, val boite: Boite, val ligne: Boite, val confiance: Float, val taille: Double? = null)

/** Les mots d'une page, et les mesures de l'image où ils ont été lus. */
class PageLue(val mots: List<Mot>, val largeur: Int, val hauteur: Int)

/** Ce que l'app propose après avoir lu un papier. Null : rien d'assez sûr. */
data class Lecture(val titre: String?, val date: LocalDate?)

/**
 * Devine le titre et la date d'un papier à partir de ses mots. Seulement des règles simples, en français et
 * en anglais : mieux vaut ne rien proposer que proposer faux, et l'utilisateur corrige toujours.
 */
object LectureDuPapier {
    fun lire(mots: List<Mot>, aujourdhui: LocalDate): Lecture {
        val morceaux = morceaux(mots.filter { it.texte.isNotBlank() && it.boite.hauteur > 0 && it.boite.largeur > 0 })
        return Lecture(Titre.trouver(morceaux), Dates.trouver(morceaux, aujourdhui))
    }

    /**
     * Une suite de mots sur une même ligne, sans grand vide : deux colonnes font deux morceaux. [net] a la
     * même longueur que [texte], sans accents ni majuscules, pour y chercher des mots.
     */
    internal class Morceau(val mots: List<Mot>) {
        private val debuts = mutableListOf<Int>()
        val texte = buildString {
            mots.forEachIndexed { i, mot ->
                // « FACTU RE » : deux bouts presque collés sont un seul mot.
                if (i > 0 && mot.boite.gauche - mots[i - 1].boite.droite > mot.boite.hauteur * COLLES) append(' ')
                debuts += length
                append(mot.texte)
            }
        }
        val net = sansAccents(texte)
        val boite = mots.boite()
        val confiance = mots.map { it.confiance }.average()

        /** La taille des lettres, sans se laisser tromper par un « g » qui descend ou un « É » qui monte. */
        val taille: Double = mots.map { it.taille() }.sorted().let { it[it.size / 2] }

        /** La place des lettres de [debut] à [fin]. */
        fun place(debut: Int, fin: Int): Boite =
            mots.filterIndexed { i, mot -> debuts[i] < fin && debuts[i] + mot.texte.length > debut }.ifEmpty { mots }.boite()

        private fun Mot.taille(): Double {
            if (taille != null) return taille
            val part = when {
                texte.any { it.isUpperCase() && sansAccents(it.toString()) != it.lowercase() } -> 0.90
                texte.any { it.isUpperCase() || it.isDigit() || it in "bdfhklt" } -> 0.72
                else -> 0.52
            } + if (texte.any { it in "gjpqy" }) 0.21 else 0.0
            return boite.hauteur / part
        }

        private companion object {
            const val COLLES = 0.22
        }
    }

    private fun morceaux(mots: List<Mot>): List<Morceau> = mots.groupBy { it.ligne }.values.flatMap { ligne ->
        val suites = mutableListOf<MutableList<Mot>>()
        for (mot in ligne.sortedBy { it.boite.gauche }) {
            val avant = suites.lastOrNull()?.last()
            if (avant == null || mot.boite.gauche - avant.boite.droite > VIDE * minOf(mot.ligne.hauteur, maxOf(mot.boite.hauteur, avant.boite.hauteur))) {
                suites += mutableListOf(mot)
            } else {
                suites.last() += mot
            }
        }
        suites.map { Morceau(it) }
    }.sortedWith(compareBy({ it.boite.haut }, { it.boite.gauche }))

    private fun List<Mot>.boite() =
        Boite(minOf { it.boite.gauche }, minOf { it.boite.haut }, maxOf { it.boite.droite }, maxOf { it.boite.bas })

    /** Lettre par lettre, pour que chacune reste à sa place. */
    internal fun sansAccents(texte: String) = buildString(texte.length) {
        for (lettre in texte) {
            append(if (lettre == '’') '\'' else Normalizer.normalize(lettre.toString(), Normalizer.Form.NFD)[0].lowercaseChar())
        }
    }

    /** Un vide plus large que cette part de la hauteur des lettres sépare deux colonnes. */
    private const val VIDE = 1.6

    /** Le texte le plus gros en haut de la page (cahier des charges). */
    private object Titre {
        private const val HAUT_DE_PAGE = 0.45
        private const val TOUT_EN_HAUT = 0.2 // pour qui envoie le papier : plus bas, c'est déjà le tableau
        private const val PLUS_GROS_QUE_LE_TEXTE = 1.25
        private const val EMETTEUR = 1.12
        private const val LONGUEUR = 60
        private const val MOTS = 9

        /** Ce que le papier est, sans dire de qui il vient : le nom écrit le plus gros ensuite complète le titre. */
        private val GENERIQUES = Regex("(votre |duplicata de )?(facture|invoice|ticket( de caisse)?|recu|receipt|avoir|devis|quote|bon de (commande|livraison)|commande|order|note)")
        private val NUMERO = Regex("""\s*\b(n\s?[°ºo]|no\.|num\w*|number|nr|ref\w*|#).*$|\s*#.*$""")
        private val PAS_UN_TITRE = Regex("""^(sous-)?total\b|€|\bpage \d|@|www\.|https?:|\biban\b|\bsiret\b""")

        fun trouver(morceaux: List<Morceau>): String? {
            if (morceaux.isEmpty()) return null
            val haut = morceaux.minOf { it.boite.haut }
            val longueur = morceaux.maxOf { it.boite.bas } - haut
            // La taille du texte courant, comptée en lettres : un gros titre n'y change rien.
            val courant = morceaux.flatMap { m -> List(m.texte.length) { m.taille } }.sorted().let { it[it.size / 2] }
            val gros = morceaux.filter { it.boite.haut <= haut + longueur * HAUT_DE_PAGE && it.peutEtreUnTitre() && it.taille >= courant * EMETTEUR }
            val premier = gros.leplusGros()?.takeIf { it.taille >= courant * PLUS_GROS_QUE_LE_TEXTE } ?: return null

            val titre = net(premier, suite = gros)
            if (!GENERIQUES.matches(sansAccents(titre))) return titre.takeIf { it.isNotEmpty() }
            val genre = titre.lowercase().replaceFirstChar { it.uppercase() }
            val emetteur = gros.filter { it !== premier && it.boite.haut <= haut + longueur * TOUT_EN_HAUT && !GENERIQUES.containsMatchIn(it.net) }.leplusGros() ?: return genre
            return couper("$genre ${net(emetteur, suite = gros)}")
        }

        /** À taille presque égale, celui du haut. */
        private fun List<Morceau>.leplusGros(): Morceau? = maxOfOrNull { it.taille }?.let { max -> first { it.taille >= max * 0.93 } }

        private fun Morceau.peutEtreUnTitre(): Boolean {
            val lettres = texte.count { it.isLetter() }
            return lettres >= 2 && lettres >= texte.count { !it.isWhitespace() } * 0.6 && mots.size <= MOTS && confiance >= 60 && !PAS_UN_TITRE.containsMatchIn(net)
        }

        /** Le texte de [morceau], et celui de la ligne du dessous si le titre continue. */
        private fun net(morceau: Morceau, suite: List<Morceau>): String {
            val dessous = suite.firstOrNull {
                it.boite.haut >= morceau.boite.haut + morceau.taille * 0.6 && it.boite.haut - morceau.boite.bas < morceau.taille &&
                    it.taille in morceau.taille * 0.92..morceau.taille * 1.08 &&
                    it.boite.gauche < morceau.boite.droite && it.boite.droite > morceau.boite.gauche
            }
            return couper(sansNumero(morceau) + if (dessous != null) " " + sansNumero(dessous) else "")
        }

        private fun sansNumero(morceau: Morceau): String =
            morceau.texte.substring(0, NUMERO.find(morceau.net)?.range?.first?.takeIf { it > 0 } ?: morceau.texte.length)

        private fun couper(titre: String): String {
            val propre = titre.replace(Regex("""\s+"""), " ").trim { !it.isLetterOrDigit() && it !in ")»!?" }
            return if (propre.length <= LONGUEUR) propre else propre.take(LONGUEUR + 1).substringBeforeLast(' ').take(LONGUEUR).trim()
        }
    }

    /** La date de la facture ou de l'achat, jamais celle d'une échéance ou d'une naissance. */
    private object Dates {
        private class Trouvee(val date: LocalDate, val debut: Int, val fin: Int)

        private val MOIS = listOf(
            listOf("jan"), listOf("fev", "feb"), listOf("mar"), listOf("avr", "apr"), listOf("mai", "may"), listOf("juin", "jun"),
            listOf("juil", "jul"), listOf("aou", "aug"), listOf("sep"), listOf("oct"), listOf("nov"), listOf("dec"),
        )
        private const val NOMS = """(janv(?:ier)?|jan(?:uary)?|fevr(?:ier)?|fev|feb(?:ruary)?|mars|mar(?:ch)?|avr(?:il)?|apr(?:il)?|mai|may|juin|june?|juil(?:let)?|july?|aout|aug(?:ust)?|sept(?:embre|ember)?|sep|oct(?:obre|ober)?|nov(?:embre|ember)?|dec(?:embre|ember)?)"""
        private const val AVANT = """(?<![\d\w])(?<!\d[./-])"""
        private val CHIFFRES = Regex("""$AVANT(\d{1,2}) ?([/.-]) ?(\d{1,2}) ?\2 ?(\d{4}|\d{2})(?![\d\w]|[./-]\d)""")
        private val A_L_ENVERS = Regex("""$AVANT(\d{4})([/.-])(\d{1,2})\2(\d{1,2})(?![\d\w]|[./-]\d)""")
        private val JOUR_MOIS = Regex("""$AVANT(\d{1,2}) ?(?:er|st|nd|rd|th)?[ .-]?(?:of )?$NOMS\.?,?[ -]?(\d{4})(?!\d)""")
        private val MOIS_JOUR = Regex("""(?<![\w])$NOMS\.? ?(\d{1,2})(?:st|nd|rd|th)?,? ?(\d{4})(?!\d)""")

        private val EMISSION = Regex(
            """date (de |d'|du |de la |of )*(la )?(facture|facturation|emission|achat|vente|ticket|purchase|invoice|issue|document|sale)|""" +
                """(facture|invoice|ticket|recu|receipt|avoir)( n\S* ?\S*)? (du|emise? le|date[ed]|of)\b|(emis|etabli|edite|achete|facture|paye)(e|es|s)? (le|a)\b|""" +
                """(invoice|purchase|issue|billing|sale) date|issued( on)?|purchased( on)?|fait a\b""",
        )
        private val AUTRE_DATE = Regex(
            """echeance|a (payer|regler)|payer avant|paiement|reglement|avant le|limite|\bdue\b|pay by|payment|prelev|valable|valid|garantie? jusqu|expir|jusqu|until|""" +
                """naissance|\bne\b ?(\(e\))? ?le|\bnee le|born|birth|livraison|livre le|deliver|ship|expedi|prochain|next|periode|period|debut|\bfin\b|resili|""" +
                """\bloi\b|decret|arrete|article|depuis|since|\bbefore\b|by$|d'ici""",
        )
        private val COMMANDE = Regex("""commande|order""")
        private val DATE = Regex("""\bdate\b|\ble$|\bdu$|\bon$|, ?le\b""")
        private val HEURE = Regex("""^[ ,a-]{0,4}\d{1,2} ?[:h] ?\d{2}""")
        private val PLAGE = Regex("""^ ?(au|a|to|-|–|—|until) ?$""")

        fun trouver(morceaux: List<Morceau>, aujourdhui: LocalDate): LocalDate? {
            var meilleure: LocalDate? = null
            var points = 0
            for (morceau in morceaux) {
                val dates = dates(morceau.net)
                dates.forEachIndexed { i, d ->
                    // « du 01/11 au 30/11 » est une période.
                    val avant = dates.getOrNull(i - 1)
                    val apres = dates.getOrNull(i + 1)
                    if (avant != null && PLAGE.matches(morceau.net.substring(avant.fin, d.debut))) return@forEachIndexed
                    if (apres != null && PLAGE.matches(morceau.net.substring(d.fin, apres.debut))) return@forEachIndexed
                    val libelle = morceau.net.substring(avant?.fin ?: 0, d.debut).trimEnd(' ', ':').ifBlank { voisin(morceaux, morceau, d) }.takeLast(60)
                    val valeur = valeur(libelle, morceau.net.substring(d.fin), d.date, aujourdhui)
                    if (valeur > points) { // à égalité, la première de la page
                        points = valeur
                        meilleure = d.date
                    }
                }
            }
            return meilleure
        }

        /** Plus c'est haut, plus c'est sûr. Zéro : ce n'est pas la date du papier. */
        private fun valeur(libelle: String, suite: String, date: LocalDate, aujourdhui: LocalDate): Int {
            if (date.year < 1950 || date > aujourdhui.plusMonths(1)) return 0
            if (AUTRE_DATE.containsMatchIn(libelle)) return 0
            if (EMISSION.containsMatchIn(libelle)) return 100
            // Sans libellé clair, une date à venir ou très ancienne n'est pas celle du papier.
            if (date > aujourdhui.plusDays(1) || date < aujourdhui.minusYears(10)) return 0
            return when {
                COMMANDE.containsMatchIn(libelle) -> 10
                HEURE.containsMatchIn(suite) -> 60 // l'heure d'un ticket de caisse
                DATE.containsMatchIn(libelle) -> 50
                else -> 20
            }
        }

        /** Le libellé d'une date seule dans sa colonne : à sa gauche sur la même ligne, ou sinon juste au-dessus. */
        private fun voisin(morceaux: List<Morceau>, morceau: Morceau, d: Trouvee): String {
            val place = morceau.place(d.debut, d.fin)
            val milieu = (place.haut + place.bas) / 2
            val gauche = morceaux.filter { it !== morceau && it.boite.droite <= place.gauche && milieu in it.boite.haut..it.boite.bas }.maxByOrNull { it.boite.droite }
            if (gauche != null && dates(gauche.net).isEmpty() && gauche.net.any { it.isLetter() }) {
                val dessus = dessus(morceaux, place)
                // Dans un tableau, la case de gauche n'est pas le libellé : l'en-tête de la colonne l'est.
                return if (dessus.contains("date") && !gauche.net.contains("date")) dessus else gauche.net.trimEnd(' ', ':')
            }
            return dessus(morceaux, place)
        }

        private fun dessus(morceaux: List<Morceau>, place: Boite): String {
            val mots = morceaux.flatMap { it.mots }.filter {
                it.boite.bas <= place.haut + place.hauteur / 4 && place.haut - it.boite.bas < place.hauteur * 2.5 &&
                    it.boite.gauche < place.droite && it.boite.droite > place.gauche
            }
            val proche = mots.maxOfOrNull { it.boite.bas } ?: return ""
            return sansAccents(mots.filter { proche - it.boite.bas < place.hauteur }.sortedBy { it.boite.gauche }.joinToString(" ") { it.texte }).trimEnd(' ', ':')
        }

        private fun dates(net: String): List<Trouvee> {
            val trouvees = mutableListOf<Trouvee>()
            fun noter(m: MatchResult, annee: String, mois: Int, jour: Int) {
                val date = date(annee, mois, jour) ?: return
                if (trouvees.none { m.range.first < it.fin && m.range.last + 1 > it.debut }) trouvees += Trouvee(date, m.range.first, m.range.last + 1)
            }
            for (m in A_L_ENVERS.findAll(net)) noter(m, m.groupValues[1], m.groupValues[3].toInt(), m.groupValues[4].toInt())
            for (m in CHIFFRES.findAll(net)) {
                val (a, _, b, annee) = m.destructured
                // Jour puis mois, sauf si c'est impossible : « 12/28/2026 » vient d'Amérique.
                if (b.toInt() > 12) noter(m, annee, a.toInt(), b.toInt()) else noter(m, annee, b.toInt(), a.toInt())
            }
            for (m in JOUR_MOIS.findAll(net)) noter(m, m.groupValues[3], numero(m.groupValues[2]), m.groupValues[1].toInt())
            for (m in MOIS_JOUR.findAll(net)) noter(m, m.groupValues[3], numero(m.groupValues[1]), m.groupValues[2].toInt())
            return trouvees.sortedBy { it.debut }
        }

        private fun numero(nom: String) = MOIS.indexOfFirst { debuts -> debuts.any { nom.startsWith(it) } } + 1

        private fun date(annee: String, mois: Int, jour: Int): LocalDate? = try {
            LocalDate.of(if (annee.length == 2) 2000 + annee.toInt() else annee.toInt(), mois, jour)
        } catch (_: DateTimeException) {
            null
        }
    }
}
