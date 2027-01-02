package io.github.auborddulit.scanface.papiers

import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Les papiers gardés sur le téléphone, chacun avec sa fiche : `<id>.pdf` et `<id>.json`, dans le dossier
 * privé de l'app. Un papier n'en sort que de deux façons : le serveur a confirmé l'avoir reçu, ou
 * l'utilisateur l'a supprimé lui-même (règle 3).
 */
class Depot(private val dossier: File) {
    private val _papiers = MutableStateFlow(relire())

    /** Du plus ancien au plus récent. */
    val papiers: StateFlow<List<Papier>> = _papiers

    fun pdf(id: String) = File(dossier, "$id.pdf")

    fun papier(id: String): Papier? = _papiers.value.firstOrNull { it.id == id }

    /**
     * Copie un fichier reçu dans le dossier de l'app, sans encore en faire un papier : [examiner] le regarde
     * d'abord, et rend la fiche du papier, ou lève une exception. La copie est alors effacée.
     */
    @Throws(IOException::class)
    fun ajouter(source: InputStream, examiner: (copie: File, id: String) -> Papier): Papier {
        dossier.mkdirs()
        val id = UUID.randomUUID().toString()
        val copie = File(dossier, "$id$PROVISOIRE")
        try {
            FileOutputStream(copie).use { sortie ->
                source.copyTo(sortie)
                sortie.fd.sync() // écrit pour de bon, même si le téléphone s'éteint
            }
            val papier = examiner(copie, id)
            if (!copie.renameTo(pdf(id))) throw IOException("Copie impossible")
            enregistrer(papier)
            return papier
        } finally {
            copie.delete()
        }
    }

    @Synchronized
    fun enregistrer(papier: Papier) {
        val fiche = AtomicFile(fiche(papier.id))
        val sortie = fiche.startWrite()
        try {
            sortie.write(papier.enJson().toByteArray())
            fiche.finishWrite(sortie)
        } catch (e: IOException) {
            fiche.failWrite(sortie)
            throw e
        }
        _papiers.value = (_papiers.value.filterNot { it.id == papier.id } + papier).sortedBy { it.cree }
    }

    /**
     * Change la fiche du papier [id] telle qu'elle est à cet instant. Faux s'il n'existe plus. Sur un téléphone
     * plein, le changement ne vaut que jusqu'à la fermeture de l'app.
     */
    @Synchronized
    fun modifier(id: String, changer: (Papier) -> Papier): Boolean {
        val nouveau = changer(papier(id) ?: return false)
        try {
            enregistrer(nouveau)
        } catch (_: IOException) {
            _papiers.value = _papiers.value.map { if (it.id == id) nouveau else it }
        }
        return true
    }

    /** Remplace le PDF du papier [id], d'un seul coup : l'ancien reste tant que le nouveau n'est pas écrit en entier. */
    @Synchronized
    @Throws(IOException::class)
    fun remplacerPdf(id: String, octets: ByteArray) {
        if (papier(id) == null) return
        val copie = File(dossier, "$id$PROVISOIRE")
        try {
            FileOutputStream(copie).use { sortie ->
                sortie.write(octets)
                sortie.fd.sync()
            }
            if (!copie.renameTo(pdf(id))) throw IOException("Remplacement impossible")
        } finally {
            copie.delete()
        }
    }

    /** Le papier est arrivé, ou l'utilisateur n'en veut plus : il ne reste rien de lui sur le téléphone. */
    @Synchronized
    fun retirer(id: String) {
        pdf(id).delete()
        AtomicFile(fiche(id)).delete()
        _papiers.value = _papiers.value.filterNot { it.id == id }
    }

    private fun fiche(id: String) = File(dossier, "$id.json")

    private fun relire(): List<Papier> {
        val fichiers = dossier.listFiles().orEmpty()
        fichiers.filter { it.name.endsWith(PROVISOIRE) }.forEach { it.delete() }
        // Une fiche perdue ou abîmée ne fait pas perdre le papier : il revient sur l'écran « Vérifier ».
        return fichiers.filter { it.extension == "pdf" }.map { pdf ->
            val id = pdf.nameWithoutExtension
            lireFiche(id) ?: Papier(id, "", LocalDate.now(), "", "", "", 0, Etat.A_VERIFIER, pdf.lastModified())
        }.sortedBy { it.cree }
    }

    private fun lireFiche(id: String): Papier? = try {
        val j = JSONObject(AtomicFile(fiche(id)).readFully().decodeToString())
        Papier(
            id, j.getString("titre"), LocalDate.parse(j.getString("date")), j.getString("dossier"), j.getString("bouton"),
            j.getString("nomDOrigine"), j.getInt("pages"), Etat.valueOf(j.getString("etat")), j.getLong("cree"), j.optBoolean("envoiIncertain"),
            DossierMois.lire(if (j.has("mois")) j.getString("mois") else null), j.optBoolean("photo"), j.optBoolean("pageTrouvee", true),
            Lecture.valueOf(j.optString("lecture", Lecture.AUCUNE.name)), j.optInt("essaisDeLecture"), j.optBoolean("titreTape"), j.optBoolean("dateTapee"),
            j.optJSONArray("titresPossibles")?.let { l -> List(l.length(), l::getString) }.orEmpty(), if (j.has("emetteur")) j.getString("emetteur") else null,
        )
    } catch (_: Exception) {
        null
    }

    private fun Papier.enJson() = JSONObject().put("titre", titre).put("date", date.toString()).put("dossier", dossier).put("bouton", bouton)
        .put("nomDOrigine", nomDOrigine).put("pages", pages).put("etat", etat.name).put("cree", cree).put("envoiIncertain", envoiIncertain).put("mois", mois.enCle())
        .put("photo", photo).put("pageTrouvee", pageTrouvee)
        .put("lecture", lecture.name).put("essaisDeLecture", essaisDeLecture).put("titreTape", titreTape).put("dateTapee", dateTapee)
        .put("titresPossibles", JSONArray(titresPossibles)).putOpt("emetteur", emetteur).toString()

    private companion object {
        const val PROVISOIRE = ".provisoire"
    }
}
