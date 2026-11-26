package serene;

import java.util.List;

/**
 * One companion persona. Both talk through the same Ollama model (stheno by default);
 * the persona lives in the system prompt (Mind.systemPrompt).
 */
public record Companion(String key, String name, String glyph, int number, String accent,
                        String tagline, String role, String greeting, String quote) {

    public static final List<Companion> ALL = List.of(
        new Companion("alpha", "Alpha", "அ", 1, "#38bdf8",
                "Grounded · steady · like an elder brother",
                "male companion",
                "Hey, I'm Alpha. This is a private space, no judgment here. "
                        + "English or Tanglish, whatever feels easy. How are you feeling right now?",
                "Naan irukken bro. You don't have to carry everything alone."),
        new Companion("steffy", "Steffy", "ஸ", 2, "#f472b6",
                "Gentle · nurturing · like a best friend",
                "female companion",
                "Hi, I'm Steffy. You're safe here, take all the time you need. "
                        + "English or Tanglish, I'm listening. How has your heart been today?",
                "Kavala padadhinga da, unga kooda naan irukken.")
    );

    /** "01", "02" */
    public String num() { return String.format("%02d", number); }

    public boolean male() { return key.equals("alpha"); }
}
