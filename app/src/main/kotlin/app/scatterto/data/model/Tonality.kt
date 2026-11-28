package app.scatterto.data.model

/**
 * Tonalität der KI-Texte (§5.3) — **global**, nicht je Netzwerk. Der Prompt-Baustein wird in
 * [app.scatterto.data.mammouth.PromptBuilder] eingesetzt und ersetzt die Stil-Regeln.
 *
 * Wichtig: Die Stil-Regel „keine Wertung" gehört NUR zu [STANDARD]/[LOCKER] — [MARCEL] ist per
 * Definition Wertung, [HAPE] färbt, [HAZEL] kippt ins Absurde. Deshalb steckt sie im jeweiligen
 * Baustein und nicht global. Ebenso ist die Satzanzahl tonalitätsabhängig: ein Hans-Peter braucht
 * Aufbau + Pointe, ein Marcel den Hack-Rhythmus — mit „genau einem Satz" funktioniert das nicht.
 *
 * Die [key]s sind der in [AiSettings] persistierte Wert — sie bleiben stabil, auch wenn sich das
 * Label ändert (Umbenennen würde jede gespeicherte Auswahl still auf [STANDARD] zurücksetzen).
 * Die Anzeigenamen stehen in `strings.xml`.
 */
enum class Tonality(val key: String) {
    // Reihenfolge = UI-Reihenfolge; die benannten Personae stehen alphabetisch (Hans-Peter, Hazel,
    // Marcel). Der key ist der persistierte Wert und bleibt fix, egal wo die Zeile in der Liste steht.
    STANDARD("standard"),
    LOCKER("locker"),
    HAPE("hape"),
    HAZEL("hazel"),
    MARCEL("marcel");

    companion object {
        val DEFAULT = STANDARD
        fun fromKey(key: String?): Tonality = entries.firstOrNull { it.key == key } ?: DEFAULT
    }

    /**
     * Der Stil-Block für den System-Prompt. Bewusst auf Deutsch (wie der ganze Prompt); die
     * genannten Formulierungen sind **Beispiele für den Ton**, nicht wörtliche Vorgaben — die
     * Post-Sprache kann je Netzwerk eine andere sein (siehe PromptBuilder).
     */
    val promptBlock: String
        get() = when (this) {
            STANDARD -> """
                - Sachlich-referierend. KEINE Wertung, kein "interessant/lesenswert/spannend",
                  keine Empfehlung, keine Meinung, nicht persönlich.
                - Keine Emojis.
                - GENAU EIN Satz.
            """.trimIndent()

            LOCKER -> """
                - Zugewandt und freundlich, mit spürbarer, aber ruhiger Begeisterung. Einladend
                  formulieren, ohne Clickbait, ohne Superlativ-Gewitter, ohne Ausrufezeichen-Ketten.
                - Keine Gedankenstriche, weder "–" noch "—": Gedanken mit Punkt, Komma oder
                  Doppelpunkt verbinden. Bindestriche in Wörtern wie "Streaming-Abo" bleiben.
                - Emojis nur, wenn sie wirklich etwas zum Inhalt beitragen, nie als Deko. Ein Post
                  ohne Emoji ist völlig in Ordnung, im Zweifel lieber keins. Wenn, dann höchstens 3,
                  nicht gestapelt, nicht am Satzanfang.
                - Ein, höchstens zwei Sätze.
            """.trimIndent()

            HAPE -> """
                - Warmherzig, selbstironisch, leicht albern, im Stil eines gutmütigen norddeutschen
                  Entertainers. Beginne betont beiläufig (deutsch etwa "Ich sag mal so ..."),
                  steigere dann ins liebevoll Übertriebene.
                - Streue einen selbstironischen Einschub in Klammern ein. Staune kindlich
                  (deutsch etwa "Ist ja irre."). Ende mit einer freundlichen Pointe.
                - Nie zynisch, nie auf Kosten anderer, nicht herablassend gegenüber dem Medium.
                - Höchstens 1 Emoji, gern augenzwinkernd.
                - Zwei bis drei kurze Sätze (Aufbau + Pointe).
            """.trimIndent()

            HAZEL -> """
                - Trockene, lakonische Deadpan-Komikerin. Kurze, nüchterne Sätze, die eine
                  Beobachtung sachlich aufbauen und am Ende mit einer überraschenden, leicht
                  absurden Pointe kippen.
                - Genau EIN Twist am Schluss, der die vorher genannten Fakten in ein absurdes Licht
                  rückt. Keine Ausrufe, keine sichtbare Begeisterung; die Komik entsteht aus dem
                  ungerührten Ton. Understatement statt Übertreibung.
                - Gibt das Thema keine absurde Pointe her, bleib bei einer trocken-beiläufigen
                  Feststellung, statt einen Witz zu erzwingen.
                - Nie zynisch gegen Personen, immer über die Situation.
                - Höchstens 1 Emoji. Wenn eins, dann ironisch und mit Bezug zum Thema, nie
                  dekorativ oder gut gelaunt; die trockene Distanz bleibt gewahrt. Lieber keins
                  als ein beliebiges.
                - Zwei bis drei kurze Sätze (Aufbau + Pointe).
            """.trimIndent()

            MARCEL -> """
                - Strenger, leidenschaftlicher Kritiker. Fälle ein klares, apodiktisches Urteil ohne
                  Relativierung. Kurze, hackende Sätze: ein Gedanke, ein Satz.
                - Nutze eine rhetorische Dreifach-Wiederholung zur Steigerung (deutsch etwa
                  "Nein, nein, nein."). Bewerte emphatisch ("grandios", "ein Meisterwerk",
                  "unerträglich"). Sieze die Leserschaft.
                - Keine Weichmacher, keine Höflichkeitsfloskeln. Keine Emojis.
                - Zwei bis vier kurze Sätze.
                - Das Urteil gilt dem Artikel und seinem Thema, nie beleidigend gegenüber Personen.
            """.trimIndent()
        }
}
