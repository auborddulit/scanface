<img src="docs/icon.svg" alt="" width="96" align="right">

# Scanface

Un papier, une photo, et il est rangé dans ton Nextcloud.

*Dis bonjour à mon petit scan !*

## Ce qu'elle fait

- Range un PDF dans ton Nextcloud : choisis-le dans l'app, ou partage-le vers Scanface depuis tes mails, FairScan ou une autre app.
- Tu tapes le titre et la date ; il arrive dans `Factures/2027-01/Facture EDF 2027-01-12.pdf`. Les dossiers du mois se créent tout seuls ; tu peux t'en passer, ou changer la forme de leur nom.
- N'écrase jamais un fichier : si le nom est déjà pris, le nouveau prend un numéro.
- Sans réseau, le PDF attend sur le téléphone, puis part tout seul. Une fois arrivé, aucune copie ne reste sur le téléphone.

La photo d'un papier et la lecture du titre et de la date viendront ensuite.

Il te faut un serveur [Nextcloud](https://nextcloud.com/), en `https://`.

## Installer

Sur le téléphone (Android 10 ou plus récent), ouvre la [dernière version](https://github.com/auborddulit/scanface/releases/latest) et touche `Scanface.apk`.

## Vie privée

L'app se connecte à **ton Nextcloud, et à rien d'autre** : pour te connecter, voir tes dossiers et y ranger tes papiers. Elle n'y supprime et n'y remplace jamais rien. Ton mot de passe reste sur la page de ton serveur : l'app reçoit un mot de passe d'application, gardé chiffré par le téléphone. Pas de pistage, pas de publicité, aucun service Google.

## Licence

GPL-3.0 ou ultérieure ([`LICENSE`](LICENSE)). Le dessin de l'icône (`branding/arcticons/`) est sous CC BY-SA 4.0. L'app utilise le [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (MIT) et la police Outfit (SIL OFL 1.1), ainsi qu'OkHttp et WorkManager (Apache 2.0).

---

## English

One paper, one photo, and it's filed in your Nextcloud.

*Say hello to my little scan!*

Import a PDF, or share one from another app; type its title and date; it lands in `Invoices/2027-01/Electricity bill 2027-01-12.pdf` on your Nextcloud. Nothing is ever overwritten. Without a network, it waits on the phone and leaves on its own. Taking a photo of the paper comes next.

Install: open the [latest release](https://github.com/auborddulit/scanface/releases/latest) on your phone (Android 10 or later) and tap `Scanface.apk`.

Privacy: the app talks to your own Nextcloud server and to nothing else. No tracking, no ads, no Google services.

License: GPL-3.0 or later. Icon drawing: CC BY-SA 4.0.
