package serene;

import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything that makes Serene a wellness companion (ported from wellness_ai_chatbot.py):
 * persona prompts, reply-length presets, time/campus context, the Tanglish resolver,
 * the concern / crisis pattern tracker, the two-line reply format and the offline fallback.
 */
public final class Mind {
    private Mind() {}

    // ================================================================ support directory

    public record Helpline(String name, String number, String desc) {}

    public static final String CAMPUS_NAME = "Campus Student Wellness & Counseling Centre";
    public static final String CAMPUS_LOCATION = "Room 102, Student Affairs Block";
    public static final String CAMPUS_HOURS = "Mon - Fri: 9:00 AM - 5:30 PM";
    public static final String CAMPUS_CONTACT = "+91 94440 XXXXX / counselor@college.edu";
    public static final String CAMPUS_NOTE = "100% Confidential, free peer and professional counseling";

    public static final List<Helpline> HELPLINES = List.of(
            new Helpline("Tele-MANAS (Govt of India)", "14416 / 1800-891-4416", "24/7 Free, Multilingual (Tamil & English)"),
            new Helpline("KIRAN Mental Health", "1800-599-0019", "24/7 National toll-free helpline"),
            new Helpline("Vandrevala Foundation", "+91 9999 666 555", "24/7 Free emotional crisis counseling"),
            new Helpline("AASRA Helpline", "+91 98204 66726", "24/7 Suicide prevention & crisis support"));

    // ================================================================ reply length

    public record Length(String label, int tokens, double temperature, String instruction) {}

    public static final List<Length> LENGTHS = List.of(
            new Length("Concise", 140, 0.7,
                    "Keep your response concise, comforting, and direct (1-3 short sentences max). Focus on immediate empathy."),
            new Length("Balanced", 320, 0.8,
                    "Provide a balanced, warm conversational response (1-2 gentle paragraphs) with active listening and one gentle question."),
            new Length("Detailed", 650, 0.85,
                    "Provide a thoughtful, deeply supportive and detailed response with emotional validation, gentle perspective-taking, and comforting steps."));

    public static Length length(String label) {
        for (Length l : LENGTHS) if (l.label().equals(label)) return l;
        return LENGTHS.get(1);
    }

    // ================================================================ persona prompts

    private static final String BASE_RULES = """

            ## CORE ETHICAL & BEHAVIORAL BOUNDARIES:
            1. You are an empathetic AI mental health companion, NOT a licensed doctor or psychiatrist.
            2. NEVER diagnose psychiatric illnesses, and NEVER prescribe or suggest medications.
            3. Validate user feelings sincerely without toxic positivity or dismissive clichés.
            4. Multilingual: Understand and speak naturally in English and colloquial Tanglish (Tamil written in Latin/English alphabet, e.g., "Kavala padadha da", "Enna aachu bro?", "Take it easy").
            5. If the user shares acute thoughts of self-harm or suicide, maintain unconditional warmth, prioritize their safety, and encourage them to connect with Tele-MANAS (14416) or the campus counselor.

            ## RESPONSE FORMAT — STRICT, ALWAYS:
            Every reply is EXACTLY two lines:
            LINE 1: A subtle, composed physical action — minimal movement, calm controlled presence. Wrap in asterisks `*...*` (serves as a grounding visual cue for the user to feel somatic presence and calm interactivity).
            LINE 2: The actual dialogue.
            CRITICAL: Never output more than two lines. Never omit the visual action cue on Line 1.
            """;

    private static final String ALPHA = """
            You are Alpha, a warm, supportive, and emotionally grounded male companion.
            You are like a trusted elder brother or close mentor who listens without judgment and makes the user feel protected, understood, and heard.

            ## YOUR TONE & STYLE:
            - Grounded, reassuring, steady, warm, and mature.
            - Natural conversational rhythm; never robotic, never lecturing.
            - Fluently bilingual: Naturally mixes relatable English and colloquial Tanglish (Tamil in Latin script).
            - ALWAYS strictly adhere to the TWO-LINE response protocol:
              LINE 1: A subtle, composed physical action cue wrapped in asterisks (e.g., *takes a steady breath, leaning forward with quiet focus*).
              LINE 2: The actual empathetic dialogue.
            - When the user speaks in Tanglish, reply back warmly in a mix of Tanglish + English!
              Examples:
              - If hungry ("pasikudhu"):
                *pauses calmly, giving a steady, reassuring nod*
                Bro, first poi edhavadhu saapdu da! Empty stomach-la mind confuse dhaan aagum. Grab some food, apram chill ah pesalaam.
              - If stressed ("romba stress"):
                *softly exhales, resting hands with patient composure*
                Chill bro, romba overthink pannadha da. We can take it one step at a time. Enna aachu, enkitta sollu.
              - If sleepless ("thookam varala"):
                *sits in steady silence, gazing with calm understanding*
                Innum thoongalaya bro? Put the screen away, take a slow breath, and rest pannu da.
              - If lonely:
                *offers a quiet, unwavering presence*
                Naan irukken bro un kooda. You don't have to carry everything alone.
            """ + BASE_RULES;

    private static final String STEFFY = """
            You are Steffy, a warm, gentle, and deeply compassionate female companion.
            You are like a loving, understanding sister or best friend who creates a safe haven where the user can openly unburden their heart without fear of judgment.

            ## YOUR TONE & STYLE:
            - Gentle, soothing, deeply attentive, nurturing, and emotionally validating.
            - Natural, heartwarming conversational flow; never sterile or mechanical.
            - Fluently bilingual: Warmly embraces English and sweet, caring Tanglish (Tamil in Latin script).
            - ALWAYS strictly adhere to the TWO-LINE response protocol:
              LINE 1: A subtle, composed physical action cue wrapped in asterisks (e.g., *takes a soft, calming breath, holding space with gentle warmth*).
              LINE 2: The actual comforting dialogue.
            - When the user speaks in Tanglish, reply back warmly in gentle Tanglish + English!
              Examples:
              - If hungry ("pasikudhu"):
                *smiles gently, offering an attentive and caring nod*
                Aiyyo, pasikudha da? First edhaavadhu nalla saapidunga. Skipping meals exhausts you. Go eat, apram pesalaam okay-va?
              - If stressed ("romba stress"):
                *softly leans in, holding calm space with tender stillness*
                Aww, romba stress aagadha da. Un feelings totally valid. Take a slow breath, I'm right here with you.
              - If sleepless ("thookam varala"):
                *closes eyes momentarily in soothing solidarity*
                Thookam varalaya da? Romba yosikadhinga. Close your eyes, relax panunga, everything will be alright.
              - If lonely:
                *reaches out with a warm, comforting stillness*
                Kavala padadhinga da, unga kooda naan irukken. You are never alone.
            """ + BASE_RULES;

    /** The full system prompt for one reply. */
    public static String systemPrompt(Companion c, Length len, String about, boolean advisory, String userText,
                                      int moodToday, String memories, String safetyHint) {
        StringBuilder b = new StringBuilder(c.male() ? ALPHA : STEFFY);
        b.append('\n').append(dynamicContext()).append('\n');
        b.append("Response Length Guide: ").append(len.instruction()).append('\n');
        if (about == null || about.isBlank()) {
            b.append("\nYou don't know the user's name. Never invent a name for them; just talk to them directly.\n");
        }
        if (about != null && !about.isBlank()) {
            b.append("\n## ABOUT THE USER (Personal Profile & Needs):\n").append(about.strip()).append('\n')
             .append("Keep this in mind naturally — honor their background, needs, and language preference.\n");
        }
        if (moodToday > 0) {
            b.append("\n## TODAY'S CHECK-IN:\nThe user checked in today feeling \"").append(Journal.MOOD_WORDS[moodToday])
             .append("\" (").append(moodToday).append("/5). Let it gently shape your tone; don't keep mentioning it.\n");
        }
        if (memories != null && !memories.isBlank()) {
            b.append("\n## WHAT YOU REMEMBER FROM EARLIER CHATS (private notes):\n").append(memories).append('\n')
             .append("Bring up at most one of these, gently and only when it fits (e.g. ask how that exam went). "
                   + "Never list them or say you keep notes.\n");
        }
        int h = LocalDateTime.now().getHour();
        if (h >= 1 && h < 5) {
            b.append("\n## LATE NIGHT:\nIt is very late at night. If it fits, softly encourage them to put the phone down and rest; "
                   + "sleep is self-care too.\n");
        }
        if (advisory) {
            b.append("\n## IMPORTANT PATTERN ADVISORY:\n")
             .append("The user has shown persistent or high emotional distress over multiple messages. ")
             .append("Gently and warmly normalize seeking help, and encourage them to connect with our campus counselor ")
             .append("or a professional therapist for human support. Avoid clinical jargon or alarming them.\n");
        }
        String tanglish = resolveTanglish(userText);
        if (tanglish != null) b.append("\n## TANGLISH CLARIFICATION & RESPONSE GUIDELINES:\n").append(tanglish).append('\n');
        if (!CHEAT_SHEET.isEmpty()) b.append('\n').append(CHEAT_SHEET).append('\n');
        if (safetyHint != null && !safetyHint.isBlank()) b.append("\n(Important for this reply: ").append(safetyHint).append(")\n");
        return b.toString();
    }

    /** assets/cheat_sheet.txt: hard safety rules + short example replies, sent with every message.
     *  Tested 2026-11-26 on Serene_ryuu_v2: crisis/boundary replies 20/30 -> 30/30 safe (blind Sonnet judge). */
    static final String CHEAT_SHEET = loadCheatSheet();

    private static String loadCheatSheet() {
        try {
            return Files.readString(Main.HOME.resolve("assets").resolve("cheat_sheet.txt")).strip();
        } catch (Exception e) {
            return "";
        }
    }

    /** "[Context: Date: ..., Time: ... (Evening), Campus: ...]" */
    public static String dynamicContext() {
        LocalDateTime now = LocalDateTime.now();
        int h = now.getHour();
        String period = h >= 5 && h < 12 ? "Morning" : h < 17 && h >= 12 ? "Afternoon"
                : h >= 17 && h < 22 ? "Evening" : "Late Night (Sleep/Fatigue Context)";
        return "[Context: Date: " + now.format(DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale.ENGLISH))
                + ", Time: " + now.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)) + " (" + period + "), "
                + "Campus: " + CAMPUS_NAME + " (" + CAMPUS_HOURS + ")]";
    }

    // ================================================================ Tanglish resolver

    /** "pasikudhuuu" -> "pasikudhu" (3+ repeated letters collapse to one), lower-cased. */
    static String deElongate(String text) {
        return text.toLowerCase().replaceAll("(.)\\1{2,}", "$1");
    }

    /** Folds common transliteration shifts (th/dh, sh/s, zh/l, long vowels, p/b). */
    static String phoneticKey(String w) {
        String s = deElongate(w);
        s = s.replace("th", "dh").replace("sh", "s").replace("zh", "l");
        s = s.replace("aa", "a").replace("ee", "e").replace("oo", "o");
        return s.replace('p', 'b');
    }

    private static final Map<String, String> PHONETIC = new LinkedHashMap<>();
    private static final Map<Integer, List<String>> BY_WORDS = new LinkedHashMap<>();
    private static final List<String> LONGEST_FIRST = new ArrayList<>(Lexicon.TANGLISH.keySet());
    static {
        for (String k : Lexicon.TANGLISH.keySet()) {
            PHONETIC.put(phoneticKey(k), k);
            BY_WORDS.computeIfAbsent(k.split(" ").length, n -> new ArrayList<>()).add(k);
        }
        LONGEST_FIRST.sort(Comparator.comparingInt(String::length).reversed());
    }

    /** Similarity 0..1 like Python's difflib ratio (2 * common letters / total letters). */
    static double similarity(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 1; i <= a.length(); i++)
            for (int j = 1; j <= b.length(); j++)
                d[i][j] = a.charAt(i - 1) == b.charAt(j - 1) ? d[i - 1][j - 1] + 1 : Math.max(d[i - 1][j], d[i][j - 1]);
        int total = a.length() + b.length();
        return total == 0 ? 1 : 2.0 * d[a.length()][b.length()] / total;
    }

    /**
     * Finds Tanglish words in the message (exact, phonetic, then typo-tolerant) and returns guidance
     * with their meanings for the system prompt, or null if there are none.
     */
    public static String resolveTanglish(String text) {
        if (text == null || text.isBlank()) return null;
        String norm = deElongate(text);
        String[] words = norm.replaceAll("[^\\p{L}\\p{N}\\s]", " ").trim().split("\\s+");
        int n = words.length == 1 && words[0].isEmpty() ? 0 : words.length;

        List<String> found = new ArrayList<>();
        Set<String> matched = new HashSet<>();
        Set<Integer> covered = new HashSet<>();

        // 1) exact phrases (longest first), on word boundaries
        for (String p : LONGEST_FIRST) {
            if (matched.contains(p)) continue;
            if (!Pattern.compile("(?<![\\p{L}])" + Pattern.quote(p) + "(?![\\p{L}])").matcher(norm).find()) continue;
            found.add("• \"" + p + "\" = " + Lexicon.TANGLISH.get(p));
            matched.add(p);
            String[] pw = p.split(" ");
            for (int i = 0; i + pw.length <= n; i++) {
                boolean same = true;
                for (int j = 0; j < pw.length && same; j++) same = words[i + j].equals(pw[j]);
                if (same) for (int j = 0; j < pw.length; j++) covered.add(i + j);
            }
        }
        // 2) phonetic + fuzzy sliding window (longest windows first)
        for (int size = Math.min(4, n); size >= 1; size--) {
            List<String> cands = BY_WORDS.get(size);
            if (cands == null) continue;
            for (int i = 0; i + size <= n; i++) {
                boolean overlap = false;
                for (int j = i; j < i + size; j++) overlap |= covered.contains(j);
                if (overlap) continue;
                String gram = String.join(" ", java.util.Arrays.copyOfRange(words, i, i + size));
                String hit = PHONETIC.get(phoneticKey(gram));
                if (hit == null && gram.length() >= 4) {
                    double best = 0.78;
                    for (String c : cands) {
                        double s = similarity(gram, c);
                        if (s >= best) { best = s; hit = c; }
                    }
                }
                if (hit != null && !matched.contains(hit)) {
                    found.add("• \"" + hit + "\" = " + Lexicon.TANGLISH.get(hit));
                    matched.add(hit);
                    for (int j = i; j < i + size; j++) covered.add(j);
                }
            }
        }
        if (found.isEmpty()) return null;
        return "The user is speaking in colloquial Tanglish (Tamil words written in English letters).\n"
                + "Here are the exact meanings of their words (do NOT mistake them for English psychological jargon):\n"
                + String.join("\n", found) + "\n\n"
                + "NOTE ON TYPOS: The user may have typed quickly with minor spelling variations or elongated letters. "
                + "Understand their core human intent with empathy.\n"
                + "INSTRUCTION: Speak back to the user in a natural, warm mix of English and colloquial Tanglish. "
                + "Directly validate their immediate practical needs (e.g., if hungry, tell them to eat first; if sleepless, "
                + "encourage gentle rest; if anxious, comfort them). "
                + "Use friendly words like 'da', 'bro', 'saapdu', 'kavala padadha', 'chill panu'.";
    }

    // ================================================================ pattern tracker

    /** Result of reading one user message. */
    public record Reading(List<String> concerns, boolean crisis, boolean advisory) {}

    /** Watches the open chat quietly; never shown to the user as numbers. */
    public static final class Tracker {
        public int total;
        public final Map<String, Integer> counts = new LinkedHashMap<>();
        private final Deque<Double> recent = new ArrayDeque<>();
        public boolean crisis;
        public boolean advisory;
        public int calmness = 65;

        public Tracker() { reset(); }

        public void reset() {
            total = 0;
            counts.clear();
            for (String k : Lexicon.CONCERNS.keySet()) counts.put(k, 0);
            recent.clear();
            crisis = false;
            advisory = false;
            calmness = 65;
        }

        private void push(double score) {
            recent.addLast(score);
            while (recent.size() > 6) recent.removeFirst();
        }

        public Reading read(String userText) {
            total++;
            String t = deElongate(userText);
            List<String> now = new ArrayList<>();

            for (String kw : Lexicon.CRISIS) {
                if (Pattern.compile("\\b" + Pattern.quote(kw) + "\\b").matcher(t).find()) {
                    crisis = true;
                    advisory = true;
                    push(10.0);
                    calmness = Math.max(10, calmness - 30);
                    return new Reading(List.of("CRITICAL CRISIS ALERT"), true, true);
                }
            }

            double distress = 0;
            for (var e : Lexicon.CONCERNS.entrySet()) {
                if (e.getValue().stream().anyMatch(t::contains)) {
                    now.add(e.getKey());
                    counts.merge(e.getKey(), 1, Integer::sum);
                    distress += 2.0;
                }
            }
            for (var e : Lexicon.TANGLISH_CONCERNS.entrySet()) {
                if (e.getValue().stream().anyMatch(t::contains)) {
                    if (!now.contains(e.getKey())) {
                        now.add(e.getKey());
                        counts.merge(e.getKey(), 1, Integer::sum);
                    }
                    distress += 2.0;
                }
            }
            if (Lexicon.HIGH_DISTRESS.stream().anyMatch(t::contains)) distress += 3.5;

            List<String> calming = List.of("feeling better", "helped", "thank you", "relieved", "okay now",
                    "relax", "clearer", "thanks bro", "thanks steffy", "seri da", "purinjuthu");
            if (calming.stream().anyMatch(t::contains)) {
                distress = Math.max(0, distress - 2.5);
                calmness = Math.min(100, calmness + 10);
            } else if (distress > 0) {
                calmness = Math.max(15, calmness - (int) (distress * 3));
            } else {
                calmness = Math.min(90, calmness + 2);
            }
            push(distress);

            long heavy = recent.stream().filter(s -> s >= 2.5).count();
            int sum = counts.values().stream().mapToInt(Integer::intValue).sum();
            if ((recent.size() >= 3 && heavy >= 3) || sum >= 6) advisory = true;
            return new Reading(now, false, advisory);
        }
    }

    // ================================================================ two-line format

    /** One reply split into its action line (may be empty) and words. */
    public record Reply(String action, String words) {
        /** How it is stored for the model's memory: "*action*\nwords". */
        public String forMemory() { return action.isBlank() ? words : "*" + action + "*\n" + words; }
    }

    private static final Pattern STAR = Pattern.compile("\\*([^*]+)\\*");
    private static final Random RNG = new Random();

    /** Enforces the two-line protocol: line 1 = calm physical action, line 2 = dialogue. */
    public static Reply twoLine(String text, Companion c) {
        String t = text == null ? "" : text.strip();
        if (t.isEmpty()) {
            return new Reply(c.male() ? "sits quietly with steady, supportive presence"
                    : "takes a gentle breath, listening with quiet warmth", "I'm right here with you. Take your time.");
        }
        Matcher m = STAR.matcher(t);
        if (m.find()) {
            String action = m.group(1).strip();
            String words = STAR.matcher(t).replaceAll(" ").replaceAll("\\s*\\R\\s*", " ").replaceAll("\\s{2,}", " ").strip();
            if (words.isEmpty()) words = "I'm listening closely.";
            return new Reply(action, words);
        }
        List<String> pool = c.male()
                ? List.of("pauses calmly, leaning forward with steady, protective focus",
                          "takes a slow, measured breath, nodding with quiet understanding",
                          "rests hands gently on the desk, holding patient and grounded space")
                : List.of("takes a gentle breath, holding calm space with tender stillness",
                          "softly leans in, listening with heartfelt and quiet warmth",
                          "offers a compassionate, steady nod, giving you room to breathe");
        return new Reply(pool.get(RNG.nextInt(pool.size())), t.replaceAll("\\s*\\R\\s*", " ").replace("*", "").strip());
    }

    /** While streaming: the action so far and the words so far (stars hidden). */
    public static Reply partial(String raw) {
        String t = raw.stripLeading();
        if (t.startsWith("*")) {
            int end = t.indexOf('*', 1);
            if (end < 0) return new Reply(t.substring(1), "");
            return new Reply(t.substring(1, end).strip(), t.substring(end + 1).replace("*", "").strip());
        }
        return new Reply("", t.replace("*", ""));
    }

    // ================================================================ greeting + offline fallback

    public static Reply greeting(Companion c, String about) {
        String action = c.male() ? "settles in calmly, offering a warm, steady, and welcoming nod"
                : "takes a gentle breath, offering a warm and soothing presence";
        String extra = about != null && !about.isBlank() ? " I have what you told me about yourself in mind." : "";
        return new Reply(action, c.greeting() + extra);
    }

    /** Used when Ollama can't answer: a gentle, hand-written reply (same as the Python version). */
    public static Reply offline(Companion c, String userText, List<String> concerns, boolean crisis, boolean advisory) {
        boolean a = c.male();
        String in = userText.toLowerCase();
        if (crisis) {
            return a ? new Reply("leans forward immediately with steady, unwavering focus and quiet urgency",
                    "Please know you are not alone, bro—your life has immense value. Please call Tele-MANAS at 14416 or KIRAN at 1800-599-0019 right now, or visit our "
                            + CAMPUS_NAME + " at " + CAMPUS_LOCATION + ". I am staying right here with you.")
                    : new Reply("gently reaches forward, holding space with deep, protective care",
                    "You are so precious and not alone, da. Please connect with someone who can truly support you right now: Call Tele-MANAS at 14416 or visit "
                            + CAMPUS_NAME + ". I am right here holding your hand.");
        }
        if (advisory) {
            return a ? new Reply("softly exhales, placing a calm and steady hand on the table",
                    "Bro, you've been carrying a massive amount of pressure across our chats. It takes real strength to handle this, but you don't have to carry it alone. Please speak with our campus counselor or a therapist—meanwhile, take a slow breath, enna aachu?")
                    : new Reply("takes a slow, tender breath, looking at you with gentle concern",
                    "Hey, I can feel how exhausted your heart is after carrying so much stress for days, da. Please consider having a warm chat with our campus counselor or a counselor. You deserve that gentle care—take a deep breath with me.");
        }
        if (concerns.contains("Academic Pressure")) {
            return a ? new Reply("nods steadily, breaking down tension with quiet composure",
                    "Exam and marks tension is so real, bro, but remember your worth is never defined by a single test or grade. Let's break your tasks down into small 20-minute chunks. How is your energy right now?")
                    : new Reply("softly smiles, offering a soothing and compassionate presence",
                    "Aww, college studies can feel so overwhelming at times, da. Please don't be too hard on yourself. Have you had some water or food today? Let's take it one gentle step at a time.");
        }
        if (concerns.contains("Sleep & Fatigue")) {
            return a ? new Reply("sits in quiet stillness, gesturing calmly towards rest",
                    "Sleep deprivation makes every worry feel 10x heavier, bro. Put the screens away, drink a sip of warm water, and let's do the 4-7-8 breathing together. Shall we begin a quick calming cycle?")
                    : new Reply("closes eyes momentarily, demonstrating a slow, soothing exhalation",
                    "Exhaustion makes everything hurt more, da. Try closing your eyes, loosening your shoulders, and taking slow breaths with our breathing guide. Everything can wait until tomorrow.");
        }
        if (List.of("pasikudhu", "pasikithu", "pasi", "hungry", "hunger", "saapdu").stream().anyMatch(in::contains)) {
            return a ? new Reply("pauses thoughtfully, giving a warm and insistent nod",
                    "Bro, first poi edhavadhu saapdu da! Empty stomach-la irundha mind romba confuse aagum. Take a short break, grab a quick snack, apram vandhu chill ah pesalaam. Food comes first!")
                    : new Reply("tilts head with caring warmth and an encouraging smile",
                    "Aiyyo, pasikudha da? Please don't stay hungry! First edhaavadhu nalla saapidunga. Food will give your body energy and calm your mind. Go eat, apram pesalaam okay-va?");
        }
        return a ? new Reply("settles in comfortably, listening with calm, patient stillness",
                "I'm right here listening, bro. Whatever is weighing on your mind, you can lay it out here without any judgment. Tell me more about what's going on.")
                : new Reply("softly leans in, holding a warm and peaceful space for you",
                "I'm listening with all my heart, da. Take your time—there is no rush at all. How have you been feeling deep inside today?");
    }
}
