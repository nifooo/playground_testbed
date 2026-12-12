# Rezepte (Android)

Rezepte aus dem Netz holen, mit Bild speichern und übersichtlich zum Kochen anzeigen.

## So funktioniert's

1. **„Rezept holen“** antippen und die Adresse (URL) einer Rezeptseite einfügen –
   oder im Browser auf **Teilen → Rezepte** tippen, dann startet der Import sofort.
2. Die App lädt die Seite und zeigt **alle gefundenen Bilder**. Du tippst das an, das ins
   Rezept soll (oder wählst **Eigenes Foto** aus der Galerie bzw. **Ohne Bild**).
3. Das Rezept wird gespeichert und so angezeigt:
   - **Bild**
   - **Zutaten** (mit Gruppen wie „Für den Teig“, falls die Seite welche hat) – antippen hakt ab
   - **Zubereitung** als durchnummerierte Stichpunkte. Steht auf der Seite alles in einem
     langen Absatz, wird er in einzelne Sätze/Schritte zerlegt.
   - **Gut zu wissen**: Tipps, Notizen, Hinweise zu Aufbewahrung, Varianten usw. – sofern
     die Originalseite welche hat
   - Link zur **Quelle**

**PDF-Export:** Im Rezept oben auf **⋮** tippen:
- **Als PDF teilen** – direkt per WhatsApp, Mail, Google Drive …
- **Als PDF speichern …** – Ordner wählen (z. B. Downloads)

Das PDF (A4) hat denselben Aufbau wie die Anzeige: Bild, Titel, Eckdaten, Zutaten, nummerierte
Zubereitung, „Gut zu wissen“ und Quelle, mit Seitenzahlen. Lange Rezepte laufen sauber über
mehrere Seiten (`data/PdfWriter.kt`, nutzt Androids eingebautes `PdfDocument`).



## Labels

Eigene Labels für Rezepte, z. B. „Vegetarisch“, „Schnell“, „Für Gäste“:
- **Vergeben:** im Rezept unter dem Titel auf „🏷 Label vergeben“ bzw. ein Label tippen, oder
  **⋮ → Labels …** – vorhandene ankreuzen oder ein neues anlegen.
- **Filtern:** In der Rezeptliste stehen alle Labels als Chips. Angetippte Labels blenden alle
  Rezepte ohne diese Labels aus (bei mehreren: Rezepte mit *allen* gewählten Labels).
  „Alle zeigen“ hebt den Filter auf.
- **Sortieren:** „Nach Label“ gruppiert die Liste nach Labels („Ohne Label“ zuletzt).
- **Verwalten:** Rezeptliste **⋮ → Labels verwalten …** – umbenennen oder löschen.
- Labels sind Teil der Daten-Sicherung.

## Seiten, die den Abruf blockieren

Manche Seiten (z. B. rewe.de) sperren den direkten Abruf (Fehler 403). Dann bietet die App
**„Im Browser öffnen“** an: Die Seite lädt in einem eingebauten Browserfenster wie in einem normalen
Browser; **„Rezept übernehmen“** holt das Rezept aus der
angezeigten Seite – auch ohne den Cookie-Hinweis zu bestätigen (`ui/BrowserScreen.kt`). Das hilft auch bei Seiten, die ihr Rezept erst per
JavaScript nachladen.

## Wochenplan

Reiter **Wochenplan**: Montag bis Sonntag, pro Tag beliebig viele Gerichte. Hinzufügen über das
**+** am Tag oder im Rezept über **⋮ → Zum Wochenplan …** (Tage ankreuzen). Ein Tipp auf den Namen
öffnet das Rezept, **×** nimmt es wieder heraus. Der heutige Tag ist hervorgehoben.
**⋮ → Als PDF teilen / speichern** exportiert den Plan.

## Einkaufsliste

- Aus dem **Wochenplan** (Einkaufswagen-Symbol): alle Zutaten aller geplanten Gerichte. Ist schon
  etwas auf der Liste, fragt die App: ersetzen oder ergänzen. Ein Gericht, das mehrfach in der
  Woche vorkommt, wird mit „(2×)“ markiert.
- Aus einem **Rezept**: **⋮ → Auf die Einkaufsliste**.

Die Liste ist grob nach **Obst & Gemüse · Fleisch & Fisch · Milchprodukte & Eier · Sonstiges**
sortiert (Stichwortliste, `parse/ShoppingCategorizer.kt`), innerhalb alphabetisch nach Zutat.
Die Mengenangaben bleiben wie im Rezept, dahinter steht klein das Gericht. Antippen hakt ab,
langes Drücken ändert die Kategorie oder löscht den Eintrag. Export als PDF mit Kästchen zum
Abhaken über **⋮**.

Weitere Funktionen: Sortieren (Neueste, Älteste, A–Z, Z–A – wird gemerkt), Suche (Name oder Zutat), Bild nachträglich ändern, ganzes Rezept als Text
teilen, Rezept löschen. Beim Ansehen eines Rezepts bleibt der Bildschirm an.

## In Bring! öffnen (Rezept-Import)

Über den offiziellen Rezept-Import von Bring!: Die Bring!-App öffnet sich mit dem Rezept, liest
die Zutaten selbst von der Original-Rezeptseite, und du übernimmst sie auf deine Bring!-Liste.
- Im Rezept: **⋮ → In Bring! öffnen**
- Im Wochenplan: **⋮ → In Bring! öffnen …** – ein Knopf pro geplantem Gericht (Bring! importiert
  ein Rezept pro Aufruf), gesendete bekommen ein Häkchen.

Bring! braucht das Rezept auf der Webseite im Standardformat (schema.org). Hat eine Seite das
nicht, zeigt die App vorher einen Hinweis mit „Trotzdem versuchen“ oder „Auf App-Einkaufsliste“
(eine Zutatenliste als geteilten Text nimmt Bring! nicht an).
Druckansichten (`…/wprm_print/…`) werden beim Import und beim Senden durch den Original-Artikel
ersetzt, soweit er sich finden lässt.

Die Portionen werden aus dem Rezept übernommen (sonst 4). Die Aufteilung und Kategorien der
App-eigenen Einkaufsliste kommen dabei nicht mit – Bring! sortiert selbst (`data/Bring.kt`).


### Einkaufsliste an Bring! senden (mit Bring!-Login)

In der Einkaufsliste: **⋮ → An Bring! senden**. Alle offenen Einträge landen direkt auf deiner
Bring!-Liste – als Artikelname mit der Menge als Beschreibung (z. B. „Möhren“ / „150 g“); gleiche
Zutaten werden zusammengefasst. Funktioniert auch für Rezepte von Seiten ohne Standardformat.

- Beim ersten Mal fragt die App nach E-Mail und Passwort deines Bring!-Kontos und – bei mehreren
  Listen – nach der Zielliste. Das Login wird **nur auf dem Handy** verschlüsselt gespeichert
  (Schlüssel im Android-Keystore) und ist nicht Teil der Daten-Sicherung.
- Abmelden: **⋮ → Von Bring! abmelden** in der Einkaufsliste.
- Achtung: Das nutzt die **inoffizielle** Bring!-Schnittstelle (wie Home Assistant / Mealie).
  Bring! kann sie jederzeit ändern (`data/BringClient.kt`, `data/BringCredentials.kt`).

## Daten sichern & wiederherstellen

Reiter **Rezepte → ⋮ → Daten exportieren …** speichert alles als eine ZIP-Datei (z. B. in
Downloads oder Google Drive): alle Rezepte **mit ihren Bildern**, den Wochenplan und die
Einkaufsliste. **⋮ → Daten importieren …** liest so eine Datei wieder ein. Die App fragt dann:
- **Ersetzen**: der Stand aus der Sicherung wird übernommen
- **Ergänzen**: nur neue Rezepte kommen dazu (gleiche Rezept-URL wird übersprungen), der
  Wochenplan wird zusammengeführt, die Einkaufsliste ergänzt

Ist die App leer (z. B. nach einer Neuinstallation), gibt es direkt einen Knopf
„Sicherung importieren“.

## Updates ohne Datenverlust (fester Signierschlüssel)

Android installiert eine neue Version nur über die alte, wenn beide mit **demselben Schlüssel**
signiert sind. Ohne festen Schlüssel erzeugt GitHub bei jedem Build einen neuen – dann muss die
alte App erst deinstalliert werden (vorher exportieren!).

Einmalig einrichten: im Repository unter **Settings → Secrets and variables → Actions →
New repository secret** zwei Secrets anlegen:
- `REZEPTE_KEYSTORE_B64` – der Schlüssel (Keystore) als Base64-Text
- `REZEPTE_KEYSTORE_PASSWORD` – das Passwort dazu

Danach signiert der Workflow jede APK mit diesem Schlüssel. Den Schlüssel nicht ins Repository
legen (es ist öffentlich).

## Wie das Rezept erkannt wird (`parse/RecipeParser.kt`)

1. **schema.org-Recipe als JSON-LD** – haben fast alle großen Rezeptseiten (Chefkoch, Lecker,
   Food-Blogs mit WP Recipe Maker / Tasty Recipes …). Liefert Titel, Zutaten, Schritte
   (inkl. Abschnitte und `HowToTip`-Tipps), Portionen und Zeiten.
2. **Microdata** (`itemprop="recipeIngredient"` …) als Ersatz.
3. **Heuristik** über Überschriften wie „Zutaten“, „Zubereitung“, „Tipp“, „Notizen“,
   „Aufbewahrung“ – Navigation, Kommentare und Seitenleisten werden ignoriert.

Bilder kommen aus dem Rezept selbst (auch Schrittbilder), `og:image` und den Bildern im
Artikel; Logos, Icons und Mini-Bilder werden herausgefiltert. Das gewählte Bild wird lokal
gespeichert, damit es auch offline angezeigt wird. Alle Rezepte liegen als JSON im App-Speicher.

Manche Seiten sperren automatische Abrufe – dann zeigt die App eine Fehlermeldung.

## Bauen

```bash
./gradlew testReleaseUnitTest assembleRelease   # -> app/build/outputs/apk/release/app-release.apk
```

Der Release-Build ist mit dem Debug-Schlüssel signiert, damit er sich direkt installieren lässt
(„Installation aus unbekannten Quellen“ erlauben). Bei jedem Push baut der GitHub-Workflow
*Rezepte APK* die APK und hängt sie als Artefakt an.

Technik: Kotlin, Jetpack Compose (Material 3, eigene Pastell-Palette in `ui/Theme.kt`), jsoup, Coil,
kotlinx.serialization.
