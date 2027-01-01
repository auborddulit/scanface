# Suivi de Scanface

À lire en premier à chaque nouvelle session, et à tenir à jour.

## Où on en est

- [x] L'app de départ, faite avec la commande « nouvelle app » du kit : accueil vide, réglages, « À propos ».
- [ ] **Icône** : le dessin de `branding/arcticons/scanface.svg` est provisoire (une pousse). Le remplacer par celui de l'app, puis refaire l'icône (`BRANCHER-LE-KIT.md` du kit, § 10).
- [ ] **Clé de signature** : le propriétaire en crée une, propre à cette app, et en garde une copie. Deux secrets dans GitHub (*Settings → Secrets and variables → Actions*) : `KEYSTORE_BASE64` et `KEYSTORE_PASSWORD`. Sans eux, rien n'est publié.
- [ ] **Empreinte de la clé** : après la première publication, la noter dans `fabrication.yml`.
- [ ] **Couleur de l'icône** (#3D7EFF) : fusionner son ajout dans le kit.
- [ ] **Pack Mister Trait** : ajouter l'app dans son `sources.json`, une fois le vrai dessin fait.
- [ ] **Étape 1** : connexion Nextcloud, import et partage d'un PDF, envoi au bon endroit.
- [ ] Étape 2 : photo et recadrage.
- [ ] Étape 3 : lecture du titre et de la date, texte dans le PDF.
- [ ] Étape 4 : garanties, tâche de rappel, accueil complet.

## Décisions

- 01/01/2027 : le propriétaire a validé les maquettes et le cahier des charges (`docs/`). Le nom vient de la conversation avec lui.

## Questions en attente

- **La signature** (« Dis bonjour à mon petit scan ! ») et **la couleur de l'icône** (#3D7EFF, bleu) ont été proposées par Claude : à confirmer avant la première publication.
- **L'icône** : reprendre le dessin des maquettes (un cadre de scan avec un visage) ? À montrer d'abord.
