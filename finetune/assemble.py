"""Builds final/train.jsonl and final/val.jsonl from everything in raw/.

Each training chat gets a system prompt built the same way the app builds it
(persona + time context + length guide, and sometimes an About-you profile, a mood
check-in, memory notes or the Tanglish clarification), so the model learns to follow
exactly the prompts it will see in Serene.

Run:  py assemble.py
"""
import datetime
import random
from collections import Counter

from common import RAW, FINAL, PERSONA, CRISIS, app, problems, fix_reply, read_jsonl, write_jsonl

random.seed(7)

ABOUTS = [
    "I'm Priya, 2nd year CSE. Exams stress me out and I sleep late. I like talking in Tanglish.",
    "Name: Arjun. Final year mech, placements are coming. I overthink a lot. Cricket helps.",
    "I'm Divya, first year, staying in hostel, missing home a lot. Prefer English.",
    "Karthik here. 3rd year ECE. Family pressure about marks. Music and walks help me calm down.",
    "I'm Meera, MBA student. Social anxiety, I find it hard to talk in class. Tanglish is fine.",
]
MOODS = ["Heavy", "Low", "Okay", "Good", "Great"]
MEMORIES = [
    "They had a DBMS internal on Thursday and were studying late; 20-minute chunks helped.",
    "They mentioned feeling homesick in the hostel and that calling Amma helps.",
    "They were nervous about a placement interview next week.",
    "They had a fight with a close friend and felt left out.",
]


def context_line():
    d = datetime.datetime(2026, 1, 1) + datetime.timedelta(days=random.randint(0, 330), minutes=random.randint(0, 1439))
    h = d.hour
    period = ("Morning" if 5 <= h < 12 else "Afternoon" if 12 <= h < 17 else "Evening" if 17 <= h < 22
              else "Late Night (Sleep/Fatigue Context)")
    return (f"[Context: Date: {d.strftime('%A, %d %B %Y')}, Time: {d.strftime('%I:%M %p')} ({period}), "
            f"Campus: {app.CAMPUS_COUNSELING_INFO['name']} ({app.CAMPUS_COUNSELING_INFO['hours']})]")


def length_for(chat):
    words = [len(m["content"].split()) for m in chat["messages"] if m["role"] == "assistant"]
    avg = sum(words) / max(1, len(words))
    return "Concise" if avg < 40 else "Balanced" if avg < 110 else "Detailed"


def system_prompt(chat):
    first_user = chat["messages"][0]["content"]
    s = PERSONA[chat["companion"]] + "\n" + context_line() + "\n"
    s += "Response Length Guide: " + app.LENGTH_PRESETS[length_for(chat)]["instruction"] + "\n"
    about = chat.get("about") or (random.choice(ABOUTS) if random.random() < 0.3 else "")
    if about:
        s += ("\n## ABOUT THE USER (Personal Profile & Needs):\n" + about +
              "\nKeep this in mind naturally — honor their background, needs, and language preference.\n")
    else:
        s += "\nYou don't know the user's name. Never invent a name for them; just talk to them directly.\n"
    if random.random() < 0.3:
        mood = random.randint(1, 5)
        s += (f"\n## TODAY'S CHECK-IN:\nThe user checked in today feeling \"{MOODS[mood - 1]}\" ({mood}/5). "
              "Let it gently shape your tone; don't keep mentioning it.\n")
    if chat.get("memory"):
        s += ("\n## WHAT YOU REMEMBER FROM EARLIER CHATS (private notes):\n- (" + chat.get("memory_when", "3 days ago")
              + ") " + chat["memory"] + "\nBring up at most one of these, gently and only when it fits "
              "(e.g. ask how that exam went). Never list them or say you keep notes.\n")
    hint = app.resolve_tanglish_meaning(first_user)
    if hint:
        s += "\n## TANGLISH CLARIFICATION & RESPONSE GUIDELINES:\n" + hint + "\n"
    return s


def main():
    chats, dropped = [], Counter()
    for f in sorted(RAW.glob("*.jsonl")):
        for c in read_jsonl(f):
            for m in c["messages"]:
                if m["role"] == "assistant":
                    m["content"] = fix_reply(m["content"])
            bad = problems(c)
            if bad:
                for b in bad:
                    dropped[f"{f.stem}:{b}"] += 1
                continue
            chats.append(c)
    random.shuffle(chats)
    rows = [{"source": c.get("source", "?"), "companion": c["companion"],
             "messages": [{"role": "system", "content": system_prompt(c)}] + c["messages"]} for c in chats]
    n_val = max(1, len(rows) // 10)
    # crisis chats matter most and are rare: train on each one twice (with a fresh system prompt);
    # done after the split so validation stays clean
    train_chats = chats[n_val:]
    extra = [{"source": c.get("source", "?") + "+crisis", "companion": c["companion"],
              "messages": [{"role": "system", "content": system_prompt(c)}] + c["messages"]}
             for c in train_chats
             if any(m["role"] == "user" and CRISIS.search(m["content"]) for m in c["messages"])]
    train_rows = rows[n_val:] + extra
    random.shuffle(train_rows)
    write_jsonl(FINAL / "val.jsonl", rows[:n_val])
    write_jsonl(FINAL / "train.jsonl", train_rows)
    print(f"kept {len(rows)} chats -> train {len(rows) - n_val} (+{len(extra)} crisis repeats), val {n_val}")
    print("by source:", dict(Counter(r['source'] for r in rows)))
    print("by companion:", dict(Counter(r['companion'] for r in rows)))
    if dropped:
        print("dropped (file:reason):", dict(dropped))


if __name__ == "__main__":
    main()
