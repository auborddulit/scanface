package io.github.auborddulit.scanface

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.auborddulit.kit.BandeauHote
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.scanface.papiers.Papier
import io.github.auborddulit.scanface.photo.Viseur
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.lerpQuad

/**
 * L'écran d'ouverture : l'image en direct, le contour de la page, et un seul gros bouton. Toujours sombre,
 * comme tout appareil photo. [reprend] : le papier dont on refait la photo ; la maison devient alors un retour.
 */
@Composable
fun EcranPhoto(atelier: Atelier, bandeau: SnackbarHostState, reprend: Papier?, onQuitter: () -> Unit, onImporter: () -> Unit) {
    KitTheme(ModeTheme.SOMBRE, atelier.reglages.accent) {
        val portee = rememberCoroutineScope()
        val viseur = remember { Viseur() }
        val permission = rememberPermissionPhoto(atelier.reglages)
        var prise by remember { mutableStateOf(false) }
        val enCours = prise || atelier.scanEnCours

        Column(Modifier.fillMaxSize().background(Kit.couleurs.fond).windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (!permission.accordee) {
                    Empechement(R.string.photo_bloquee, R.string.photo_bloquee_texte, R.string.photo_autoriser, permission.demander)
                } else {
                    ImageEnDirect(atelier, viseur)
                }
                BandeauHote(bandeau, Modifier.align(Alignment.BottomCenter))
            }
            if (permission.accordee && !viseur.enPanne) Consigne(enCours, viseur.contour != null)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 44.dp).padding(top = 16.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                if (reprend == null) BoutonPhoto(Icones.Maison, stringResource(R.string.accueil), onQuitter)
                else BoutonPhoto(KitIcones.Retour, stringResource(R.string.photo_annuler), onQuitter)
                if (permission.accordee && !viseur.enPanne) {
                    Declencheur(actif = viseur.pret && !enCours) {
                        prise = true
                        // Le message du papier d'avant cacherait « Envoyer » sur l'écran suivant.
                        bandeau.currentSnackbarData?.dismiss()
                        portee.launch {
                            atelier.scanner(viseur.prendre(), reprend)
                            // Réussie, la photo fait place à « Vérifier ». Sinon, l'image en direct revient ici.
                            snapshotFlow { atelier.scanEnCours }.first { !it }
                            viseur.figee = null
                            prise = false
                        }
                    }
                }
                BoutonPhoto(Icones.Importer, stringResource(R.string.importer), onImporter)
            }
        }
    }
}

@Composable
private fun ImageEnDirect(atelier: Atelier, viseur: Viseur) {
    if (viseur.enPanne) {
        // Retirer l'image en direct puis la remettre rebranche l'appareil photo.
        Empechement(R.string.photo_panne, R.string.photo_panne_texte, R.string.photo_reessayer) { viseur.enPanne = false }
        return
    }
    val couche = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Box(Modifier.aspectRatio(if (couche) 4f / 3 else 3f / 4)) {
        atelier.appareil.Apercu(viseur, Modifier.fillMaxSize())
        viseur.figee?.let { Image(it.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        Contour(viseur.contour)
        if (viseur.aUneLumiere) {
            BoutonPhoto(
                Icones.Eclair, stringResource(if (viseur.lumiere) R.string.lumiere_eteindre else R.string.lumiere_allumer),
                onClick = { viseur.eclairer(!viseur.lumiere) }, Modifier.align(Alignment.TopEnd).padding(16.dp), allume = viseur.lumiere,
            )
        }
    }
}

/** Le contour de la page, avec un rond à chaque coin. Il glisse d'une place à l'autre au lieu de sauter. */
@Composable
private fun Contour(cible: Quad?) {
    val couleur = Kit.couleurs.accent
    var affiche by remember { mutableStateOf<Quad?>(null) }
    LaunchedEffect(cible) {
        val depart = affiche
        if (cible == null || depart == null) affiche = cible
        else animate(0f, 1f, animationSpec = tween(150)) { part, _ -> affiche = lerpQuad(depart, cible, part) }
    }
    Canvas(Modifier.fillMaxSize()) {
        affiche?.let { page ->
            fun Point.ici() = Offset(x.toFloat() * size.width, y.toFloat() * size.height)
            page.edges().forEach {
                drawLine(couleur, it.from.ici(), it.to.ici(), 4.dp.toPx())
                drawCircle(couleur, 8.dp.toPx(), it.from.ici())
            }
        }
    }
}

/** Ce que l'app voit, en une ligne. Lu aussi à voix haute par le lecteur d'écran. */
@Composable
private fun Consigne(enCours: Boolean, pageTrouvee: Boolean) {
    val c = Kit.couleurs
    Column(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 24.dp).padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val texte = if (enCours) R.string.photo_en_cours else if (pageTrouvee) R.string.page_trouvee else R.string.page_cadrer
        Text(stringResource(texte), style = MaterialTheme.typography.bodyMedium, color = c.texte, textAlign = TextAlign.Center)
        // Sa place reste prise quand elle est cachée : sinon, en gros texte, l'image en direct changerait sans cesse de taille.
        val cachee = enCours || pageTrouvee
        Text(
            stringResource(R.string.page_cadrer_aide), if (cachee) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier,
            style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire, textAlign = TextAlign.Center,
        )
    }
}

/** L'appareil photo n'est pas utilisable : pourquoi, et quoi faire. */
@Composable
private fun Empechement(titre: Int, texte: Int, bouton: Int, onBouton: () -> Unit) {
    val c = Kit.couleurs
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).background(c.carte, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icones.Appareil, contentDescription = null, Modifier.size(44.dp), tint = c.accent)
        }
        Text(
            stringResource(titre), Modifier.padding(top = 24.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium, color = c.texte, textAlign = TextAlign.Center,
        )
        Text(
            stringResource(texte), Modifier.padding(top = 8.dp, bottom = 24.dp),
            style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, textAlign = TextAlign.Center,
        )
        BoutonPrincipal(stringResource(bouton), onBouton, Modifier.widthIn(max = 320.dp))
    }
}

@Composable
internal fun BoutonPhoto(icone: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, allume: Boolean = false) {
    val c = Kit.couleurs
    Box(
        modifier.size(56.dp).clip(CircleShape).background(if (allume) c.accent else c.carte).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icone, contentDescription = description, tint = if (allume) c.surAccent else c.texte)
    }
}

@Composable
private fun Declencheur(actif: Boolean, onClick: () -> Unit) {
    val c = Kit.couleurs
    val description = stringResource(R.string.photo_prendre)
    Box(
        Modifier.size(84.dp).clip(CircleShape).border(5.dp, c.texte, CircleShape)
            .clickable(enabled = actif, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(62.dp).background(if (actif) c.accent else c.texteAttenue, CircleShape))
    }
}

private class PermissionPhoto(val accordee: Boolean, val demander: () -> Unit)

/** L'accès à l'appareil photo : demandé une fois tout seul, puis par le bouton. Quand Android ne le demande plus, ses réglages s'ouvrent. */
@Composable
private fun rememberPermissionPhoto(reglages: Reglages): PermissionPhoto {
    val contexte = LocalContext.current
    val activite = LocalActivity.current
    var accordee by remember { mutableStateOf(contexte.photoPermise()) }
    // Elle a pu changer dans les réglages d'Android.
    LifecycleResumeEffect(Unit) {
        accordee = contexte.photoPermise()
        onPauseOrDispose { }
    }
    fun expliquer() = activite?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true
    var expliquait by remember { mutableStateOf(true) }
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { oui ->
        accordee = oui
        // Ni avant ni après la demande : Android n'a rien montré, l'utilisateur a refusé pour de bon.
        if (!oui && !expliquait && !expliquer()) {
            contexte.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexte.packageName, null)))
        }
    }
    LaunchedEffect(Unit) {
        if (!accordee && !reglages.photoDemandee) {
            reglages.noterPhotoDemandee()
            demande.launch(Manifest.permission.CAMERA)
        }
    }
    return PermissionPhoto(accordee) {
        expliquait = expliquer()
        demande.launch(Manifest.permission.CAMERA)
    }
}

private fun Context.photoPermise() = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
