package io.github.auborddulit.scanface

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.ChampDeSaisie
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Filtre
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.RangeeFiltres
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.scanface.papiers.DateTapee
import io.github.auborddulit.scanface.papiers.DossierMois
import io.github.auborddulit.scanface.papiers.Lecture
import io.github.auborddulit.scanface.papiers.Papier
import io.github.auborddulit.scanface.papiers.enCle
import java.time.LocalDate

/**
 * L'écran « Vérifier » : où ranger, le titre, la date, et l'adresse exacte du futur fichier.
 * [correction] : le papier attend déjà son envoi ; revenir en arrière ne le supprime pas.
 */
@Composable
fun EcranVerifier(
    atelier: Atelier, papier: Papier, correction: Boolean,
    onAutre: (Papier) -> Unit, onEnvoyer: (Papier) -> Unit, onRetour: () -> Unit,
) {
    val c = Kit.couleurs
    val clavier = LocalFocusManager.current
    // Pendant la lecture, la date du jour n'est qu'un exemple grisé : le champ est vide.
    val enLecture = !correction && papier.lecture == Lecture.A_FAIRE
    var titre by rememberSaveable { mutableStateOf(papier.titre) }
    var chiffres by rememberSaveable { mutableStateOf(if (enLecture && !papier.dateTapee) "" else DateTapee.ecrire(papier.date)) }
    var titreTape by rememberSaveable { mutableStateOf(papier.titreTape) }
    var dateTapee by rememberSaveable { mutableStateOf(papier.dateTapee) }
    var dateTouchee by rememberSaveable { mutableStateOf(papier.dateTapee) }
    var bouton by rememberSaveable { mutableStateOf(papier.bouton.ifEmpty { atelier.reglages.dernierChoix().id }) }
    var dossier by rememberSaveable { mutableStateOf(papier.dossier.ifEmpty { atelier.reglages.dernierChoix().dossier }) }
    var mois by rememberSaveable { mutableStateOf((if (papier.dossier.isEmpty()) atelier.reglages.dernierChoix().mois else papier.mois).enCle()) }
    var choixDossier by rememberSaveable { mutableStateOf(false) }
    var enGrand by rememberSaveable { mutableStateOf(false) }

    // Sans date, c'est celle du jour (cahier des charges).
    val date = if (chiffres.isEmpty()) atelier.aujourdhui() else DateTapee.lire(chiffres, atelier.aujourdhui())
    val resultat = papier.copy(
        titre = titre.trim(), date = date ?: papier.date, bouton = bouton, dossier = dossier, mois = DossierMois.lire(mois),
        titreTape = titreTape, dateTapee = dateTapee,
    )

    // La lecture est finie : elle remplit ce que l'utilisateur n'a pas tapé lui-même.
    LaunchedEffect(papier.lecture) {
        if (correction || enLecture) return@LaunchedEffect
        if (!titreTape) titre = papier.titre
        if (!dateTapee) chiffres = DateTapee.ecrire(papier.date)
    }

    val reprendre = { onAutre(resultat) }.takeUnless { correction }

    BackHandler(onBack = onRetour)
    Column(Modifier.fillMaxSize()) {
        EnTeteSecondaire(stringResource(R.string.verifier), onRetour)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val bords = Modifier.padding(horizontal = 16.dp)
            CartePapier(atelier, papier, bords, onAgrandir = { clavier.clearFocus(); enGrand = true }, onAutre = reprendre)
            TitreSection(stringResource(R.string.ranger_dans), bords)
            RangeeFiltres(
                atelier.reglages.boutons.map { Filtre(it.id, it.nom) } + Filtre(Bouton.AUTRE, stringResource(R.string.autre)),
                choisi = bouton,
                onChoix = { id ->
                    val choisi = atelier.reglages.boutons.firstOrNull { it.id == id }
                    if (choisi == null) choixDossier = true
                    else { bouton = id; dossier = choisi.dossier; mois = choisi.mois.enCle() }
                },
            )
            Spacer(Modifier.height(16.dp))
            ChampDeSaisie(
                titre, { titre = it; titreTape = true }, bords, titre = stringResource(R.string.titre), exemple = stringResource(R.string.titre_exemple),
                clavier = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            if (papier.titresPossibles.isNotEmpty()) {
                Aide(stringResource(R.string.titres_possibles), bords.padding(start = 10.dp, top = 8.dp))
                RangeeFiltres(papier.titresPossibles.map { Filtre(it, it) }, choisi = titre.trim(), onChoix = { clavier.clearFocus(); titre = it; titreTape = true })
                Spacer(Modifier.height(12.dp))
            } else {
                Spacer(Modifier.height(20.dp))
            }
            ChampDate(
                chiffres, { if (it != chiffres) { chiffres = it; dateTapee = true } }, stringResource(R.string.date),
                exemple = if (enLecture && !dateTapee) dateAffichee(atelier.aujourdhui()) else stringResource(R.string.date_exemple),
                erreur = if (date == null && chiffres.length == DateTapee.CHIFFRES) stringResource(R.string.date_erreur) else null, bords,
                alerte = if (!correction && !dateTouchee && papier.lecture == Lecture.DATE_ABSENTE) stringResource(R.string.date_absente) else null,
                onToucher = { dateTouchee = true },
            )
            val aide = when {
                enLecture -> R.string.lecture_en_cours
                !correction && papier.lecture == Lecture.DATE_ABSENTE && !dateTouchee -> null // l'alerte du champ le dit déjà
                !correction && papier.lecture == Lecture.DATE_TROUVEE && !dateTapee ->
                    if (titreTape || papier.titre.isEmpty()) R.string.date_lue else R.string.titre_et_date_lus
                resultat.mois != null -> R.string.date_aide
                else -> null
            }
            if (aide != null) Aide(stringResource(aide), bords.padding(start = 10.dp, top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 16.dp)) {
            Column(Modifier.padding(start = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.dans_ton_nextcloud), style = MaterialTheme.typography.labelMedium, color = c.texteSecondaire)
                if (date == null) {
                    Text(stringResource(R.string.date_a_finir), style = MaterialTheme.typography.bodyMedium, color = c.texte)
                } else {
                    Text(cheminAffiche(resultat.dossierFinal) + " /", style = MaterialTheme.typography.bodyMedium, color = c.texte)
                    Text(resultat.nomDuFichier, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = c.texte)
                }
            }
            BoutonPrincipal(stringResource(R.string.envoyer), onClick = { clavier.clearFocus(); onEnvoyer(resultat) }, actif = date != null)
        }
    }

    if (enGrand) {
        EcranApercu(atelier, papier, onAutre = reprendre?.let { { enGrand = false; it() } }, onFermer = { enGrand = false })
    }
    if (choixDossier) {
        ChoixDossier(atelier, onChoix = { bouton = Bouton.AUTRE; dossier = it; mois = atelier.reglages.autreMois.enCle() }, onFermer = { choixDossier = false })
    }
}

/** « 15/01/2027 », comme le champ l'affichera. */
private fun dateAffichee(date: LocalDate): String = Barres.filter(AnnotatedString(DateTapee.ecrire(date))).text.text

/** La première page ; pour un PDF importé, son nom et son nombre de pages ; pour une photo, si la page n'a pas été trouvée. */
@Composable
private fun CartePapier(atelier: Atelier, papier: Papier, modifier: Modifier, onAgrandir: () -> Unit, onAutre: (() -> Unit)?) {
    val c = Kit.couleurs
    val largeur = with(LocalDensity.current) { 64.dp.roundToPx() }
    val image by produceState<Bitmap?>(null, papier.id) { value = atelier.vignette(papier.id, largeur) }
    Carte(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val forme = RoundedCornerShape(4.dp)
            // Le papier reste blanc en thème sombre, comme le vrai.
            Box(Modifier.size(70.dp, 90.dp).clickable(onClickLabel = stringResource(R.string.apercu_agrandir), role = Role.Button, onClick = onAgrandir)) {
                Box(Modifier.size(64.dp, 86.dp).clip(forme).background(Color.White).border(1.dp, c.separateur, forme)) {
                    image?.let { Image(it.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), Alignment.TopCenter, ContentScale.Crop) }
                }
                Box(Modifier.align(Alignment.BottomEnd).size(30.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icones.Loupe, contentDescription = stringResource(R.string.apercu_voir), Modifier.size(18.dp), tint = c.surAccent)
                }
            }
            Column(Modifier.weight(1f)) {
                if (papier.nomDOrigine.isNotEmpty()) {
                    Text(papier.nomDOrigine, style = MaterialTheme.typography.labelLarge, color = c.texte, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                }
                if (papier.photo && !papier.pageTrouvee) {
                    Text(stringResource(R.string.page_non_trouvee), style = MaterialTheme.typography.labelLarge, color = c.texte)
                    Aide(stringResource(R.string.page_non_trouvee_aide))
                }
                if (papier.pages > 0 && !papier.photo) Aide(pluralStringResource(R.plurals.pages, papier.pages, papier.pages))
                if (onAutre != null) {
                    OutlinedButton(
                        onClick = onAutre, modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, c.texteAttenue), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                    ) {
                        Text(stringResource(if (papier.photo) R.string.photo_reprendre else R.string.autre_pdf), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
