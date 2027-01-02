package io.github.auborddulit.scanface.page

import io.github.auborddulit.scanface.page.LectureDuPapier.Morceau
import io.github.auborddulit.scanface.page.LectureDuPapier.sansAccents

/** Un titre déjà donné à un papier, et l'entreprise reconnue ce jour-là ([Lecture.emetteur]). [fois] : combien de papiers l'ont porté. */
data class TitreConnu(val titre: String, val emetteur: String?, val fois: Int = 1) {
    /** Rien d'un papier ne va dans un journal (règle 4). */
    override fun toString() = "TitreConnu(…)"
}

/** Les lettres et les chiffres seulement : « Électra Énergie » et « electra-energie » sont le même nom. */
private fun cle(texte: String) = sansAccents(texte).filter { it.isLetterOrDigit() }

private val SEPARE = Regex("""[^\p{L}\d]+""")

/**
 * Qui envoie le papier. Un logo dessiné ne se lit pas, mais l'entreprise laisse d'autres traces : l'adresse de
 * son site ou de son mail, et son nom près de « SA », « SARL »…
 * [sur] : le nom de son site est aussi écrit ailleurs sur le papier.
 */
internal class Emetteur(val nom: String, val sur: Boolean) {
    val cle = cle(nom)

    companion object {
        private val SITE = Regex("""(?<![a-z0-9.-])((?:[a-z0-9-]+\.)+)(fr|com|net|org|eu|be|ch|lu|ca|uk|de|es|it|io|shop|store|info|coop|bzh)(?![a-z0-9-]|\.[a-z])""")

        /** Les boîtes aux lettres de tout le monde : après « @ », elles ne disent rien de l'entreprise. */
        private val BOITES = setOf(
            "gmail", "googlemail", "orange", "wanadoo", "free", "sfr", "neuf", "laposte", "hotmail", "outlook", "live", "msn", "yahoo", "icloud", "me", "bbox",
            "numericable", "aol", "gmx", "proton", "protonmail", "aliceadsl", "club-internet",
        )

        /** Des sites cités sur les papiers des autres. */
        private val CITES = Regex(
            """^(mediat.*|.*mediat(ion|eur).*|cnil|bloctel|economie|service-public|signal.*|facebook|instagram|youtube|twitter|linkedin|tiktok|google|apple|play|paypal|stripe|trustpilot|cm2c|europa|legifrance|impots|ameli)$""",
        )
        private val FORMES = setOf("SAS", "SASU", "SARL", "EURL", "SNC", "SCOP", "SA", "Ltd", "LTD", "LLC", "Inc", "INC", "GmbH")
        private val LIAISONS = setOf("de", "du", "des", "la", "le", "les", "et", "&", "d", "l", "of", "the", "and")

        /** [destinataire] : les lignes de celui qui reçoit le papier ; son nom ou son mail ne sont pas ceux de l'entreprise. */
        fun trouver(morceaux: List<Morceau>, destinataire: Set<Morceau>): Emetteur? = parSite(morceaux, destinataire) ?: parForme(morceaux).firstOrNull()

        private fun parSite(morceaux: List<Morceau>, destinataire: Set<Morceau>): Emetteur? {
            val points = linkedMapOf<String, Int>()
            for (m in morceaux) for (site in SITE.findAll(m.net)) {
                val parties = site.groupValues[1].trimEnd('.').split('.')
                // « impots.gouv.fr », « exemple.co.uk » : le nom est un cran plus à gauche.
                val nom = (if (parties.size > 1 && parties.last() in setOf("gouv", "co", "asso")) parties.dropLast(1) else parties).last()
                val mail = m.net.getOrNull(site.range.first - 1) == '@'
                if (nom.length < 2 || nom.none { it.isLetter() } || CITES.matches(nom) || (mail && nom in BOITES)) continue
                points.merge(nom, if (mail) 2 else 3, Int::plus)
            }
            if (points.isEmpty()) return null
            val ecrits = points.keys.associateWith { ecrit(morceaux, destinataire, cle(it)) }
            val nom = points.maxByOrNull { (nom, n) -> n + if (ecrits[nom] != null) 3 else 0 }!!.key
            return Emetteur(ecrits[nom] ?: if (nom.length <= 4) nom.uppercase() else nom.split('-').joinToString(" ") { it.majuscule() }, sur = ecrits[nom] != null)
        }

        /** Le nom du site, comme le papier l'écrit ailleurs : « Gaz du Test » pour « gazdutest.fr ». */
        private fun ecrit(morceaux: List<Morceau>, destinataire: Set<Morceau>, cherche: String): String? {
            val trouves = mutableListOf<Pair<Double, String>>()
            for (m in morceaux) {
                val mots = m.texte.split(' ')
                // « Voltexemple, 1 place du Test » oui, « Mme Exemple », « Camille Exemple » ou « 3 rue de l'Exemple » non.
                for (debut in if (m in destinataire) 0..0 else mots.indices) {
                    val avant = mots.getOrNull(debut - 1)
                    if (avant != null && avant.isNotEmpty() && avant.first().isUpperCase() && avant.last().isLetter() && avant !in FORMES) continue
                    var suite = ""
                    for (fin in debut until minOf(debut + 5, mots.size)) {
                        suite += cle(mots[fin])
                        if (suite.length > cherche.length) break
                        if (suite == cherche) {
                            trouves += m.taille to mots.subList(debut, fin + 1).joinToString(" ").trim { !it.isLetterOrDigit() }
                            break
                        }
                    }
                }
            }
            // À taille égale, plutôt « Bricotest » que « BRICOTEST ».
            return trouves.filter { it.second.any(Char::isUpperCase) }.sortedWith(compareBy({ !it.second.any(Char::isLowerCase) }, { -it.first })).firstOrNull()?.second?.let(::normal)
        }

        /** « Voltexemple, SA au capital de… », « SARL Plomberie Témoin ». */
        fun parForme(morceaux: List<Morceau>): List<Emetteur> = morceaux.flatMap { m ->
            val mots = m.texte.split(' ')
            mots.indices.filter { mots[it].replace(".", "").trim(',', ':', '-', '(', ')') in FORMES }.mapNotNull { i ->
                (avant(mots, i) ?: apres(mots, i) ?: if (i == 0) dessus(morceaux, m) else null)?.let { Emetteur(normal(it), sur = false) }?.takeIf { it.cle.length >= 2 }
            }
        }.distinctBy { it.cle }

        /** « Serrurerie Bidon », et « EURL au capital de… » à la ligne. */
        private fun dessus(morceaux: List<Morceau>, m: Morceau): String? = morceaux.filter {
            it.boite.bas <= m.boite.haut + m.boite.hauteur / 2 && m.boite.haut - it.boite.bas < m.taille && it.boite.gauche < m.boite.droite && it.boite.droite > m.boite.gauche
        }.maxByOrNull { it.boite.bas }?.texte?.takeIf { nom -> nom.split(' ').let { mots -> mots.size <= 5 && mots.all { it.isNotEmpty() && it.dansUnNom() } } }

        private fun String.dansUnNom() = first().isUpperCase() || this in LIAISONS || (first().isDigit() && length <= 3)

        private fun avant(mots: List<String>, forme: Int): String? {
            val nom = ArrayDeque<String>()
            var i = forme - 1
            while (i >= 0 && mots[i].none { it.isLetterOrDigit() } && nom.isEmpty()) i-- // « Gaz du Test - SA »
            while (i >= 0 && nom.size < 5) {
                val mot = mots[i--]
                if (mot.isEmpty() || !mot.dansUnNom() || (nom.isNotEmpty() && mot.last() in ",.:;)")) break
                nom.addFirst(mot.trimEnd(',', ';'))
            }
            while (nom.isNotEmpty() && nom.first() in LIAISONS) nom.removeFirst()
            return nom.joinToString(" ").ifEmpty { null }
        }

        private fun apres(mots: List<String>, forme: Int): String? {
            val nom = mutableListOf<String>()
            for (mot in mots.drop(forme + 1).take(4)) {
                if (mot.isEmpty() || !mot.dansUnNom()) break
                nom += mot.trimEnd(',', ';', '.')
                if (mot.last() in ",;.") break
            }
            while (nom.isNotEmpty() && nom.last() in LIAISONS) nom.removeAt(nom.lastIndex)
            return nom.joinToString(" ").ifEmpty { null }
        }

        /** « BRICOTEST » devient « Bricotest », mais « EDF » reste « EDF ». */
        private fun normal(nom: String) = if (nom.any { it.isLowerCase() }) nom else nom.split(' ').joinToString(" ") { if (it.length <= 4) it else it.lowercase().majuscule() }

        private fun String.majuscule() = replaceFirstChar { it.uppercase() }
    }
}

/** Choisit le titre d'un papier, et en propose d'autres. */
internal class Titres(private val morceaux: List<Morceau>, private val connus: List<TitreConnu>) {
    private val haut = morceaux.minOfOrNull { it.boite.haut } ?: 0
    private val droite = morceaux.maxOfOrNull { it.boite.droite } ?: 0

    /** Une feuille à moitié vide reste une feuille : sa hauteur se devine aussi à sa largeur. */
    private val longueur = maxOf((morceaux.maxOfOrNull { it.boite.bas } ?: 0) - haut.toDouble(), droite * 1.2)

    private val adresses = morceaux.filter { it.adresse() }.toSet()

    /** La taille du texte courant, comptée en lettres : un gros titre n'y change rien. L'adresse, souvent plus grosse, ne compte pas. */
    private val courant = (morceaux - adresses).ifEmpty { morceaux }.flatMap { m -> List(m.texte.length) { m.taille } }.sorted().let { it.getOrElse(it.size / 2) { 1.0 } }

    private val enHaut = morceaux.filter { it.boite.haut <= haut + longueur * HAUT_DE_PAGE && it.peutEtreUnTitre() }
    private val gros = enHaut.filter { it.taille >= courant * EMETTEUR }
    val emetteur: Emetteur? = Emetteur.trouver(morceaux, adresses)

    /** Le titre choisi d'abord, s'il y en a un d'assez sûr ; puis d'autres, du plus au moins probable. */
    class Choix(val titre: String?, val autres: List<String>)

    fun choisir(): Choix {
        if (morceaux.isEmpty()) return Choix(null, emptyList())
        val souvenirs = souvenirs()
        val surLePapier = surLePapier()
        val titre = souvenirs.firstOrNull { it.second }?.first ?: surLePapier
        val genre = genre()
        val noms = listOfNotNull(emetteur) + Emetteur.parForme(morceaux)
        val autres = listOfNotNull(titre) + souvenirs.map { it.first } + listOfNotNull(surLePapier) +
            listOfNotNull(emetteur?.let { complet(genre, it.nom) }) +
            gros.filter { it !in adresses && !it.douteux() && !it.politesse() && !TABLEAU.containsMatchIn(it.net) }.sortedByDescending { it.taille }.take(3).map { net(it, gros) } +
            noms.map { it.nom } + listOfNotNull(genre)
        return Choix(titre, autres.filter { it.count(Char::isLetter) >= 2 }.distinctBy(::cle).take(PROPOSES).takeIf { it.size > 1 || titre == null }.orEmpty())
    }

    /** Ce que le papier dit de lui-même. */
    private fun surLePapier(): String? {
        val candidats = gros.filter { it !in adresses && !it.politesse() && !it.douteux() }
        val premier = candidats.leplusGros()?.takeIf { it.taille >= courant * PLUS_GROS_QUE_LE_TEXTE }
        val texte = premier?.let { net(it, candidats) }?.ifEmpty { null }
        val net = texte?.let(::sansAccents).orEmpty()
        val genre = genre()
        return when {
            premier != null && DOCUMENT.containsMatchIn(net) -> texte
            premier != null && !GENERIQUE.matches(net) && !PHRASE.containsMatchIn(net) && (emetteur?.sur != true || memeNom(net, emetteur)) -> texte
            emetteur?.sur == true -> complet(genre, emetteur.nom)
            else -> {
                val nom = candidats.filter { it !== premier && it.boite.haut <= haut + longueur * TOUT_EN_HAUT && !GENERIQUE.containsMatchIn(it.net) && !PHRASE.containsMatchIn(it.net) }
                    .leplusGros()?.let { net(it, candidats) } ?: emetteur?.nom
                when {
                    nom != null -> couper(complet(genre, nom))
                    premier != null && GENERIQUE.matches(net) -> net(premier, candidats).lowercase().replaceFirstChar { it.uppercase() }
                    // Rien de gros : un intitulé de document un peu plus gros que le texte suffit.
                    else -> enHaut.filter { it.taille >= courant * EMETTEUR && it !in adresses && DOCUMENT.containsMatchIn(it.net) }.leplusGros()?.let { net(it, candidats) } ?: genre ?: texte
                }
            }
        }
    }

    /** « Facture », « Devis »… si le papier s'annonce comme tel, même en petit. */
    private fun genre(): String? {
        val lignes = morceaux.filter { it.boite.haut <= haut + longueur * GENRE_DANS }
        val annonce = lignes.firstNotNullOfOrNull { GENRE.find(it.net) } ?: return null
        return when (val mot = annonce.groupValues[1]) {
            "recu" -> "Reçu"
            else -> mot.replaceFirstChar { it.uppercase() }
        }
    }

    private fun complet(genre: String?, nom: String) = if (genre == null) nom else "$genre $nom"

    private fun memeNom(net: String, e: Emetteur): Boolean = cle(net).let { e.cle in it || (it.length >= 4 && it in e.cle) }

    /** Les titres déjà donnés qui vont à ce papier, le plus probable d'abord ; vrai : assez sûr pour être le titre. */
    private fun souvenirs(): List<Pair<String, Boolean>> {
        if (connus.isEmpty()) return emptyList()
        val page = morceaux.flatMap { it.net.split(SEPARE) }.toSet()
        val enVue = morceaux.filter { it.boite.haut <= haut + longueur * TOUT_EN_HAUT }.flatMap { it.net.split(SEPARE) }.toSet()
        return connus.mapNotNull { connu ->
            // « Loyer janvier », « Impôts 2026 » : juste une fois, faux la suivante.
            if (DATE.containsMatchIn(sansAccents(connu.titre))) return@mapNotNull null
            val mots = sansAccents(connu.titre).split(SEPARE).filter { it.length >= 2 && it !in BANALS && it.any(Char::isLetter) }
            val meme = connu.emetteur != null && connu.emetteur == emetteur?.cle
            val autreEntreprise = connu.emetteur != null && emetteur != null && !meme
            val ecrits = mots.isNotEmpty() && (mots.all { it in page } || cle(mots.joinToString("")) == emetteur?.cle)
            val seul = connus.count { it.emetteur == connu.emetteur } == 1
            val rang = when {
                meme && (ecrits || (seul && connu.fois >= 2)) -> 3
                ecrits && !autreEntreprise && mots.sumOf { it.length } >= 3 && mots.all { it in enVue } -> 2
                meme -> 1
                ecrits && !autreEntreprise -> 0
                else -> return@mapNotNull null
            }
            Triple(connu, rang, mots.size)
        }.sortedWith(compareBy({ -it.second }, { -it.third }, { -it.first.fois })).map { it.first.titre to (it.second >= 2) }.take(3)
    }

    /** À taille presque égale, celui du haut. */
    private fun List<Morceau>.leplusGros(): Morceau? = maxOfOrNull { it.taille }?.let { max -> first { it.taille >= max * 0.93 } }

    private fun Morceau.peutEtreUnTitre(): Boolean {
        val lettres = texte.count { it.isLetter() }
        return lettres >= 2 && lettres >= texte.count { !it.isWhitespace() } * 0.6 && mots.size <= MOTS && confiance >= 60 && !PAS_UN_TITRE.containsMatchIn(net)
    }

    /** Un bout de logo lu de travers : deux ou trois lettres qu'on ne retrouve nulle part ailleurs. « EDF », lui, se répète. */
    private fun Morceau.douteux(): Boolean {
        val court = cle(texte)
        if (court.length > 3) return false
        return morceaux.none { autre -> autre !== this && autre.texte.split(SEPARE).any { cle(it) == court && (court.length == 3 && it == it.uppercase() || "." in autre.net) } }
    }

    private fun Morceau.politesse() = POLITESSE.containsMatchIn(net)

    /** Le bloc du destinataire : sa civilité, sa rue, sa ville, et le nom juste au-dessus. */
    private fun Morceau.adresse(): Boolean = CIVILITE.containsMatchIn(net) || RUE.containsMatchIn(net) ||
        (boite.gauche > droite * 0.45 && dessous()?.let { RUE.containsMatchIn(it.net) } == true)

    private fun Morceau.dessous(): Morceau? = morceaux.filter {
        it !== this && it.boite.haut >= boite.haut + boite.hauteur / 2 && it.boite.haut - boite.bas < taille * 1.5 && kotlin.math.abs(it.boite.gauche - boite.gauche) < taille * 2
    }.minByOrNull { it.boite.haut }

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
        val propre = titre.replace(Regex("""\s+"""), " ").replace(Regex("""\b[lI]er\b"""), "1er").trim { !it.isLetterOrDigit() && it !in ")»!?" }
        return if (propre.length <= LONGUEUR) propre else propre.take(LONGUEUR + 1).substringBeforeLast(' ').take(LONGUEUR).trim()
    }

    private companion object {
        const val HAUT_DE_PAGE = 0.45
        const val TOUT_EN_HAUT = 0.2 // pour qui envoie le papier : plus bas, c'est déjà le tableau
        const val GENRE_DANS = 0.6
        const val PLUS_GROS_QUE_LE_TEXTE = 1.25
        const val EMETTEUR = 1.12
        const val LONGUEUR = 60
        const val MOTS = 9
        const val PROPOSES = 5

        /** Ce que le papier est, sans dire de qui il vient : le nom de l'entreprise complète le titre. */
        val GENERIQUE = Regex(
            """^(votre |your |duplicata de |details? de (la |votre )?)?(facture|invoice|ticket( de caisse)?|recu|receipt|avoir|devis|quote|bon de (commande|livraison)|commande|order|note)( (d'|de |du |en |electronique|acquittee|client|n\W).*)?$""",
        )
        val GENRE = Regex("""^(?:votre |your |duplicata de |details? de (?:la |votre )?|date (?:de |du )(?:la )?|numero de (?:la )?)?(facture|invoice|devis|quote|recu|receipt)\b""")

        /** Un papier qui dit de lui-même ce qu'il est : son intitulé fait un bon titre. */
        val DOCUMENT = Regex(
            """^(votre |your |l'|un |une )?(attestation|certificat|avis|quittance|contrat|releve|echeancier|appel de|bulletin|convocation|ordonnance|constat|declaration|procuration|resiliation|carte|permis|proces|compte rendu|mise en demeure|bon de garantie|warranty|certificate|statement|contract|order confirmation|notice)\b""",
        )

        /** De grosses phrases qui ne nomment rien : elles ne servent que s'il n'y a pas mieux. */
        val PHRASE = Regex("""^(votre|vos|your|nos|notre|our|recapitulatif|resume|summary|details?|pour |l'|la |le |les |un |une |description|designation|reference|informations?|service)\b|\b(vous|nous|votre|vos)\b""")
        val POLITESSE = Regex("""^(bonjour|a (tres )?bientot|bonsoir|cher|chere|merci|bienvenue|hello|dear|hi|welcome|thanks?|paye|payee|paid|montant|solde|a payer|a regler|net a|amount|balance|client|page|original|copie|duplicata$|prelevement|preleve)\b""")
        val TABLEAU = Regex("""^(designation|description|libelle|article|quantite|qte|prix|main[- ]d'|objet)\b""")
        val CIVILITE = Regex("""^(m\.?|mr\.?|mme\.?|mlle|mrs\.?|ms\.?|monsieur|madame|mademoiselle|m\.? (et|ou) mme)(?![\w'])""")
        val RUE = Regex("""^\d{1,4}[ ,]+(bis |ter |b |t )?(.{0,12} )?(rue|allee|avenue|av|bd|bld|boulevard|chemin|che|place|pl|route|rte|impasse|imp|quai|cours|square|lotissement|residence|hameau|street|road|lane)\b|(^|\s)\d{5} [a-z]{2}|^(b\.?p\.?|cs) ?\d""")
        val NUMERO = Regex("""\s*\b(n\s?[°ºo]|no\.|num\w*|number|nr|ref\w*|#).*$|\s*#.*$""")
        val PAS_UN_TITRE = Regex("""^(sous-)?total\b|€|\bpage \d|@|www\.|https?:|\biban\b|\bsiret\b|\bn°? ?client\b""")

        /** Les mots d'un titre qui ne disent pas de quel papier il s'agit. */
        val BANALS = setOf(
            "facture", "factures", "invoice", "devis", "ticket", "recu", "recus", "receipt", "avoir", "garantie", "warranty", "achat", "commande", "order", "note", "avis", "attestation",
            "de", "du", "des", "la", "le", "les", "et", "un", "une", "au", "aux", "en", "sur", "pour", "par", "the", "of", "and", "for", "ma", "mon", "mes", "votre", "client",
        )
        val DATE = Regex(
            """\b(janvier|fevrier|mars|avril|mai|juin|juillet|aout|septembre|octobre|novembre|decembre|january|february|march|april|may|june|july|august|september|october|november|december|(19|20)\d\d)\b""",
        )
    }
}
