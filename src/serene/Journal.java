package serene;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The user's private journal, saved in history/journal.json (shared by both companions):
 *   moods     one check-in per day: {date, mood 1..5, note}
 *   days      what came up each day: {date: {concern: count}}
 *   memory    short notes from earlier chats: {thread, companion, date, text, upto}
 *   gratitude good moments: {time, text}
 */
public final class Journal {
    private Journal() {}

    public static final String[] MOOD_WORDS = {"", "Heavy", "Low", "Okay", "Good", "Great"};
    public static final String[] MOOD_FACES = {"", "😢", "😟", "😐", "🙂", "😌"};
    public static final String[] MOOD_COLORS = {"", "#818cf8", "#60a5fa", "#94a3b8", "#2dd4bf", "#34d399"};

    private static final List<Map<String, Object>> moods = new ArrayList<>();
    private static final Map<String, Map<String, Object>> days = new LinkedHashMap<>();
    private static final List<Map<String, Object>> memory = new ArrayList<>();
    private static final List<Map<String, Object>> gratitude = new ArrayList<>();
    private static final Random RNG = new Random();

    private static Path file() { return Main.HOME.resolve("history").resolve("journal.json"); }

    public static String today() { return LocalDate.now().toString(); }

    // ------------------------------------------------------------ load / save

    @SuppressWarnings("unchecked")
    public static synchronized void load() {
        moods.clear(); days.clear(); memory.clear(); gratitude.clear();
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            Map<String, Object> root = (Map<String, Object>) Json.parse(Files.readString(f, StandardCharsets.UTF_8));
            if (root.get("moods") instanceof List<?> l) for (Object o : l) moods.add((Map<String, Object>) o);
            if (root.get("days") instanceof Map<?, ?> m)
                for (var e : m.entrySet()) days.put(String.valueOf(e.getKey()), (Map<String, Object>) e.getValue());
            if (root.get("memory") instanceof List<?> l) for (Object o : l) memory.add((Map<String, Object>) o);
            if (root.get("gratitude") instanceof List<?> l) for (Object o : l) gratitude.add((Map<String, Object>) o);
        } catch (Exception bad) {
            try {
                Files.copy(file(), file().resolveSibling("journal.unreadable-" + System.currentTimeMillis() + ".json"));
            } catch (Exception ignored) {}
        }
    }

    public static synchronized void save() {
        try {
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("moods", moods);
            root.put("days", days);
            root.put("memory", memory);
            root.put("gratitude", gratitude);
            Threads.writeAtomically(file(), Json.pretty(root));
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------ moods

    /** Today's mood 1..5, or 0 if the user hasn't checked in today. */
    public static synchronized int moodToday() { return moodOn(today()); }

    public static synchronized int moodOn(String date) {
        for (int k = moods.size() - 1; k >= 0; k--) {
            Map<String, Object> m = moods.get(k);
            if (date.equals(m.get("date"))) return ((Number) m.get("mood")).intValue();
        }
        return 0;
    }

    public static synchronized void setMood(int mood, String note) {
        moods.removeIf(m -> today().equals(m.get("date")));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("date", today());
        m.put("mood", mood);
        if (note != null && !note.isBlank()) m.put("note", note.strip());
        moods.add(m);
        save();
    }

    /** Days in a row (ending today or yesterday) with a check-in. */
    public static synchronized int streak() {
        LocalDate d = LocalDate.now();
        if (moodOn(d.toString()) == 0) d = d.minusDays(1);
        int n = 0;
        while (moodOn(d.toString()) > 0) { n++; d = d.minusDays(1); }
        return n;
    }

    // ------------------------------------------------------------ what came up each day

    public static synchronized void noteConcerns(List<String> concerns) {
        if (concerns.isEmpty()) return;
        Map<String, Object> d = days.computeIfAbsent(today(), k -> new LinkedHashMap<>());
        for (String c : concerns) {
            if (c.startsWith("CRITICAL")) continue;
            Object v = d.get(c);
            d.put(c, (v instanceof Number n ? n.intValue() : 0) + 1);
        }
        save();
    }

    /** Short tags for one day, most frequent first: "exams", "sleep", ... */
    public static synchronized List<String> tagsOn(String date) {
        Map<String, Object> d = days.get(date);
        List<String> out = new ArrayList<>();
        if (d == null) return out;
        List<Map.Entry<String, Object>> es = new ArrayList<>(d.entrySet());
        es.sort((a, b) -> ((Number) b.getValue()).intValue() - ((Number) a.getValue()).intValue());
        for (var e : es) out.add(tag(e.getKey()));
        return out;
    }

    public static String tag(String concern) {
        return switch (concern) {
            case "Academic Pressure" -> "exams";
            case "Anxiety & Panic" -> "anxiety";
            case "Sleep & Fatigue" -> "sleep";
            case "Loneliness & Social" -> "lonely";
            case "Stress & Overwhelm" -> "stress";
            default -> concern.toLowerCase();
        };
    }

    // ------------------------------------------------------------ memory across chats

    /** Saves (or replaces) the memory note for one chat thread. */
    public static synchronized void remember(String threadId, Companion c, String text, int upto) {
        memory.removeIf(m -> threadId.equals(m.get("thread")));
        if (text == null || text.isBlank()) { save(); return; }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("thread", threadId);
        m.put("companion", c.key());
        m.put("date", today());
        m.put("text", text.strip());
        m.put("upto", upto);
        memory.add(m);
        while (memory.size() > 40) memory.remove(0);
        save();
    }

    public static synchronized int rememberedUpto(String threadId) {
        for (Map<String, Object> m : memory)
            if (threadId.equals(m.get("thread"))) return ((Number) m.get("upto")).intValue();
        return 0;
    }

    public static synchronized void forget(String threadId) {
        if (memory.removeIf(m -> threadId.equals(m.get("thread")))) save();
    }

    public static synchronized void forgetAll() { memory.clear(); save(); }

    public static synchronized List<Map<String, Object>> memories() { return new ArrayList<>(memory); }

    /** The most recent notes from OTHER chats, for the system prompt. Null if none. */
    public static synchronized String memoryPrompt(String currentThread) {
        List<String> lines = new ArrayList<>();
        for (int k = memory.size() - 1; k >= 0 && lines.size() < 6; k--) {
            Map<String, Object> m = memory.get(k);
            if (currentThread.equals(m.get("thread"))) continue;
            lines.add("- (" + when(String.valueOf(m.get("date"))) + ") " + m.get("text"));
        }
        if (lines.isEmpty()) return null;
        return String.join("\n", lines);
    }

    /** "today", "yesterday", "3 days ago", "on 12 Nov" */
    public static String when(String date) {
        try {
            LocalDate d = LocalDate.parse(date);
            long ago = java.time.temporal.ChronoUnit.DAYS.between(d, LocalDate.now());
            if (ago == 0) return "today";
            if (ago == 1) return "yesterday";
            if (ago < 7) return ago + " days ago";
            return "on " + d.format(DateTimeFormatter.ofPattern("d MMM"));
        } catch (Exception e) { return date; }
    }

    // ------------------------------------------------------------ gratitude jar

    public static synchronized void addGood(String text) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("time", Threads.now());
        m.put("text", text.strip());
        gratitude.add(m);
        save();
    }

    public static synchronized void removeGood(Map<String, Object> m) { gratitude.remove(m); save(); }

    public static synchronized List<Map<String, Object>> goods() { return new ArrayList<>(gratitude); }

    public static synchronized Map<String, Object> randomGood() {
        return gratitude.isEmpty() ? null : gratitude.get(RNG.nextInt(gratitude.size()));
    }
}
