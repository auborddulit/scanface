# page

Cherche la page dans une photo, la redresse, la nettoie et en fait un PDF.

- `org/fairscan/` : repris de [FairScan](https://github.com/pynicolas/FairScan) 2.5.0 (GPL-3.0 ou ultérieure, © The FairScan authors), dossier `imageprocessing`, sans `Ocr.kt`. `QuadStabilizer.kt` vient de son app. Les en-têtes sont gardés et le code n'est pas modifié : pour le mettre à jour, le recopier.
- `io/github/auborddulit/scanface/page/` : ce que Scanface ajoute.
- Le modèle `app/src/main/assets/fairscan-segmentation-model.tflite` est la version 1.2.0 de [fairscan-segmentation-model](https://github.com/pynicolas/fairscan-segmentation-model) (GPL-3.0). Empreinte SHA-256 : `96e14d7e610dd0c27b768b228fbc553b4ec119ebe68f3a3594029a25400691d2`.
