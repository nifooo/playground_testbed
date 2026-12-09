# Einhorn-Rechnen (Android)

Kleine Rechen-App für Kinder: **[Feld 1] + [Feld 2] = [Feld 3]** auf drei grünen Wiesen.

- **Feld 1** zeigt lila Einhörner (Würfelbild, 1–5).
- **Feld 2** ist leer. Darunter steht ein **Haus** mit einem grünen Einhorn –
  das Kind zieht so viele grüne Einhörner heraus, wie fehlen. Zurück ins Haus ziehen nimmt eins weg.
- **Feld 3** zeigt die Summe als blasse Platzhalter (Zehnerfeld: erst lila, dann grün).
- **▶ Play** unter Feld 3: alle Einhörner hüpfen auf ihre Plätze in Feld 3.
  - Richtig → Sterne, die Einhörner hüpfen, der Knopf wird zum **→** (nächste Aufgabe).
  - Zu wenig → die leeren Plätze pulsieren; zu viele → die überzähligen wackeln.
    Danach laufen alle zurück und das Kind kann korrigieren.

**Sounds** (alle im Code erzeugt, `SoundFx.kt`): „Plopp“ beim Herausziehen und Absetzen,
ein Zischen zurück ins Haus, beim Abspielen klingt **jedes Einhorn, das in Feld 3 landet, einen
Ton höher** (Tonleiter – hilft beim Mitzählen), eine kleine Fanfare bei richtig und ein freundliches
„Oh-oh“ bei falsch. Der **Lautsprecher-Knopf oben links** schaltet den Ton aus.

Knöpfe unten links:

| Knopf | Funktion |
|---|---|
| **123** | Zahlen über den Feldern an/aus (Anzahl je Feld; Feld 2 zählt live mit) |
| **≤10 / ≤5** | Zahlenraum umschalten |
| **Symbol** | Symbol wechseln: Einhorn → Apfel → Stern → Fee → Marienkäfer → Blume |
| **↻** | neue Aufgabe |

Jedes Symbol hat zwei Farben – eine für Feld 1, eine für Feld 2 und das Haus:

| Symbol | Feld 1 | Feld 2 / Haus |
|---|---|---|
| Einhorn | lila | grün |
| Apfel | rot | grün |
| Stern | gelb | blau |
| Fee | rosa Kleid | blaues Kleid |
| Marienkäfer | rot | gelb |
| Blume | rosa | blau |

Einstellungen werden gespeichert. Die App braucht keine Berechtigungen und keine Bilddateien –
alles wird mit Canvas gezeichnet (`Painter.kt`), die Spiellogik steckt in `GameView.kt`.

## Bauen

```bash
./gradlew assembleRelease     # -> app/build/outputs/apk/release/app-release.apk
```

Der Release-Build ist mit dem Debug-Schlüssel signiert, damit er sich direkt installieren lässt
(„Installation aus unbekannten Quellen“ erlauben). Bei jedem Push baut außerdem der
GitHub-Workflow *Einhorn-Rechnen APK* die APK und hängt sie als Artefakt an.

Optional rendert `ScreenshotTest` (Robolectric) Screenshots nach `app/build/shots/`:

```bash
./gradlew testReleaseUnitTest
```
