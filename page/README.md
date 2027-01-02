# page

Cherche la page dans une photo, la redresse, la nettoie et en fait un PDF.

- `org/fairscan/` : repris de [FairScan](https://github.com/pynicolas/FairScan) 2.5.0 (GPL-3.0 ou ultérieure, © The FairScan authors), dossier `imageprocessing`, sans `Ocr.kt`. `QuadStabilizer.kt` vient de son app. Les en-têtes sont gardés et le code n'est pas modifié : pour le mettre à jour, le recopier.
- `io/github/auborddulit/scanface/page/` : ce que Scanface ajoute, dont `Blanchir.kt`, qui remplace le nettoyage des pages en couleurs de FairScan.
- Le modèle `app/src/main/assets/fairscan-segmentation-model.tflite` est la version 1.2.0 de [fairscan-segmentation-model](https://github.com/pynicolas/fairscan-segmentation-model) (GPL-3.0). Empreinte SHA-256 : `96e14d7e610dd0c27b768b228fbc553b4ec119ebe68f3a3594029a25400691d2`.
- La police vide `TesseractGlyphLessFont.ttf` et la façon d'écrire le texte invisible (`PdfUnePage.kt`) viennent de [Tesseract](https://github.com/tesseract-ocr/tesseract) (Apache 2.0, `pdfrenderer.cpp`), par FairScan (`AndroidPdfWriter.kt`).
- Les langues `app/src/main/assets/tessdata/*.traineddata` viennent de [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) (Apache 2.0). Empreintes SHA-256 : `fra` `ced037562e8c80c13122dece28dd477d399af80911a28791a66a63ac1e3445ca`, `eng` `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2`.
