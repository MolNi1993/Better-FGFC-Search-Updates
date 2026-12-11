<p align="center">
  <img src="docs/icon.png" width="112" alt="Better FGFC app icon">
</p>

<h1 align="center">Better FGFC: Search &amp; Updates</h1>

<p align="center">
  <b>Watches the job board of Luxembourg’s municipalities on fgfc.lu and shows what is new, changed or gone.</b><br>
  Offline database · Change tracking · Background scans · 11 languages
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0.0" src="https://img.shields.io/badge/Version-3.0.0-success"></a>
  <img alt="Internet: job sites only" src="https://img.shields.io/badge/Internet-job%20sites%20only-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

An unofficial Android app for the job offers that Luxembourg’s municipalities and intermunicipal syndicates publish on [fgfc.lu/fr-lu/jobs](https://www.fgfc.lu/fr-lu/jobs/). It reads the board, stores every offer on your phone and compares each scan with the last fully successful one – so you immediately see which offers are **new**, **changed**, **back again** or **gone**.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 8.0 or later.

<p align="center">
  <img src="docs/screenshots/en/1_home.png" width="200" alt="Home screen">
  <img src="docs/screenshots/en/2_offers.png" width="200" alt="Offer list">
  <img src="docs/screenshots/en/3_detail.png" width="200" alt="Offer details">
  <img src="docs/screenshots/en/4_settings.png" width="200" alt="Settings">
</p>

## Features

- **Scan on demand or in the background** (every 1, 3, 6, 12 or 24 h) with a notification for new offers.
- **Progress display** with percentage, elapsed time and estimated remaining time – in the app and in the notification.
- **Tabs** New · Changed · Reappeared · Removed · All current, with local full-text search, filters (region, deadline, career/salary group, full/part time, status, contract, sector, employer, service) and six sort orders. Opened offers are marked “seen” and move to the end of the list.
- **Job ad texts** from the employer pages (e.g. Skeeled, municipal websites) are loaded for new and changed offers and stay searchable offline.
- **Export** of the current list as TXT or PDF, compact or with full details.
- **Safe comparison:** a failed or implausible scan never changes your data.
- **Debug log** as a .txt file: always during the first 24 hours after installation, afterwards only during the first minute after each start – or switched on instantly, with a period of your choice up to permanently.
- **Reset inputs** and **reset settings** with one tap, plus an **Exit** button.
- **11 languages:** English, German, Mandarin Chinese, Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian, Urdu. On first start the app opens in English and asks for your language.

## Privacy

No account, no tracking, no ads, no cloud. The app only contacts fgfc.lu and the employer pages linked there. All offers, scan histories, logs and settings stay on your device. The app is not affiliated with the Fédération Générale de la Fonction Communale or the municipalities advertising the posts and uses no FGFC logos.

## Building from source

Requirements: JDK 17+ and the Android SDK (platform 36, build tools 36.0.0). The Gradle wrapper is included.

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew testGithubDebugUnitTest
./gradlew assembleGithubRelease
```

To sign a release build, create `signing/github.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`; without it the release APK is built unsigned. The `signing/` folder is excluded from Git.

Interface texts live in `i18n/*.txt` (one line per text). After editing, run `python3 i18n/gen_strings.py i18n app/src/main/res`; the script checks that every language has all texts and the same placeholders.

## License

Licensed under the [Apache License 2.0](LICENSE).
