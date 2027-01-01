package io.github.auborddulit.scanface.nextcloud

import java.io.IOException
import java.io.StringReader
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory

internal const val DAV = "DAV:"

/** Un élément d'une réponse XML du serveur, avec son espace de noms. */
internal class Noeud(val espace: String, val nom: String) {
    val enfants = mutableListOf<Noeud>()
    var texte = ""

    fun enfants(nom: String): List<Noeud> = enfants.filter { it.espace == DAV && it.nom == nom }
    fun enfant(nom: String): Noeud? = enfants(nom).firstOrNull()
}

/** Lit une réponse XML (repris de Magnum P.A.). Null si elle est abîmée ou incomplète. Aucune entité externe n'est suivie. */
internal fun lireXml(texte: String): Noeud? = try {
    val lecteur = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
    lecteur.setInput(StringReader(texte))
    val pile = ArrayDeque<Noeud>()
    var racine: Noeud? = null
    var evenement = lecteur.eventType
    while (evenement != XmlPullParser.END_DOCUMENT) {
        when (evenement) {
            XmlPullParser.START_TAG -> {
                val noeud = Noeud(lecteur.namespace.orEmpty(), lecteur.name)
                pile.lastOrNull()?.enfants?.add(noeud)
                if (racine == null) racine = noeud
                pile.addLast(noeud)
            }
            XmlPullParser.TEXT -> pile.lastOrNull()?.let { it.texte += lecteur.text.orEmpty() }
            XmlPullParser.END_TAG -> pile.removeLastOrNull()
        }
        evenement = lecteur.next()
    }
    racine.takeIf { pile.isEmpty() }
} catch (_: XmlPullParserException) {
    null
} catch (_: IOException) {
    null
}
