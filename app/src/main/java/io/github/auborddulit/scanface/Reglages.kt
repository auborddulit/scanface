package io.github.auborddulit.scanface

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.LangueAppli
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.scanface.papiers.DossierMois
import io.github.auborddulit.scanface.papiers.enCle
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Un bouton de « Ranger dans » et son dossier de départ, depuis la racine du Nextcloud (« Maison/Factures »).
 * [mois] : la forme de son dossier du mois, ou null si ses papiers vont tous dans le même dossier.
 */
data class Bouton(val id: String, val nom: String, val dossier: String, val mois: DossierMois?) {
    /** « Factures » et « Garanties » restent toujours ; les autres ont été ajoutés par l'utilisateur. */
    val ajoute: Boolean get() = id != FACTURES && id != GARANTIES

    companion object {
        const val FACTURES = "factures"
        const val GARANTIES = "garanties"

        /** « Autre… » : un dossier choisi sur le moment. */
        const val AUTRE = "autre"
    }
}

/** Les réglages, gardés sur le téléphone. Un changement s'affiche et s'enregistre tout de suite. La langue est gardée par le kit. */
class Reglages(contexte: Context) {
    private val app = contexte.applicationContext
    private val prefs = contexte.applicationContext.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    var theme by mutableStateOf(ModeTheme.depuisCle(prefs.getString(THEME, null)))
        private set

    var accent by mutableStateOf(Accent.depuisCle(prefs.getString(ACCENT, null)))
        private set

    fun choisirTheme(choix: ModeTheme) {
        theme = choix
        prefs.edit().putString(THEME, choix.cle).apply()
    }

    fun choisirAccent(choix: Accent) {
        accent = choix
        prefs.edit().putString(ACCENT, choix.cle).apply()
    }

    /** Après « Envoyer » : revenir à la photo, pour enchaîner les papiers, plutôt qu'à l'accueil. */
    var photoApresEnvoi by mutableStateOf(prefs.getBoolean(PHOTO_APRES_ENVOI, false))
        private set

    fun choisirPhotoApresEnvoi(oui: Boolean) {
        photoApresEnvoi = oui
        prefs.edit().putBoolean(PHOTO_APRES_ENVOI, oui).apply()
    }

    /** L'accès à l'appareil photo a déjà été demandé une fois : ensuite, seulement quand l'utilisateur touche le bouton. */
    val photoDemandee: Boolean get() = prefs.getBoolean(PHOTO_DEMANDEE, false)

    fun noterPhotoDemandee() = prefs.edit().putBoolean(PHOTO_DEMANDEE, true).apply()

    /** Un bouton tel qu'il est gardé. Sans nom ou sans dossier choisi, c'est « Factures » ou « Garanties », dans la langue de l'app. */
    private data class Garde(val id: String, val nom: String?, val dossier: String?, val mois: DossierMois? = DossierMois.DEFAUT)

    private var gardes by mutableStateOf(lireBoutons())

    /** Les boutons de « Ranger dans », sans « Autre… ». Recalculés à chaque lecture : la langue a pu changer. */
    val boutons: List<Bouton>
        get() {
            val textes = LangueAppli.habiller(app)
            return gardes.map { g ->
                val defaut = NOMS[g.id]?.let(textes::getString).orEmpty()
                Bouton(g.id, g.nom ?: defaut, g.dossier ?: defaut, g.mois)
            }
        }

    /** Le dossier choisi la dernière fois avec « Autre… », ou null. */
    var autreDossier by mutableStateOf(prefs.getString(AUTRE_DOSSIER, null))
        private set

    /** Le dossier du mois dans un dossier choisi avec « Autre… ». */
    var autreMois by mutableStateOf(DossierMois.lire(prefs.getString(AUTRE_MOIS, null)))
        private set

    /** La langue des noms de mois, pour un nouveau choix : celle de l'app. */
    fun langueDesMois(): String = LangueAppli.habiller(app).getString(R.string.langue_des_mois)

    /** Change le dossier du mois d'un bouton, ou de « Autre… ». Les papiers déjà rangés ou en attente ne bougent pas. */
    fun changerMois(id: String, mois: DossierMois?) {
        if (id == Bouton.AUTRE) {
            autreMois = mois
            prefs.edit().putString(AUTRE_MOIS, mois.enCle()).apply()
        } else {
            ecrireBoutons(gardes.map { if (it.id == id) it.copy(mois = mois) else it })
        }
    }

    /** Le dernier choix reste coché. */
    fun dernierChoix(): Bouton {
        val id = prefs.getString(DERNIER, null)
        val autre = autreDossier
        if (id == Bouton.AUTRE && autre != null) return Bouton(Bouton.AUTRE, "", autre, autreMois)
        return boutons.firstOrNull { it.id == id } ?: boutons.first()
    }

    fun retenirChoix(id: String, dossier: String) {
        prefs.edit().putString(DERNIER, id).apply()
        // Un dossier qui a servi ne change plus, même si la langue de l'app change.
        ecrireBoutons(gardes.map { if (it.id == id && it.dossier == null) it.copy(dossier = dossier) else it })
        if (id == Bouton.AUTRE) {
            autreDossier = dossier
            prefs.edit().putString(AUTRE_DOSSIER, dossier).apply()
        }
    }

    /** Ajoute un bouton qui porte le nom de son dossier : « Travaux » pour « Maison/Travaux ». */
    fun ajouterBouton(dossier: String) =
        ecrireBoutons(gardes + Garde(UUID.randomUUID().toString(), dossier.substringAfterLast('/'), dossier))

    fun changerDossier(id: String, dossier: String) = ecrireBoutons(
        gardes.map {
            when {
                it.id != id -> it
                it.id in NOMS -> it.copy(dossier = dossier)
                else -> it.copy(nom = dossier.substringAfterLast('/'), dossier = dossier)
            }
        },
    )

    fun retirerBouton(id: String) = ecrireBoutons(gardes.filterNot { it.id == id && it.id !in NOMS })

    private fun ecrireBoutons(nouveaux: List<Garde>) {
        gardes = nouveaux
        val tableau = JSONArray()
        nouveaux.forEach { tableau.put(JSONObject().put("id", it.id).putOpt("nom", it.nom).putOpt("dossier", it.dossier).put("mois", it.mois.enCle())) }
        prefs.edit().putString(BOUTONS, tableau.toString()).remove(ANCIENS_BOUTONS).apply()
    }

    private fun lireBoutons(): List<Garde> =
        lire(BOUTONS)?.takeIf { it.isNotEmpty() } ?: lire(ANCIENS_BOUTONS)?.takeIf { it.isNotEmpty() }?.map(::reprendre) ?: NOMS.keys.map { Garde(it, null, null) }

    private fun lire(cle: String): List<Garde>? = try {
        prefs.getString(cle, null)?.let(::JSONArray)?.let { tableau ->
            (0 until tableau.length()).map { tableau.getJSONObject(it) }.map { j ->
                val id = j.getString("id")
                // Un nom ou un dossier ne manque que pour « Factures » et « Garanties ».
                val mois = DossierMois.lire(if (j.has("mois")) j.getString("mois") else null)
                if (id in NOMS) Garde(id, null, j.optString("dossier").ifEmpty { null }, mois) else Garde(id, j.getString("nom"), j.getString("dossier"), mois)
            }
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Jusqu'à la version 0.1.8, un dossier de départ jamais choisi restait dans la langue du premier lancement
     * (« Warranties » dans une app en français). Il suit de nouveau la langue, sauf s'il vient de servir.
     */
    private fun reprendre(garde: Garde): Garde {
        val nom = NOMS[garde.id] ?: return garde
        if (prefs.getString(DERNIER, null) == garde.id) return garde
        val parDefaut = listOf(Locale.ENGLISH, Locale.FRENCH).map { langue ->
            app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(langue) }).getString(nom)
        }
        return if (garde.dossier in parDefaut) garde.copy(dossier = null) else garde
    }

    private companion object {
        /** Les deux boutons qui restent toujours, et leur nom. */
        val NOMS = mapOf(Bouton.FACTURES to R.string.factures, Bouton.GARANTIES to R.string.garanties)
        const val BOUTONS = "boutons_2"
        const val ANCIENS_BOUTONS = "boutons"
        const val DERNIER = "dernier_choix"
        const val AUTRE_DOSSIER = "autre_dossier"
        const val AUTRE_MOIS = "autre_mois"
        const val THEME = "theme"
        const val PHOTO_APRES_ENVOI = "photo_apres_envoi"
        const val PHOTO_DEMANDEE = "photo_demandee"
        const val ACCENT = "accent"
    }
}
