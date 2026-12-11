<p align="center">
  <img src="docs/icon.png" width="112" alt="App-Symbol von Better FGFC">
</p>

<h1 align="center">Better FGFC: Search &amp; Updates</h1>

<p align="center">
  <b>Beobachtet die Stellenbörse der luxemburgischen Gemeinden auf fgfc.lu und zeigt, was neu, geändert oder verschwunden ist.</b><br>
  Offline-Datenbank · Änderungsverfolgung · Hintergrundscans · 11 Sprachen
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0.0" src="https://img.shields.io/badge/Version-3.0.0-success"></a>
  <img alt="Internet: job sites only" src="https://img.shields.io/badge/Internet-job%20sites%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Eine inoffizielle Android-App für die Stellenangebote, die Luxemburgs Gemeinden und Gemeindesyndikate auf [fgfc.lu/fr-lu/jobs](https://www.fgfc.lu/fr-lu/jobs/) veröffentlichen. Sie liest die Stellenbörse, speichert jedes Angebot auf dem Handy und vergleicht jeden Scan mit dem letzten vollständig erfolgreichen – so siehst du sofort, welche Stellen **neu**, **geändert**, **wieder erschienen** oder **verschwunden** sind.

**Download:** Die APK liegt auf der [Releases-Seite](../../releases/latest). Benötigt Android 8.0 oder neuer.

<p align="center">
  <img src="docs/screenshots/de/1_home.png" width="200" alt="Startseite">
  <img src="docs/screenshots/de/2_offers.png" width="200" alt="Stellenliste">
  <img src="docs/screenshots/de/3_detail.png" width="200" alt="Stellendetails">
  <img src="docs/screenshots/de/4_settings.png" width="200" alt="Einstellungen">
</p>

## Funktionen

- **Scan auf Knopfdruck oder im Hintergrund** (alle 1, 3, 6, 12 oder 24 h) mit Benachrichtigung bei neuen Stellen.
- **Fortschrittsanzeige** mit Prozent, vergangener Zeit und geschätzter Restzeit – in der App und in der Benachrichtigung.
- **Reiter** Neu · Geändert · Wieder erschienen · Verschwunden · Alle aktuellen, mit lokaler Volltextsuche, Filtern (Region, Frist, Laufbahn-/Gehaltsgruppe, Voll-/Teilzeit, Statut, Vertrag, Sektor, Arbeitgeber, Service) und sechs Sortierungen. Geöffnete Stellen werden als „gesehen“ markiert und rücken ans Listenende.
- **Ausschreibungstexte** der Arbeitgeberseiten (z. B. Skeeled, Gemeinde-Websites) werden für neue und geänderte Stellen geladen und bleiben offline durchsuchbar.
- **Export** der angezeigten Liste als TXT oder PDF, kompakt oder mit allen Details.
- **Sicherer Vergleich:** Ein fehlgeschlagener oder unplausibler Scan verändert nie deine Daten.
- **Debug-Protokoll** als .txt-Datei: in den ersten 24 Stunden nach der Installation immer, danach nur in der ersten Minute nach jedem Start – oder sofort eingeschaltet, für einen frei wählbaren Zeitraum bis dauerhaft.
- **Eingaben zurücksetzen** und **Einstellungen zurücksetzen** mit einem Tipp, dazu ein **Beenden**-Knopf.
- **11 Sprachen:** Englisch, Deutsch, Mandarin, Hindi, Spanisch, Französisch, Arabisch, Bengali, Portugiesisch, Russisch, Urdu. Beim ersten Start öffnet sich die App auf Englisch und fragt nach deiner Sprache.

## Datenschutz

Kein Konto, kein Tracking, keine Werbung, keine Cloud. Die App kontaktiert nur fgfc.lu und die dort verlinkten Arbeitgeberseiten. Alle Stellen, Scan-Verläufe, Protokolle und Einstellungen bleiben auf deinem Gerät. Die App ist nicht mit der Fédération Générale de la Fonction Communale oder den ausschreibenden Gemeinden verbunden und verwendet keine FGFC-Logos.

## Aus dem Quellcode bauen

Voraussetzungen: JDK 17+ und das Android SDK (Plattform 36, Build-Tools 36.0.0). Der Gradle-Wrapper liegt bei.

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew testGithubDebugUnitTest
./gradlew assembleGithubRelease
```

Zum Signieren einer Release-Version `signing/github.properties` mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword` anlegen; ohne diese Datei entsteht eine unsignierte Release-APK. Der Ordner `signing/` ist von Git ausgeschlossen.

Die Oberflächentexte stehen in `i18n/*.txt` (eine Zeile pro Text). Nach Änderungen `python3 i18n/gen_strings.py i18n app/src/main/res` ausführen; das Skript prüft, dass jede Sprache alle Texte und dieselben Platzhalter hat.

## Lizenz

Lizenziert unter der [Apache License 2.0](LICENSE).
