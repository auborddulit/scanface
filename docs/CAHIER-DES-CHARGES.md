# Cahier des charges de Scanface

Décidé avec le propriétaire le 1er janvier 2027. Ce fichier fait foi pour ce que l'app doit faire.

## Le but

Ranger un papier administratif dans son Nextcloud avec le moins d'appuis possible : **ouvrir, photographier, envoyer**.

- **Une seule page par photo.** Pour les documents de plusieurs pages, le propriétaire garde [FairScan](https://fairscan.org/).
- L'app fonctionne seule : elle a son propre appareil photo et ne dépend pas de FairScan.

## Les écrans

Maquettes validées le 01/01/2027, dans [`maquettes/`](maquettes). La couleur d'accent y est un exemple, et l'icône de l'accueil y est une ébauche : la vraie est dans `branding/`.

1. **Photo** (`1-photo.png`) : c'est l'écran d'ouverture. Le contour de la page est cherché en direct. Un appui prend la photo, puis la page est recadrée et redressée toute seule. Une maison mène à l'accueil, un éclair allume la lumière, une feuille importe un PDF. Si aucune page n'est trouvée, la photo est gardée entière et l'app le dit (`9-photo-avec-et-sans-page.png`, `10-photo-bloquee-et-page-non-trouvee.png`).
2. **Vérifier** (`2-verifier-facture.png`, le même pour une garantie) : où ranger, le titre et la date, puis « Envoyer ». L'adresse exacte du futur fichier est toujours affichée. Toucher l'aperçu montre la page en grand, avec un zoom, pour juger sa qualité (`16-titres-possibles-et-apercu.png`). « Reprendre la photo » recommence ; pour un PDF importé, c'est « Choisir un autre PDF ». Après « Envoyer », retour à l'accueil ; un réglage permet de revenir plutôt à la photo, pour enchaîner les papiers.
3. **Accueil** (`15-accueil-complet.png`, sans la note « La suite en faisant défiler… ») : les papiers en attente, toutes les factures du mois, les 3 dernières garanties, puis les 3 derniers autres papiers (envoyés avec « Autre… » ou un bouton ajouté). Toucher un papier rangé ouvre son PDF.

`2-verifier-garantie.png` et `3-accueil.png` ne valent plus : voir « Les garanties ».

## Importer un PDF

Demandé par le propriétaire le 01/01/2027, pour une facture reçue par mail ou un document de plusieurs pages fait avec FairScan.

- Deux chemins : le bouton de l'écran photo, et « Partager » vers Scanface (ou « Ouvrir avec ») depuis une autre app.
- On arrive sur le même écran « Vérifier », avec le titre et la date proposés. S'il y a déjà du texte dans le PDF, c'est lui qui est lu ; sinon, la première page est lue comme une photo.
- **Le PDF est envoyé tel quel**, quel que soit son nombre de pages : ni recadré, ni refabriqué. L'original n'est ni modifié ni effacé.
- Un fichier qui n'est pas un PDF, un PDF protégé ou abîmé : un message clair, jamais un plantage.

## Le rendu d'une photo

Décidé le 01/01/2027 : **en couleurs si le papier en a, sinon en gris**, sans réglage. Le fond est blanchi et les ombres sont atténuées. Quitter « Vérifier » sans envoyer demande confirmation : le téléphone a le seul exemplaire de la photo.

## Où vont les fichiers

- « Ranger dans » propose **Factures**, **Garanties** et **Autre…** (un dossier au choix). Le dernier choix reste coché. Le propriétaire peut ajouter ses propres boutons, chacun avec son dossier de départ.
- Dans ce dossier, un dossier par mois : `Factures/2027-01/`. Il est créé s'il n'existe pas. Chaque bouton, et « Autre… », peut s'en passer, ou changer la forme de son nom : `2027-01`, `2027-01 janvier`, `01-2027` ou `janvier 2027` (`7-dossier-du-mois-reglages.png`, `8-dossier-du-mois-nom.png`).
- Le nom est **le titre, puis la date** : `Facture EDF 2027-01-12.pdf`.
- **La date est celle écrite sur le papier**, pour le nom comme pour le dossier : une facture de décembre scannée en janvier va dans `2026-12`. Sans date trouvée, c'est celle du scan. Sans titre trouvé, le nom est juste la date.
- Un fichier déjà présent n'est **jamais** écrasé : le nouveau prend un numéro.
- Une fois le fichier bien arrivé, aucune copie ne reste sur le téléphone (sauf le temps de le lire, si on l'ouvre depuis l'accueil). Sans réseau, le scan attend sur le téléphone, visible, puis part tout seul.

## La lecture du papier

Sur le téléphone, jamais ailleurs.

- **Titre** : l'intitulé ou le nom écrit le plus gros en haut de la page. Quand ce n'est qu'une formule (« Bonjour », « Votre facture »), c'est « Facture » et le nom de l'entreprise, retrouvé dans l'adresse de son site, de son mail, ou près de « SA », « SARL »… Ce sera moins fiable sur un ticket de caisse.
- **Titres possibles** : sous le champ, jusqu'à cinq autres titres à toucher, s'il y en a.
- **Titres retenus** : l'app garde les titres des papiers rangés (200 au plus), sur le téléphone seulement, et les repropose pour la même entreprise. Ils s'effacent à la déconnexion.
- **Date** : celle de la facture ou de l'achat. Si elle n'est pas trouvée, c'est celle du jour, signalée en orange jusqu'à ce qu'on y touche (maquettes `13` et `14`).
- Tout se corrige avant l'envoi. Le PDF contient le texte reconnu, pour pouvoir chercher dedans.

## Les garanties

Décidé le 02/01/2027 : **ni durée, ni date de fin, ni tâche de rappel**. Une garantie est un papier comme un autre, rangé dans son dossier. Une tâche Nextcloud n'aurait prévenu personne : Nextcloud ne rappelle que les événements d'agenda, et Task Norris n'affiche pas les dates.

## Ce que montre l'accueil

- Les factures et les garanties sont **lues dans le Nextcloud** : ce qui y est supprimé ou renommé change aussi à l'accueil. Sans réseau, l'accueil montre la dernière liste vue et dit de quand elle date.
- Les « autres papiers » sont ceux envoyés depuis ce téléphone, tant qu'ils sont toujours à leur place : leurs dossiers peuvent contenir bien d'autres fichiers. Ce bloc repart de zéro sur un nouveau téléphone.
- Un papier touché est copié du Nextcloud, ouvert avec le lecteur de PDF du téléphone, et sa copie est effacée au retour dans Scanface.

## Ce que l'app ne fait pas

- Aucun montant ni aucune TVA : les factures servent aux déclarations de TVA, mais l'app ne fait que les ranger.
- Pas de notes de frais, pas de photo de plusieurs pages, pas de retouche à la main de l'image.

## Les étapes

Un essai sur le téléphone du propriétaire à chaque étape, avant de passer à la suivante.

1. Connexion Nextcloud, import et partage d'un PDF, envoi au bon endroit. Le titre et la date se tapent.
2. Photo et recadrage.
3. Lecture du titre et de la date, texte dans le PDF.
4. Accueil complet, ouverture d'un papier rangé. Les garanties datées et la tâche de rappel sont abandonnées.

## Pistes techniques (vérifiées le 01/01/2027 dans le code de FairScan 2.5.0)

- FairScan est sous **GPL-3.0**, compatible avec la licence de Scanface. Son module `imageprocessing` (Kotlin et OpenCV) redresse la page et nettoie l'image ; `app` contient la recherche de la page avec un modèle LiteRT, téléchargé à la fabrication depuis `pynicolas/fairscan-segmentation-model` (licence du modèle vérifiée le 01/01/2027 : GPL-3.0). Code repris : garder les en-têtes, citer l'auteur dans « À propos » et le README.
- Lecture du texte : FairScan emploie `tesseract4android`. Sa police invisible et sa façon d'ajouter le texte au PDF sont dans `AndroidPdfWriter.kt`.
- FairScan appelé par une autre app (`SCAN_TO_PDF`) rend un PDF **sans texte reconnu**. Un PDF partagé à la main depuis FairScan en contient, si une langue y est installée.
- Nextcloud : connexion par `kit-nextcloud`. Magnum P.A. range déjà des fichiers sans écraser (`nextcloud/Fichiers.kt`).
