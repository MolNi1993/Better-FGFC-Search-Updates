<p align="center">
  <img src="docs/icon.png" width="112" alt="Icône de l’application Better FGFC">
</p>

<h1 align="center">Better FGFC: Search &amp; Updates</h1>

<p align="center">
  <b>Surveille la bourse d’emplois des communes luxembourgeoises sur fgfc.lu et montre ce qui est nouveau, modifié ou disparu.</b><br>
  Base de données hors ligne · Suivi des changements · Scans en arrière-plan · 11 langues
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0.0" src="https://img.shields.io/badge/Version-3.0.0-success"></a>
  <img alt="Internet: job sites only" src="https://img.shields.io/badge/Internet-job%20sites%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Une application Android non officielle pour les offres d’emploi que les communes et syndicats intercommunaux luxembourgeois publient sur [fgfc.lu/fr-lu/jobs](https://www.fgfc.lu/fr-lu/jobs/). Elle lit la bourse d’emplois, enregistre chaque offre sur votre téléphone et compare chaque scan avec le dernier scan entièrement réussi – vous voyez ainsi immédiatement quelles offres sont **nouvelles**, **modifiées**, **réapparues** ou **disparues**.

**Téléchargement :** l’APK se trouve sur la [page des versions](../../releases/latest). Android 8.0 ou plus récent requis.

<p align="center">
  <img src="docs/screenshots/fr/1_home.png" width="200" alt="Écran d’accueil">
  <img src="docs/screenshots/fr/2_offers.png" width="200" alt="Liste des offres">
  <img src="docs/screenshots/fr/3_detail.png" width="200" alt="Détail d’une offre">
  <img src="docs/screenshots/fr/4_settings.png" width="200" alt="Paramètres">
</p>

## Fonctionnalités

- **Scan à la demande ou en arrière-plan** (toutes les 1, 3, 6, 12 ou 24 h) avec notification des nouvelles offres.
- **Affichage de la progression** en pourcentage, avec temps écoulé et temps restant estimé – dans l’application et dans la notification.
- **Onglets** Nouvelles · Modifiées · Réapparues · Disparues · Toutes les actuelles, avec recherche locale en texte intégral, filtres (région, délai, carrière/groupe de traitement, temps plein/partiel, statut, contrat, secteur, employeur, service) et six tris. Les offres ouvertes sont marquées « vues » et passent en fin de liste.
- **Textes des offres** des pages des employeurs (p. ex. Skeeled, sites communaux) chargés pour les offres nouvelles et modifiées, consultables hors ligne.
- **Export** de la liste affichée en TXT ou PDF, compact ou avec tous les détails.
- **Comparaison sûre :** un scan échoué ou invraisemblable ne modifie jamais vos données.
- **Journal de débogage** en fichier .txt : toujours pendant les 24 premières heures après l’installation, ensuite seulement pendant la première minute après chaque démarrage – ou activé immédiatement, pour une durée au choix jusqu’à permanente.
- **Réinitialiser les saisies** et **réinitialiser les paramètres** d’un geste, plus un bouton **Quitter**.
- **11 langues :** anglais, allemand, chinois mandarin, hindi, espagnol, français, arabe, bengali, portugais, russe, ourdou. Au premier démarrage, l’application s’ouvre en anglais et demande votre langue.

## Confidentialité

Pas de compte, pas de suivi, pas de publicité, pas de cloud. L’application contacte uniquement fgfc.lu et les pages des employeurs qui y sont liées. Toutes les offres, historiques, journaux et paramètres restent sur votre appareil. L’application n’est pas liée à la Fédération Générale de la Fonction Communale ni aux communes qui publient les offres et n’utilise aucun logo de la FGFC.

## Compiler depuis les sources

Prérequis : JDK 17+ et le SDK Android (plateforme 36, build tools 36.0.0). Le wrapper Gradle est inclus.

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew testGithubDebugUnitTest
./gradlew assembleGithubRelease
```

Pour signer une version release, créez `signing/github.properties` avec `storeFile`, `storePassword`, `keyAlias` et `keyPassword` ; sans ce fichier, l’APK release n’est pas signé. Le dossier `signing/` est exclu de Git.

Les textes de l’interface se trouvent dans `i18n/*.txt` (une ligne par texte). Après modification, lancez `python3 i18n/gen_strings.py i18n app/src/main/res` ; le script vérifie que chaque langue contient tous les textes et les mêmes paramètres.

## Licence

Distribué sous [licence Apache 2.0](LICENSE).
