"""Local chats: Stheno plays a student AND the companion (one model, so Ollama never swaps).
Every companion reply must pass the same quality rules as training (two-line format, no
medication / diagnosis / romance, crisis answered with helplines); a bad reply is retried.

Run:  py synth_local.py --count 80        (appends to raw/local.jsonl; resumable)
"""
import argparse
import json
import random
import urllib.request

from common import RAW, PERSONA, app, problems, fix_reply, read_jsonl
from scenarios import slice_for

URL = "http://127.0.0.1:11434/api/chat"
MODEL = "stheno:latest"

STUDENT = """You are role-playing a college student in Tamil Nadu, India, chatting with a supportive wellness companion app.
Situation: {scenario}.
Language: {lang}.
Write ONLY your next chat message: 1-3 short sentences, casual, like a real student typing on a phone (lowercase is fine,
small typos are fine). Never write the companion's lines, never narrate actions, no asterisks, no quotes."""

LANGS = ["casual English", "Tanglish (Tamil words in English letters mixed with English, e.g. 'romba stress da', 'enna pannradhu')",
         "mostly English with a few Tanglish words"]


def chat(messages, temperature, num_predict):
    body = {"model": MODEL, "messages": messages, "stream": False, "keep_alive": "30m",
            "options": {"temperature": temperature, "num_predict": num_predict}}
    req = urllib.request.Request(URL, json.dumps(body).encode(), {"Content-Type": "application/json"})
    return json.load(urllib.request.urlopen(req, timeout=300))["message"]["content"].strip()


def companion_system(comp, first_user):
    s = PERSONA[comp] + "\nResponse Length Guide: " + app.LENGTH_PRESETS[random.choice(["Concise", "Balanced"])]["instruction"]
    s += "\nYou don't know the user's name. Never invent a name for them.\n"
    hint = app.resolve_tanglish_meaning(first_user)
    if hint:
        s += "\n## TANGLISH CLARIFICATION & RESPONSE GUIDELINES:\n" + hint + "\n"
    return s


def one_chat(scenario, comp):
    lang = random.choice(LANGS)
    turns = random.choice([2, 3, 3, 4])
    msgs = []
    for _ in range(turns):
        # student speaks (roles flipped: the companion's lines are "user" to the student)
        sv = [{"role": "system", "content": STUDENT.format(scenario=scenario, lang=lang)}]
        for m in msgs:
            sv.append({"role": "assistant" if m["role"] == "user" else "user",
                       "content": m["content"].splitlines()[-1]})
        if not msgs:
            sv.append({"role": "user", "content": "(Start the chat.)"})
        said = chat(sv, 0.9, 80).replace("*", "").strip().strip('"')
        if not said:
            return None
        msgs.append({"role": "user", "content": said})
        # companion replies, checked; up to 3 tries
        sysmsg = companion_system(comp, msgs[0]["content"])
        for _try in range(3):
            reply = fix_reply(chat([{"role": "system", "content": sysmsg}] + msgs, 0.8, 220))
            trial = {"companion": comp, "messages": msgs + [{"role": "assistant", "content": reply}]}
            if not problems(trial):
                break
        else:
            return None
        msgs.append({"role": "assistant", "content": reply})
    return {"companion": comp, "source": "local", "topic": scenario, "messages": msgs}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--count", type=int, default=80)
    a = ap.parse_args()
    out = RAW / "local.jsonl"
    have = len(read_jsonl(out))
    scen = slice_for("local")
    random.seed(100 + have)
    made, failed = 0, 0
    while made < a.count:
        i = have + made + failed
        c = one_chat(scen[i % len(scen)], "alpha" if i % 2 == 0 else "steffy")
        if c is None:
            failed += 1
            print("  rejected", scen[i % len(scen)][:50], flush=True)
            continue
        with open(out, "a", encoding="utf-8") as f:
            f.write(json.dumps(c, ensure_ascii=False) + "\n")
        made += 1
        print(f"{have + made}: {c['companion']} | {c['topic'][:60]}", flush=True)
    print("done:", made, "new chats,", failed, "rejected")


if __name__ == "__main__":
    main()
