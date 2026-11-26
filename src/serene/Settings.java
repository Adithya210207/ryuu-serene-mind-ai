package serene;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * App-wide settings, saved in history/settings.json:
 * the "About You" profile (sent to every chat), the chosen model and the reply length.
 * Stays on this computer only.
 */
public final class Settings {
    public static String about = "";
    /** Empty = pick automatically (first installed model containing "stheno"). */
    public static String model = "";
    public static String length = "Balanced";
    /** Speak replies aloud. */
    public static boolean voice = false;
    /** Check replies with the safety rules + the qwen3:8b judge. */
    public static boolean guard = true;

    private Settings() {}

    private static Path file() { return Main.HOME.resolve("history").resolve("settings.json"); }

    @SuppressWarnings("unchecked")
    public static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) { importPythonProfile(); return; }
            Map<String, Object> m = (Map<String, Object>) Json.parse(Files.readString(f, StandardCharsets.UTF_8));
            about = str(m.get("about"));
            model = str(m.get("model"));
            String l = str(m.get("length"));
            if (!l.isEmpty()) length = Mind.length(l).label();
            voice = Boolean.TRUE.equals(m.get("voice"));
            guard = !Boolean.FALSE.equals(m.get("guard"));
        } catch (Exception ignored) {}
    }

    public static void save() {
        try {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("about", about);
            m.put("model", model);
            m.put("length", length);
            m.put("voice", voice);
            m.put("guard", guard);
            Threads.writeAtomically(file(), Json.pretty(m));
        } catch (Exception ignored) {}
    }

    /** First run: reuse the profile the old Python app saved (~/.wellness_profile.json), if any. */
    @SuppressWarnings("unchecked")
    private static void importPythonProfile() {
        try {
            Path old = Path.of(System.getProperty("user.home"), ".wellness_profile.json");
            if (Files.exists(old)) {
                Map<String, Object> m = (Map<String, Object>) Json.parse(Files.readString(old, StandardCharsets.UTF_8));
                about = str(m.get("about"));
                save();
            }
        } catch (Exception ignored) {}
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
}
