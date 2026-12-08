# Paperless Viewer (Android)

Eine schlanke Android-App, um Dokumente aus einem eigenen
[paperless-ngx](https://docs.paperless-ngx.com/)-Server zu durchsuchen und anzusehen.

## Funktionen

- **Anmeldung** mit Benutzername/Passwort oder direkt mit einem API-Token.
  Gespeichert wird nur der Token, nie das Passwort.
- **Dokumentliste** mit Vorschaubildern, Datum, Korrespondent, Dokumenttyp und farbigen Tags;
  lädt beim Scrollen automatisch nach, Aktualisieren durch Herunterziehen.
- **Volltextsuche** (die Paperless-Suche, also auch im OCR-Text).
- **Filter** nach Korrespondent, Dokumenttyp und Tag.
- **Dokumentansicht**: PDFs werden direkt in der App gerendert (alle Seiten, Zoom per
  Zwei-Finger-Geste oder Doppeltipp, Seitenanzeige); Bilder ebenso mit Zoom.
- **Details**: Metadaten, Notizen und der erkannte Text (markier- und kopierbar).
- **Öffnen mit …** einer anderen App, **Teilen** und **Im Browser öffnen**.
- Helles/dunkles Design, auf Android 12+ in den Farben des Hintergrundbilds.

Voraussetzung: Android 8.0 (API 26) oder neuer, paperless-ngx mit aktivierter REST-API
(Standard).

## APK bekommen

Jeder Push, der `paperless-android/` ändert, baut die App per GitHub Actions
(Workflow *Paperless Android APK*). Die fertige APK liegt als Artefakt
`paperless-viewer-apk` am jeweiligen Workflow-Lauf (Tab **Actions** im Repository).
Die ZIP-Datei entpacken, die `.apk` aufs Handy bringen und installieren
(„Installation aus unbekannten Quellen“ für den Dateimanager bzw. Browser erlauben).

Lokal bauen (Android Studio oder Android-SDK nötig):

```bash
cd paperless-android
./gradlew assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```

Der Release-Build ist mit dem Debug-Schlüssel signiert, damit er ohne weitere
Einrichtung installierbar ist.

## Server-Adresse

- Einfach die Adresse eingeben, unter der Paperless im Browser läuft, z. B.
  `https://paperless.example.de` oder `http://192.168.1.10:8000`.
  Ohne `http(s)://` wird `https://` angenommen; ein angehängtes `/api` wird ignoriert.
- Unverschlüsseltes `http://` ist erlaubt (typisch im Heimnetz).
- Selbstsignierte Zertifikate funktionieren, wenn das CA-Zertifikat in Android unter
  *Einstellungen → Sicherheit → Verschlüsselung & Anmeldedaten → Zertifikat installieren*
  hinzugefügt wurde.

## Aufbau

| Datei | Inhalt |
| --- | --- |
| `data/PaperlessApi.kt` | REST-Client (OkHttp): Login, Dokumente, Suche, Filter, Downloads |
| `data/Models.kt` | Datenklassen der API-Antworten |
| `data/Session.kt` | Speichert Server-Adresse und Token |
| `ui/LoginScreen.kt` | Anmeldung |
| `ui/DocumentListScreen.kt` | Liste, Suche, Filter |
| `ui/DocumentScreen.kt` | Dokument- und Detailansicht, Öffnen/Teilen |
| `ui/PdfViewer.kt` | PDF-Darstellung mit Androids `PdfRenderer` |
| `ui/Zoom.kt` | Pinch- und Doppeltipp-Zoom |

Genutzte API-Endpunkte: `/api/token/`, `/api/documents/`, `/api/documents/{id}/`,
`/api/documents/{id}/thumb/`, `/api/documents/{id}/preview/`, `/api/correspondents/`,
`/api/document_types/`, `/api/tags/`.
