# Designsprache

Gemeinsame Gestaltung für Ollis Android-Apps. Ursprung ist 1radioe, Scatter setzt sie ab 1.1.0 um. Ziel ist Wiedererkennung: Wer zwei der Apps nebeneinander öffnet, soll die gemeinsame Herkunft sehen. Jede App behält trotzdem ihre eigene Stimme.

**Grundregel:** Was die Familie zusammenhält, wird geteilt. Was eine App unverwechselbar macht, bleibt ihr.

| Baustein | Geteilt | 1radioe | Scatter |
|---|---|---|---|
| Schrift | Mona Sans, Tabellenziffern | Titel 820, 112 % breit | Titel 600 bis 700, normale Breite |
| Farben | Navy, Weiß, Blau `#1A80B6`, Mint | Mint = „Live" | Mint = „gesendet", dazu die Netzwerkfarben |
| Formen | Radius-Skala, runde Umriss-Knöpfe | Kacheln mit 22 % | Karten mit farbiger Netzwerk-Kante |
| Signatur | Navy-Panel unten | Player-Leiste | Aktionsleiste mit „Senden" |
| Kopf | runder Knopf, Wortmarke | Zahnrad rechts | Menü links, Wortmarke mit Punkte-Logo dahinter |

## Farben

| Rolle | Hell | Dunkel | Verwendung |
|---|---|---|---|
| Grund | `#FCFCFD` | `#0B1328` | Seite, Fenster, Splash |
| Text | `#0B1328` | `#FCFCFD` | Haupttext |
| Text gedämpft | `#3D4A66` | `#9AC7BF` (Mint) | Hinweise, Labels, Symbole |
| Karte | `#EEF2F6` | `#13203F` | Karten, Abschnitte |
| Auswahl | `#DCEBF3` | `#103453` | gewählte Chips, Hinweise, Balken-Grund |
| Linie | `#D1D3D8` | `#3C4253` | Trennlinien, Ring der runden Knöpfe |
| Feldrand | `#737B8C` | `#767F94` | Eingabefelder, Schalter aus |
| Blau als Fläche | `#1A80B6` | `#1A80B6` | gefüllte Knöpfe, Schalter, Fortschritt, Radio, Menü-Symbole |
| Blau als Text | `#1A80B6` | `#6CB6E0` | Links, Textknöpfe, Fokus |
| Mint | `#9AC7BF` | `#9AC7BF` | nur als Fläche (Punkt, Markierung) |
| Mint als Text | `#2E6B62` | `#9AC7BF` | Bestätigung („Gepostet", „Token gültig") |
| Panel | `#0B1328` | `#17244A` | Aktionsleiste unten |

Regeln:

1. **Blau ist das Markenblau.** `#1A80B6` trägt in beiden Themes die Bedienflächen und im Hellen auch blauen Text, bewusst ohne abgedunkelten Textton. Als Schrift erreicht es dort 4,3:1 auf dem Grund und 3,6 bis 3,9:1 auf Karten, Dialogen und Auswahl, also über 3:1, aber unter 4,5:1. Im Dunkeln steht blauer Text in `#6CB6E0`, gleicher Farbton, heller, wie in 1radioe.
2. **Dunkel ist Navy**, kein neutrales Grau. Gedämpfte Schrift ist im Dunkeln Mint, der stärkste Familienzug.
3. **Keine dynamischen Farben** (Material You). Sie überschreiben genau das, woran man die Familie erkennt.
4. **Fremde Markenfarben** (z. B. Mastodon `#6364FF`, Bluesky `#0085FF`) kennzeichnen nur, nie eine Aktion. Sonst ist unklar, was Marke und was Bedienung ist.
5. **Alle Material-Rollen setzen**, auch die Container-Stufen. Ungesetzt fallen sie auf die violett getönte Material-Baseline zurück.
6. **Kontraste per Test festhalten** (Scatter: `ColorContrastTest`), bewusste Ausnahmen dort benennen: `#1A80B6` als Schrift im Hellen (3,6 bis 4,3:1) und Weiß auf `#1A80B6` (4,3:1).

## Schrift

**Mona Sans** von GitHub, SIL Open Font License 1.1.

- Die variable Datei aus [github/mona-sans](https://github.com/github/mona-sans) **unverändert** einbinden. Scatter nutzt `MonaSansVF[opsz,wght].ttf` (340 KB). „Mona" ist ein Reserved Font Name: Wer die Datei ändert (Subset, statische Schnitte), muss die Schrift umbenennen, wie „R1 Sans" in 1radioe.
- **Achsen immer ausdrücklich setzen.** Die Datei steht im Ruhezustand auf `wght` 200 und `opsz` 0, also ExtraLight. Pro Schnitt `FontVariation.weight(w)` und `FontVariation.opticalSizing(größe)`; `opsz` folgt der Schriftgröße.
- Lizenztext unter „Über" zeigen (`res/raw`).
- Laufweite nahe 0. Die positiven Material-Werte sind für Roboto gedacht.
- **Tabellenziffern** (`tnum`) nur für Zahlen, die sich ändern oder untereinander stehen: Zähler, Beträge. Die Tabellenziffern von Mona Sans haben eine gestrichene Null und eine Eins mit Fuß; für statische Zahlen (Version, Follower) wirkt das technisch.

1radioe nutzt drei Schnitte: 400 für Text, 640 für Zwischentitel und Nummern, 820 bei 112 % Breite für Titel. Scatter spricht ruhiger, in normaler Breite:

| Rolle in Scatter | Schnitt | Größe |
|---|---|---|
| Wortmarke | 700, Laufweite −0,01 em | 22 sp |
| Bildschirmtitel | 600 | 22 sp |
| Abschnittstitel | 600 | 16 sp |
| Text | 400 | 16 sp |
| Knopf | 600 | 14 sp |
| Label, Zähler | 500 | 13 sp |

## Formen

| Radius | Verwendung | Material-Rolle |
|---|---|---|
| 8 dp | kleine Vorschaubilder | |
| 10 dp | Chips | `small` |
| 12 dp | Eingabefelder, Hinweise, Menüs | `extraSmall` |
| 18 dp | Karten | `medium` |
| 24 dp | Panel, Dialoge, Seitenmenü | `large`, `extraLarge` |
| Kreis | Nebenaktionen (Menü, Zurück, Kopieren, „?") | |
| Pille | Knöpfe | Material-Standard |

## Bausteine

- **Runder Umriss-Knopf** für Nebenaktionen: sichtbar 40 dp, antippbar 48 dp, Ring in „Linie", Symbol 20 dp in „Text gedämpft" (im Dunkeln also Mint).
- **Navy-Panel** als Signatur: bleibt auch im Hellen Navy, 24 dp Rundung, schwebt mit Abstand über dem Grund. Knöpfe darauf brauchen eigene Farben, auch deaktiviert; Materials Standard wäre im Hellen Navy auf Navy.
- **Karten** auf „Karte" statt Materials `surfaceContainerHighest`.
- **Kopfzeile:** runder Knopf links, dann Titel. Rechts nur Aktionen; ein Logo, das man nicht antippen kann, gehört nicht in diese Zone.
- **Wortmarke mit Logo:** das Logo hinter dem Namen, so beginnt der Name auf derselben Fluchtlinie wie die Titel der Unterseiten. In Scatter sitzt der große Quellpunkt auf der Grundlinie, wie ein Satzpunkt. Zentriert (z. B. „Über") steht das Logo über dem Namen.
- **Chips:** gewählt mit Haken, nicht nur mit Farbe.
- **Symbole vor Menüeinträgen** in Markenblau `#1A80B6`, in beiden Themes, die Beschriftung in voller Textfarbe. Auf Navy tritt das Symbol mit 3,95:1 hinter die Beschriftung zurück: Das Symbol begleitet, die Beschriftung trägt. Verworfen: Hellblau war zu laut, Mint fehlte der Bezug zur Marke.

## Barrierefreiheit, Mindeststandard

- Text mindestens 4,5:1, Feldränder und Bedienelemente mindestens 3:1. Ausnahmen begründen und im Test festhalten.
- Tippflächen mindestens 48 dp, auch für Text-Links und aufklappbare Zeilen.
- Aufklappbare Zeilen als Knopf mit Aktionsbeschreibung (`Role.Button`, `onClickLabel`).
- Zustände nie nur über Farbe zeigen.
- Fenster- und Splash-Hintergrund in der Farbe des App-Grunds. Hat die App eine eigene Hell/Dunkel-Wahl, diese per `UiModeManager.setApplicationNightMode` ans System melden, damit der Start nicht im falschen Theme aufblitzt.

## Umsetzung in Compose

Scatter dient als Vorlage:

- `ui/theme/Color.kt`, `Theme.kt`: Paletten, Zusatzfarben (`ScatterTheme.colors`: Blau als Fläche, Mint, Panel), Radius-Skala
- `ui/theme/Type.kt`: Mona Sans mit `wght` und `opsz` je Größe, Wortmarke, `tabular()`
- `ui/components/Controls.kt`: runder Umriss-Knopf, Hauptknopf, Schalter, Radio, Karte, Hinweis, Link
- `app/src/test/.../ColorContrastTest.kt`: Kontraste beider Themes
