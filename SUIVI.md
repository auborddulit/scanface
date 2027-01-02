# Suivi de Scanface

À lire en premier à chaque nouvelle session, et à tenir à jour.

## Où on en est

- [x] L'app de départ, faite avec la commande « nouvelle app » du kit : accueil vide, réglages, « À propos ».
- [x] **Icône** : un visage dans le cadre du scanner, avec la barre de scan, une balafre et l'air de mauvaise humeur. Dessin dans `branding/arcticons/scanface.svg`.
- [x] **Clé de signature** : créée par le propriétaire, qui en garde une copie, et mise dans les secrets GitHub. Première publication le 01/01/2027.
- [x] **Empreinte de la clé** : notée dans `fabrication.yml`. Une version signée avec une autre clé n'est pas publiée.
- [x] **Couleur de l'icône** (#FFFF66, jaune citron) : ajoutée au kit.
- [x] **Pack Mister Trait** : l'icône y est depuis le 01/01/2027.
- [x] **Étape 1** : connexion Nextcloud, import et partage d'un PDF, envoi au bon endroit. Publiée (0.1.12). Son essai avec le vrai Nextcloud du propriétaire n'a pas été raconté en détail.
- [ ] **Étape 2** : photo et recadrage. Codée le 01/01/2027, avec l'accord du propriétaire ; reste son essai sur le téléphone : l'appareil photo et le modèle n'ont jamais tourné sur un vrai téléphone.
- [ ] **Étape 3** : lecture du titre et de la date, texte dans le PDF. Publiée (0.1.20) le 01/01/2027, avec l'accord du propriétaire (il essaiera l'étape 2 plus tard) ; reste son essai sur le téléphone : Tesseract n'a jamais tourné sur un vrai téléphone.
- [ ] **Étape 4** : accueil complet, ouverture d'un papier rangé. Publiée (0.1.23) le 02/01/2027, avec l'accord du propriétaire ; reste son essai sur le téléphone, avec son vrai Nextcloud et son lecteur de PDF. C'est la dernière étape prévue.
- [ ] **Premier retour du propriétaire** (02/01/2027) : titre souvent faux sur les factures à logo, et envie de voir la page en grand. Publié (0.1.25) le 02/01/2027, puis fond blanc des papiers en couleur ; reste son essai sur ses vrais papiers.

## Décisions

- 01/01/2027 : le propriétaire a validé les maquettes et le cahier des charges (`docs/`). Le nom vient de la conversation avec lui.
- 01/01/2027 : icône « mauvaise humeur », fond jaune citron et signature « Dis bonjour à mon petit scan ! » choisis par le propriétaire.
- 01/01/2027 : maquettes de l'étape 1 validées (`docs/maquettes/4` à `6`), avec « Ajouter un bouton ». Le visage qu'on y voit est une ébauche.
- 01/01/2027 : le dossier du mois se règle bouton par bouton (oui ou non, et quatre formes de nom). Maquettes validées : `docs/maquettes/7` et `8`.
- 01/01/2027, étape 2 : rendu automatique (en couleurs si le papier en a, sinon en gris), sans réglage. Après « Envoyer », retour à l'accueil, avec un réglage pour revenir à la photo. Sans page trouvée, la photo est gardée entière. Maquettes validées : `docs/maquettes/9` à `12`.

- 01/01/2027, étape 3 : lecture en français et en anglais seulement, langues livrées dans l'app. Une date non trouvée est celle du jour, avec un contour et un texte **orange** (abricot du kit) qui disparaissent dès qu'on touche à la date. Le guide du kit ne prévoit que le rouge : exception voulue par le propriétaire. « Envoyer » marche sans attendre la fin de la lecture. Maquettes validées : `docs/maquettes/13` et `14`.

- 02/01/2027, étape 4 : **plus de durée, de date de fin ni de tâche pour les garanties**. L'accueil lit le Nextcloud, un appui ouvre le PDF, et les papiers rangés avec « Autre… » ont leur bloc. Maquette validée : `docs/maquettes/15`.

- 02/01/2027, après son premier essai : titres possibles à toucher sous le champ, titres déjà donnés retenus sur le téléphone, aperçu en grand avec zoom. Maquette validée : `docs/maquettes/16`.

### Prises par Claude pendant l'étape 1

- Nom déjà pris : le nouveau fichier reçoit « (2) », même si c'est exactement le même PDF (choix du propriétaire, 01/01/2027). Seule exception : si la réponse du serveur s'est perdue pendant l'envoi, le fichier identique déjà là est ce papier, et il n'est pas rangé deux fois.
- Quitter « Vérifier » sans envoyer oublie la copie importée : l'original est toujours là d'où il vient. Quitter une correction remet le papier en attente, tel quel.
- Un appui sur un papier en attente propose : envoyer maintenant, corriger, supprimer (avec confirmation). Ce panneau n'est pas dans les maquettes.
- Se déconnecter ne supprime pas les papiers en attente ; ils partent à la connexion suivante.
- `targetSdk` 36, comme Magnum P.A. : dès 37, Android demande une autorisation de plus pour joindre un serveur à la maison.
- Pas de sauvegarde Android (`allowBackup=false`) : les papiers et la connexion ne quittent pas le téléphone par ce chemin.
- OkHttp pour ranger les fichiers, WorkManager pour l'envoi dès que le réseau revient (Apache 2.0 tous les deux).
- Le nom et le dossier de départ de « Factures » et « Garanties » suivent la langue de l'app, tant que le dossier n'a été ni choisi ni utilisé.
- La langue des noms de mois est gardée avec le choix : « 2027-02 février » ne devient pas « February » si la langue de l'app change. Un papier déjà en attente garde le dossier qu'il avait.

### Prises par Claude pendant l'étape 2

- La recherche et le redressement de la page reprennent le code de FairScan, tel quel, dans le module `page` (voir `page/README.md`). Le modèle est dans le dépôt : la fabrication ne télécharge rien de plus. Il est publié en GPL-3.0 ; les photos qui ont servi à l'entraîner sont en CC BY-NC-SA et ne sont pas dans l'app.
- CameraX et LiteRT sont des bibliothèques libres écrites par Google, pas des services Google : elles tournent sur le téléphone, sans compte ni réseau.
- L'APK ne vise que les processeurs 64 bits (`arm64-v8a`), pour rester léger.
- Le PDF est écrit par l'app elle-même (`PdfUnePage`) : celui d'Android serait bien plus lourd.
- Quitter « Vérifier » après une photo demande confirmation : c'est le seul exemplaire (règle 3).
- Prendre une photo efface le message du papier d'avant : il cachait « Envoyer » sur l'écran suivant.
- Un PDF partagé n'allume pas l'appareil photo.

### Prises par Claude pendant l'étape 3

- Tesseract (`tesseract4android`, comme FairScan) lit les images. Il n'existe que sur JitPack : ce dépôt ne sert que pour lui (`settings.gradle.kts`). Les langues sont les versions rapides de Tesseract (Apache 2.0), dans `app/src/main/assets/tessdata`.
- PdfBox lit le texte qu'un PDF importé contient déjà ; un PDF importé n'est jamais modifié.
- Le choix du titre et de la date (`page/.../Lecture.kt`) suit des règles simples, sans modèle : essayées sur 22 papiers inventés, dont 10 photographiés de biais et flous. Si le plus gros texte est seulement « Facture », le nom écrit en gros tout en haut le complète. Une échéance, une naissance ou une période n'est jamais prise pour la date.
- Le texte s'ajoute au PDF après coup : la photo est d'abord mise à l'abri (règle 3). L'envoi attend la fin de la lecture, une minute au plus par essai. Une lecture qui ferme l'app est retentée une fois, puis abandonnée.
- « Reprendre la photo » relit le papier, et garde ce qui a été tapé à la main.

### Prises par Claude pendant l'étape 4

- L'accueil se relit quand on y arrive, quand on revient dans l'app et quand un papier est arrivé ; jamais en fond. Pour les garanties, les dossiers du mois sont ouverts du plus récent au plus ancien, et seulement ce qu'il faut pour en montrer 3.
- Un dossier du mois est reconnu sous ses quatre formes, en français et en anglais : changer la forme dans les réglages ne fait pas disparaître les factures du mois.
- Un PDF mis là par un autre chemin apparaît aussi ; sans date dans son nom, il passe après les autres.
- La dernière liste vue (des noms de fichiers, aucun PDF) est gardée sur le téléphone, et effacée à la déconnexion.
- Scanface ne se propose pas pour ouvrir ses propres PDF : elle les réimporterait.
- « Ils partiront tout seuls… » n'est plus sous les papiers en attente : la maquette validée ne l'a pas, et chaque ligne dit déjà ce qu'elle attend.

### Prises par Claude après le premier retour

- Le nom de l'entreprise (`page/.../Titre.kt`) vient de son site ou de son mail, ou de « SA », « SARL »… ; le site ne l'emporte que si le papier écrit aussi ce nom ailleurs. L'adresse du destinataire n'est jamais un titre. Essayé sur 42 papiers inventés, dont 20 à logo.
- Un titre retenu s'impose seulement pour la même entreprise, s'il est écrit sur le papier ou a été donné deux fois ; sinon, il est juste proposé. Un titre avec un mois ou une année n'est pas repris. Il est retenu quand le papier est arrivé, pas avant.
- « Lu aussi sur le papier » (maquette) est devenu « Titres possibles » : certains viennent de la mémoire, pas du papier. La pastille choisie est celle du kit, en bleu plein.
- L'aperçu en grand est posé par-dessus « Vérifier » : rien de ce qui est tapé ne bouge.
- Fond blanc pour les papiers en couleur (demandé par le propriétaire, 02/01/2027) : FairScan n'enlève les ombres que des pages grises. `page/.../Blanchir.kt` s'en charge, sans modifier le code de FairScan. Une ombre a un bord flou, un aplat imprimé un bord net. Un papier bleu très pâle ou crème devient blanc : rien ne le distingue d'un papier blanc sous une lumière bleue ou jaune.
- Limite connue : un morceau de page sombre, séparé du reste par une bande de couleur, peut rester un peu gris.

## À signaler au kit

Aucun ticket n'est encore ouvert dans son dépôt.

- `PanneauChoix` ne permet pas une explication sous chaque choix : l'app a son propre `ChoixForme`.
- `ChampDeSaisie` ne permet pas d'afficher une date avec ses barres pendant la saisie : l'app a son propre `ChampDate`.
- Aucun champ du kit n'a d'état « à vérifier » : l'orange de la date est dans `ChampDate`.
- `Dates` n'a pas « 12 janvier » (jour et mois entier, sans le nom du jour) : l'accueil l'écrit lui-même.
- Le client HTTP de `kit-nextcloud` ne sait ni lister, ni créer un dossier, ni envoyer un fichier ; Magnum P.A. et Scanface ont chacune leur version.

## Questions en attente

- Aucune.
