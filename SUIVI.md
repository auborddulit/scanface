# Suivi de Scanface

À lire en premier à chaque nouvelle session, et à tenir à jour.

## Où on en est

- [x] L'app de départ, faite avec la commande « nouvelle app » du kit : accueil vide, réglages, « À propos ».
- [x] **Icône** : un visage dans le cadre du scanner, avec la barre de scan, une balafre et l'air de mauvaise humeur. Dessin dans `branding/arcticons/scanface.svg`.
- [ ] **Clé de signature** : le propriétaire la crée avec son propre outil, et en garde une copie. Deux secrets dans GitHub (*Settings → Secrets and variables → Actions*) : `KEYSTORE_BASE64` et `KEYSTORE_PASSWORD`. Sans eux, rien n'est publié.
- [ ] **Empreinte de la clé** : après la première publication, la noter dans `fabrication.yml`.
- [x] **Couleur de l'icône** (#FFFF66, jaune citron) : ajoutée au kit.
- [x] **Pack Mister Trait** : l'icône y est depuis le 01/01/2027.
- [ ] **Étape 1** : connexion Nextcloud, import et partage d'un PDF, envoi au bon endroit. Le code est fait ; reste l'essai sur le téléphone, avec un vrai Nextcloud.
- **Ne pas commencer l'étape 2 sans l'accord du propriétaire.**
- [ ] Étape 2 : photo et recadrage.
- [ ] Étape 3 : lecture du titre et de la date, texte dans le PDF.
- [ ] Étape 4 : garanties, tâche de rappel, accueil complet.

## Décisions

- 01/01/2027 : le propriétaire a validé les maquettes et le cahier des charges (`docs/`). Le nom vient de la conversation avec lui.
- 01/01/2027 : icône « mauvaise humeur », fond jaune citron et signature « Dis bonjour à mon petit scan ! » choisis par le propriétaire.
- 01/01/2027 : maquettes de l'étape 1 validées (`docs/maquettes/4` à `6`), avec « Ajouter un bouton ». Le visage qu'on y voit est une ébauche.

### Prises par Claude pendant l'étape 1

- Nom déjà pris : le nouveau fichier reçoit « (2) ». Si le fichier déjà là est exactement le même (réponse du serveur perdue en route), le papier est considéré comme arrivé.
- Quitter « Vérifier » sans envoyer oublie la copie importée : l'original est toujours là d'où il vient. Quitter une correction remet le papier en attente, tel quel.
- Un appui sur un papier en attente propose : envoyer maintenant, corriger, supprimer (avec confirmation). Ce panneau n'est pas dans les maquettes.
- Se déconnecter ne supprime pas les papiers en attente ; ils partent à la connexion suivante.
- `targetSdk` 36, comme Magnum P.A. : dès 37, Android demande une autorisation de plus pour joindre un serveur à la maison.
- Pas de sauvegarde Android (`allowBackup=false`) : les papiers et la connexion ne quittent pas le téléphone par ce chemin.
- OkHttp pour ranger les fichiers, WorkManager pour l'envoi dès que le réseau revient (Apache 2.0 tous les deux).
- Les garanties se rangent sans durée jusqu'à l'étape 4.

## À signaler au kit

Aucun ticket n'est encore ouvert dans son dépôt.

- `ChampDeSaisie` ne permet pas d'afficher une date avec ses barres pendant la saisie : l'app a son propre `ChampDate`.
- Le client HTTP de `kit-nextcloud` ne sait ni lister, ni créer un dossier, ni envoyer un fichier ; Magnum P.A. et Scanface ont chacune leur version.

## Questions en attente

- Aucune.
