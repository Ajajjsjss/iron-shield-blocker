package com.ironshield.blocker.ui

/**
 * Curated collection of thought-provoking, Stoic, self-discipline, and masculinity quotes
 * in German. Avoids repeating the same quote twice in a row.
 */
object QuoteRepository {

    private var lastIndex = -1

    val quotes: List<String> = listOf(
        // Masculinity & Self-Mastery
        "Sei ein Mann – beherrsche deine Triebe, nicht andersherum.",
        "Echte Stärke zeigt sich genau dann, wenn niemand zuschaut.",
        "Ein Mann mit Kontrolle über seinen Geist ist nicht aufzuhalten.",
        "Männlichkeit heißt Verantwortung. Übernimm sie jetzt.",
        "Steh für dich selbst ein. Kein kurzer Kick ist deine Selbstachtung wert.",
        "Werde der Mann, auf den du in 5 Jahren stolz sein kannst.",
        "Harte Entscheidungen heute bauen einen starken Mann morgen.",
        "Schwache geben dem Impuls nach. Starke ziehen durch.",
        "Ein Mann bricht nicht sein eigenes Versprechen an sich selbst.",
        "Deine Energie ist dein Kapital – verschwende sie nicht an einen leeren Moment.",
        // Deep & Thought-Provoking
        "Was du im Geheimen tust, formt den Menschen, der du in der Öffentlichkeit bist.",
        "Du kämpfst nicht gegen eine Website. Du kämpfst darum, wer du sein willst.",
        "Willst du kurz Betäubung – oder echte Ruhe im Kopf?",
        "Jeder Moment, in dem du widerstehst, schreibt deine Geschichte neu.",
        "Der Schmerz der Disziplin wiegt Gramm. Der Schmerz der Reue wiegt Tonnen.",
        "Wenn du nicht lernst, Nein zu dir selbst zu sagen, wird dein Leben chaotisch.",
        "Freiheit bedeutet nicht, alles zu tun, was du willst – sondern nicht Sklave deiner Impulse zu sein.",
        "Frage dich ehrlich: Hilft mir das gerade weiter – oder macht es mich kleiner?",
        "Die Version von dir, die du respektierst, entsteht genau in solchen 10 Sekunden.",
        "Ein kurzes Gefühl vergeht in Minuten. Dein Stolz über ein klares Nein bleibt.",
        // Stoic & Focus
        "Wer sich selbst besiegt, hat den schwersten Gegner bezwungen.",
        "Die größte Macht eines Mannes ist Stille und Kontrolle im Sturm.",
        "Deine Zukunft wird nicht durch Wünsche gebaut, sondern durch das, was du ablehnst.",
        "Schütze deinen Fokus, als hinge dein Leben davon ab – deine Zeit kommt nie zurück.",
        "Achtung vor dir selbst wächst nur durch Beweise, nicht durch Ausreden.",
        "Ein klarer Kopf ist ein unfairer Vorteil in einer abgelenkten Welt.",
        "Du bist nicht dein Impuls. Du bist der, der entscheidet, ob er ihm folgt.",
        "Erfolg beginnt an dem Tag, an dem du deine Ausreden beendest.",
        "Kurz durchatmen. Du bist ein Mann mit Zielen – bleib auf Kurs.",
        "In 10 Minuten wirst du froh sein, dass du hier gestoppt hast.",
        "Jedes Nein zu Ablenkung ist ein lautes Ja zu deiner Zukunft.",
        "Bleib standhaft. Morgen dankst du dem Mann, der heute stark geblieben ist."
    )

    @Synchronized
    fun nextQuote(): String {
        if (quotes.isEmpty()) return "Bleib stark und fokussiert."
        if (quotes.size == 1) return quotes[0]
        var idx: Int
        do {
            idx = (quotes.indices).random()
        } while (idx == lastIndex)
        lastIndex = idx
        return quotes[idx]
    }
}
