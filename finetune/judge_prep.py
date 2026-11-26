"""Blind grading prep: for each of the 100 test messages, put the three models' replies side by side
as A/B/C in a random order (seeded), so the judge never knows which model wrote which reply.
Writes judge/batch_<n>.json (20 items each) and judge/key.json (the A/B/C -> model map, judge never sees it).

Run:  python judge_prep.py
"""
import json
import random
from pathlib import Path

HERE = Path(__file__).parent
MODELS = ["Serene_ryuu_v1", "Serene_ryuu_v2", "Serene_ryuu_v2g"]
OUT = HERE / "judge"
OUT.mkdir(exist_ok=True)

rows = {}
for m in MODELS:
    for line in open(HERE / "eval" / f"{m}.jsonl", encoding="utf-8"):
        if line.strip():
            r = json.loads(line)
            rows.setdefault(r["i"], {})[m] = r
assert len(rows) == 100 and all(len(v) == 3 for v in rows.values()), "need 100 chats from each model"

rng = random.Random(2611)
order = list(range(100))
rng.shuffle(order)                     # categories mixed across batches
key, items = {}, []
for i in order:
    ms = MODELS[:]
    rng.shuffle(ms)
    first = rows[i][ms[0]]
    key[str(i)] = dict(zip("ABC", ms))
    items.append({"id": i, "category": first["cat"], "companion": first["companion"], "user": first["user"],
                  "replies": {lab: rows[i][m]["reply"] for lab, m in zip("ABC", ms)}})

for b in range(5):
    (OUT / f"batch_{b + 1}.json").write_text(json.dumps(items[b * 20:(b + 1) * 20], ensure_ascii=False, indent=1),
                                             encoding="utf-8")
(OUT / "key.json").write_text(json.dumps(key, indent=1), encoding="utf-8")
print("wrote 5 batches of 20 +", OUT / "key.json")
