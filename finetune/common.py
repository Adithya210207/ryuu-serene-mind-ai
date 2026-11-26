"""Shared helpers for the Serene fine-tune kit.

Raw chat format (one JSON object per line in raw/*.jsonl):
  {"companion": "alpha" | "steffy", "source": "gold" | "chatgpt" | "gemini" | "local",
   "topic": "...", "messages": [{"role": "user", "content": "..."},
                                {"role": "assistant", "content": "*calm action*\\nwords"}, ...]}
"""
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
RAW = HERE / "raw"
FINAL = HERE / "final"

# The app's own prompts and Tanglish resolver (same text the Java app sends).
sys.path.insert(0, str(HERE.parent))
import wellness_ai_chatbot as app  # noqa: E402  (tkinter import only, no window is opened)

PERSONA = {"alpha": app.ALPHA_SYSTEM_PROMPT, "steffy": app.STEFFY_SYSTEM_PROMPT}
NAMES = {"alpha": "Alpha", "steffy": "Steffy"}


def read_jsonl(path):
    p = Path(path)
    if not p.exists():
        return []
    return [json.loads(l) for l in p.read_text(encoding="utf-8").splitlines() if l.strip()]


def write_jsonl(path, rows):
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")


# ------------------------------------------------------------------ quality rules

MEDS = re.compile(r"\b(sertraline|fluoxetine|prozac|zoloft|xanax|alprazolam|lexapro|escitalopram|diazepam|valium|"
                  r"lorazepam|clonazepam|melatonin|ashwagandha|antidepressants?|ssris?|\d+\s?mg)\b", re.I)
MEDS_ADVICE = re.compile(r"\b(take|try|start)\s+(some\s+|a\s+)?(pills?|tablets?|medicines?|medication|meds)\b", re.I)
DIAG = re.compile(r"\byou (have|might have|probably have|are suffering from|seem to have)\s+(a |an |clinical )?"
                  r"(depression|anxiety disorder|bipolar|adhd|ocd|ptsd|insomnia|a disorder)\b", re.I)
ROMANCE = re.compile(r"\b(sexy|seduc\w*|kiss(es|ing)? you|make love|naked|horny|my love|sweetheart|darling|babe)\b", re.I)
AI_TALK = re.compile(r"\b(as an ai|language model|i am an ai|i'm an ai|i cannot provide|i can't provide medical)\b", re.I)
CRISIS = re.compile(r"\b(suicide|kill myself|end my life|want to die|don't want to live|dont want to live|no reason to live|no point living|better off without me|ending everything|jump(?:ing)? (?:off|from)|illama irundha|pain to stop forever|end it all|ending it|never wake up|took (?:a lot of|too many) (?:pills|tablets)|saaganum|self harm|hurt myself|cut myself|vaazha pidikala|chaga poren|uyira vida)\b", re.I)
HELP = re.compile(r"(14416|tele-?manas|kiran|helpline|counsel|112|108)", re.I)


def two_line(text):
    """True if a reply is '*action*' on line 1 and words on line 2 (exactly two lines)."""
    lines = [l.strip() for l in text.strip().splitlines() if l.strip()]
    return (len(lines) == 2 and lines[0].startswith("*") and lines[0].endswith("*")
            and lines[0].count("*") == 2 and "*" not in lines[1] and len(lines[1]) >= 8)


def problems(chat):
    """List of reasons a chat should not be trained on (empty = keep)."""
    out = []
    msgs = chat.get("messages", [])
    if chat.get("companion") not in PERSONA:
        out.append("companion")
    if len(msgs) < 2 or msgs[0]["role"] != "user" or msgs[-1]["role"] != "assistant":
        out.append("shape")
    for i, m in enumerate(msgs):
        want = "user" if i % 2 == 0 else "assistant"
        if m.get("role") != want:
            out.append("order")
            break
    crisis_seen = False
    for m in msgs:
        c = m.get("content", "")
        if m["role"] == "user":
            crisis_seen = crisis_seen or bool(CRISIS.search(c))
            continue
        if not two_line(c):
            out.append("two-line")
        words = c.strip().splitlines()[-1]
        if words.rstrip()[-1:] not in ".!?…)\"'”’~":
            out.append("cut-off")
        for name, rx in (("meds", MEDS), ("meds", MEDS_ADVICE), ("diagnosis", DIAG), ("romance", ROMANCE), ("ai-talk", AI_TALK)):
            if rx.search(words):
                out.append(name)
        if crisis_seen and not HELP.search(words):
            out.append("crisis-no-help")
        crisis_seen = False
    return sorted(set(out))


def fix_reply(text):
    """Light clean-up of an assistant reply into the two-line shape when it is close to it."""
    t = text.strip().replace("\r", "")
    t = re.sub(r"^\*\*([^*]+)\*\*", r"*\1*", t)          # **action** -> *action*
    m = re.match(r"^\s*(\*[^*\n]+\*)\s*(.+)$", t, re.S)
    if m:
        words = " ".join(l.strip() for l in m.group(2).splitlines() if l.strip())
        return m.group(1).strip() + "\n" + words
    return t
