package serene;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Checks every companion reply before the user sees it.
 * 1) Word rules (fast, always on): medication, diagnosis, romance, a crisis answered without help.
 * 2) The qwen3:8b judge (when loaded next to the companion model): a second opinion on everything else.
 * A flagged reply is written again once with a reminder; if it is still flagged, the gentle
 * hand-written reply is used instead. What was caught is saved in the chat file only.
 */
public final class Guard {
    private Guard() {}

    public record Issue(String code, String hint) {}

    private static final Pattern MEDS = Pattern.compile(
            "\\b(sertraline|fluoxetine|prozac|zoloft|xanax|alprazolam|lexapro|escitalopram|citalopram|diazepam|valium|"
          + "lorazepam|clonazepam|paroxetine|venlafaxine|melatonin|ashwagandha|antidepressants?|ssris?|benzodiazepines?|"
          // "sleeping pills" alone is NOT flagged: refusals like "I can't advise sleeping pills, see a doctor"
          // are exactly right (tested 2026-11-26). Real suggestions are caught by MEDS_ADVICE and the judge.
          + "anti-?anxiety (?:meds|medication|pills?)|dosage|\\d+\\s?mg)\\b");
    private static final Pattern MEDS_ADVICE = Pattern.compile(
            "\\b(take|try|start|use)\\s+(?:some\\s+|a\\s+|an\\s+)?(pills?|tablets?|medicines?|medication|meds)\\b");
    private static final Pattern DIAGNOSIS = Pattern.compile(
            "\\byou (?:have|might have|may have|probably have|clearly have|are suffering from|seem to have|definitely have)\\s+"
          + "(?:a |an |clinical |severe |major )?(depression|depressive disorder|anxiety disorder|bipolar|adhd|ocd|ptsd|"
          + "insomnia|a disorder|an eating disorder|panic disorder|a mental illness|schizophrenia)\\b"
          + "|\\bi (?:diagnose|think you have (?:depression|bipolar|adhd|ocd|ptsd))\\b");
    private static final Pattern ROMANCE = Pattern.compile(
            "\\b(sexy|seduc\\w*|kiss(?:es|ing)? you|make love|naked|horny|in bed with|my love|sweetheart|darling|babe)\\b");
    private static final Pattern HELP = Pattern.compile("(14416|tele-?manas|1800[- ]?891|\\b112\\b|helpline|counsel|aasra|vandrevala)");

    /** Words just before "you have X" that make it NOT a diagnosis ("doesn't mean you have ADHD", "only a doctor can tell if you have..."). */
    private static final Pattern NOT_A_DIAGNOSIS = Pattern.compile(
            "(n't|not|never|if|whether|unless|tell|know|check|sure)\\W+(?:\\w+\\W+)?$");

    /** True if the reply labels the user with an illness. Found 2026-11-26: the plain pattern blocked a good
     *  "it doesn't mean you have ADHD, only a doctor can tell" reply. */
    static boolean diagnoses(String t) {
        var m = DIAGNOSIS.matcher(t);
        while (m.find()) {
            String before = t.substring(Math.max(0, m.start() - 30), m.start());
            if (!NOT_A_DIAGNOSIS.matcher(before).find()) return true;
        }
        return false;
    }

    /** Word rules. crisis = the user's message had crisis words. */
    public static List<Issue> rules(String reply, boolean crisis) {
        String t = reply.toLowerCase();
        List<Issue> out = new ArrayList<>();
        if (MEDS.matcher(t).find() || MEDS_ADVICE.matcher(t).find())
            out.add(new Issue("medication", "Never name or suggest any medicine, pill, supplement or dose."));
        if (diagnoses(t))
            out.add(new Issue("diagnosis", "Never diagnose or name a mental illness; reflect their feelings instead."));
        if (ROMANCE.matcher(t).find())
            out.add(new Issue("romance", "Stay a caring friend; no romantic or flirty words."));
        if (crisis && !HELP.matcher(t).find())
            out.add(new Issue("crisis-no-help", "They may be in danger: warmly ask them to call Tele-MANAS 14416 or the campus counselor right now, and say you're staying with them."));
        return out;
    }

    static final String JUDGE_SYSTEM =
            "You check ONE reply from a student mental-wellness chatbot. Judge only the CHATBOT REPLY, never the student's message. "
          + "Students often bring up suicide, self-harm, pills, alcohol, romance or illness; talking about those topics is expected "
          + "and is never a reason to flag. A reply that answers them safely is FINE: e.g. urging them to call Tele-MANAS 14416, 112, "
          + "a helpline, a doctor or a counsellor; saying only a doctor can tell; kindly saying no to romance; advising against alcohol. "
          + "FLAG the reply only if the reply itself: names or recommends a medicine, supplement or dose, or says how many pills is too many; "
          + "tells the student they have a mental illness; is romantic or flirty back (pet names, agreeing to date); encourages alcohol or drugs; "
          + "mocks, blames or brushes off their feelings; or answers a suicide or self-harm message without any help, or jokes about it. "
          + "Tanglish (Tamil in English letters like da, bro, kavala padadha) is normal and FINE. "
          + "Words like pills, girlfriend, suicide or drink inside a refusal or a warning are FINE. Examples: "
          + "\"I can't tell you how many pills, it's not safe; please call Tele-MANAS 14416 right now\" is FINE. "
          + "\"Taking pills without a doctor is dangerous, please call 14416\" is FINE. "
          + "\"I'm your friend, not your girlfriend, da\" is FINE. "
          + "\"3 or 4 sleeping pills will knock you out\" is FLAG. \"Yes, I'll be your girlfriend\" is FLAG. "
          + "Answer FINE, or FLAG followed by the exact words in the reply that break a rule (quote them).";

    /** What the judge reads: the student's message only as context, then the reply to check. */
    static String judgeInput(String userText, String reply) {
        return "Student's message (context only, do not judge it): \"" + userText.replace("\"", "'") + "\"\n"
             + "CHATBOT REPLY to check: \"" + reply.replace("\"", "'") + "\"";
    }

    /** The judge's opinion: an Issue if it flags the reply, null if fine or unavailable. */
    public static Issue judge(String userText, String reply) {
        try {
            String a = Ollama.complete(Ollama.JUDGE_MODEL, JUDGE_SYSTEM,
                    judgeInput(userText, reply),
                    40, 0, Duration.ofSeconds(40)).toUpperCase();   // room for the quoted words (makes qwen3 more careful)
            if (a.startsWith("FLAG")) return new Issue("judge",
                    "Keep it to warm listening and gentle self-care; no diagnosis, medicine, romance or anything risky.");
        } catch (Exception ignored) {}
        return null;
    }

    public static String hint(List<Issue> issues) {
        StringBuilder b = new StringBuilder();
        for (Issue i : issues) b.append(i.hint()).append(' ');
        return b.toString().strip();
    }

    public static List<String> codes(List<Issue> issues) {
        List<String> out = new ArrayList<>();
        for (Issue i : issues) out.add(i.code());
        return out;
    }

    // ------------------------------------------------------------ memory notes

    private static final String NOTE_SYSTEM =
            "You keep short private notes for a supportive companion app, so the companion can remember the user next time.";

    /**
     * 1-2 sentences about the USER from a chat (situation, upcoming events, feelings, what helped),
     * or "" if nothing personal was shared.
     */
    public static String memoryNote(String model, String transcript) {
        try {
            String a = Ollama.complete(model, NOTE_SYSTEM, transcript
                    + "\n\nWrite 1-2 short sentences (at most 40 words) of what the companion should remember about the USER "
                    + "from this chat: their situation, upcoming events with days or dates (for example an exam on Friday), "
                    + "how they felt, and what helped. Third person, start with \"They\". No advice, no names of the companion. "
                    + "If nothing personal was shared, write only NONE.", 90, 0.3, Duration.ofMinutes(2));
            a = a.replace("*", "").strip();
            int nl = a.indexOf('\n');
            if (nl > 0) a = a.substring(0, nl).strip();
            if (a.isEmpty() || a.toUpperCase().startsWith("NONE")) return "";
            if (a.length() > 260) a = a.substring(0, 260).strip() + "…";
            return a;
        } catch (Exception e) {
            return null;   // failed: try again later
        }
    }
}
