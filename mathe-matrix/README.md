# Mathe-Matrix (Android)

Ein **2048**-Spiel auf dem 4×4-Feld: Kacheln verschieben, gleiche Zahlen verschmelzen, die 2048 erreichen.
Optik und Ablauf sind dem Spiel „Math Matrix“ nachempfunden; Code, Grafik und Töne sind neu erstellt.
Ohne Werbung, ohne Berechtigungen, ohne Internet.

## Spielregeln

- **Wischen** (links, rechts, oben, unten) schiebt alle Kacheln in diese Richtung.
- **Gleiche Zahlen** verschmelzen zu ihrer Summe. Eine Kachel verschmilzt pro Zug nur einmal.
- Nach jedem Zug kommt eine neue Kachel dazu (90 % eine 2, 10 % eine 4).
- **Punkte:** der Wert jeder neu verschmolzenen Kachel.
- Bei **2048** kommt eine Meldung, danach kann man weiterspielen.
- **Ende**, wenn das Feld voll ist und sich keine Nachbarn mehr verschmelzen lassen.

## Bedienung

| Knopf | Funktion |
|---|---|
| **X** | zurück zum Start (der Spielstand bleibt erhalten) |
| **?** | Anleitung (erscheint beim ersten Start von selbst) |
| **Lautsprecher** | Ton an/aus |
| **Weiterspielen / Neues Spiel** | auf dem Startbildschirm, sobald es einen Spielstand gibt |

Spielstand, Rekord und Ton-Einstellung werden gespeichert.

## Aufbau

| Datei | Inhalt |
|---|---|
| `Game.kt` | Spielregeln, ohne Android-Abhängigkeiten |
| `GameView.kt` | Bildschirme, Bedienung, Animation |
| `Painter.kt` | Zeichnen mit Canvas (keine Bilddateien) |
| `SoundFx.kt` | Töne, im Code erzeugt (keine Audiodateien) |

## Bauen

```bash
./gradlew assembleRelease     # -> app/build/outputs/apk/release/app-release.apk
```

Der Release-Build ist mit dem Debug-Schlüssel signiert, damit er sich direkt installieren lässt
(„Installation aus unbekannten Quellen“ erlauben). Bei jedem Push führt der GitHub-Workflow
*Mathe-Matrix APK* die Tests aus, baut die APK und hängt sie als Artefakt an.

## Testen

```bash
./gradlew testReleaseUnitTest
```

`GameTest` prüft die Regeln, `GameViewTest` bedient die App per Touch (Robolectric) und legt
Screenshots nach `app/build/shots/`.
