# Scanface — consignes pour Claude Code

*FR : Dis bonjour à mon petit scan ! · EN : Say hello to my little scan!*

- Dépôt : `auborddulit/scanface`, privé au départ ; le propriétaire le rendra public
- Identifiant : `io.github.auborddulit.scanface` (ne change plus après la première publication)
- Nom affiché : « Scan » fin, « face » en gras
- Licence : GPL-3.0 ou ultérieure. Vérifier que chaque bibliothèque est compatible.

## Le kit fait foi

Le look, le code commun et la façon de travailler viennent du sous-module `kit-graphisme-app/`. Avant de commencer, lire ses fichiers `CLAUDE.md`, `GUIDE-DE-STYLE.md` et `BRANCHER-LE-KIT.md`. En cas de contradiction, ce fichier passe avant le guide ; signaler la contradiction au lieu de trancher seul.

- Reprendre ce que le kit fournit (écrans, dates, recherche, secrets, notifications, connexion Nextcloud) au lieu de le réécrire. Un manque du kit devient un ticket dans son dépôt.
- Une maquette validée avant tout changement d'écran.
- Tutoiement ; anglais dans `values/`, français dans `values-fr/`. Aucun texte ni code couleur dans les écrans.
- Un bandeau, jamais de toast. Aucun service Google.

## Avec qui tu travailles

Le propriétaire n'est pas développeur : il décide, et essaie l'app sur son téléphone (Pixel sous CalyxOS).

- Français simple, sans jargon.
- S'arrêter et demander avant tout choix qui change ce qu'il voit, ce qui sort du téléphone, ou qui serait pénible à défaire. Questions à choix cliquables, celui conseillé en premier, marqué « (recommandé) ».
- Décider seul pour le reste (bibliothèques, organisation du code, essais), et le dire en une phrase.
- À la fin de chaque étape : ce qui marche, ce qui n'a pas été vérifié, ce qu'il doit essayer.
- Ne jamais affaiblir un essai pour le faire passer. Ne jamais demander un mot de passe ou une clé dans la conversation.
- Tenir à jour `SUIVI.md`, et le lire en premier.

## But

Un papier, une photo, et il est rangé dans ton Nextcloud.

Papiers administratifs d'une seule page : factures et garanties. Ouvrir, photographier, envoyer. Tout ce que l'app doit faire, et ce qu'elle ne fait pas, est dans [`docs/CAHIER-DES-CHARGES.md`](docs/CAHIER-DES-CHARGES.md), **qui fait foi** ; les maquettes validées sont dans `docs/maquettes/`.

## Règles à ne jamais enfreindre

1. **Internet : seulement le Nextcloud du propriétaire**, décidé par lui le 01/01/2027, à ajouter avec la connexion. Le dire dans `FICHE` (`Ecrans.kt`) et dans le README. Un essai vérifie que « À propos » dit vrai. Toute autre connexion se demande d'abord.
2. **Dépôt public** : aucun secret, aucune donnée personnelle. Données fictives dans les essais, les tickets et les captures.
3. **Ne jamais perdre un papier** : un scan reste sur le téléphone tant que le serveur n'a pas confirmé l'avoir reçu. Ne jamais écraser ni supprimer un fichier du Nextcloud.
4. Une photo, son texte et le nom d'un fichier ne vont jamais dans les journaux.

## Fabrication

GitHub Actions, avec la fabrication commune du kit (`.github/workflows/fabrication.yml`) : un APK d'essai par demande de fusion, un APK signé `Scanface.apk` à chaque fusion. Tout changement visible a sa ligne dans `CHANGELOG.md`, en français et en anglais.
