package io.github.auborddulit.scanface.papiers

import android.util.AtomicFile
import io.github.auborddulit.scanface.page.TitreConnu
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Les titres des papiers déjà rangés, pour les proposer au prochain papier de la même entreprise. Gardés dans
 * [memoire], sur le téléphone seulement, et effacés à la déconnexion. Du plus récent au plus ancien.
 */
class TitresDonnes(private val memoire: File) {
    @get:Synchronized
    var tous: List<TitreConnu> = relire()
        private set

    /** Un papier est arrivé dans le Nextcloud sous ce titre. */
    @Synchronized
    fun retenir(papier: Papier) {
        val titre = Papier.titreNet(papier.titre).ifEmpty { return }
        val avant = tous.firstOrNull { it.titre.equals(titre, ignoreCase = true) && it.emetteur == papier.emetteur }
        tous = (listOf(TitreConnu(titre, papier.emetteur, (avant?.fois ?: 0) + 1)) + tous.filter { it !== avant }).take(RETENUS)
        val fichier = AtomicFile(memoire)
        try {
            val sortie = fichier.startWrite()
            try {
                sortie.write(JSONArray(tous.map { JSONObject().put("titre", it.titre).putOpt("emetteur", it.emetteur).put("fois", it.fois) }).toString().toByteArray())
                fichier.finishWrite(sortie)
            } catch (_: IOException) {
                fichier.failWrite(sortie)
            }
        } catch (_: IOException) {
            // Téléphone plein : ces titres valent jusqu'à la fermeture de l'app.
        }
    }

    @Synchronized
    fun oublier() {
        tous = emptyList()
        AtomicFile(memoire).delete()
    }

    private fun relire(): List<TitreConnu> = try {
        val l = JSONArray(AtomicFile(memoire).readFully().decodeToString())
        List(l.length()) { i -> l.getJSONObject(i).run { TitreConnu(getString("titre"), if (has("emetteur")) getString("emetteur") else null, getInt("fois")) } }
    } catch (_: Exception) {
        emptyList() // Aucun encore, ou abîmé : l'app réapprend.
    }

    private companion object {
        const val RETENUS = 200
    }
}
