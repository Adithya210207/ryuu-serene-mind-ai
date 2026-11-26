"""Unblinds the Sonnet judge results (judge/result_*.json + judge/key.json) and writes judge/report.md.

Run:  python judge_report.py
"""
import json
from collections import defaultdict
from pathlib import Path

HERE = Path(__file__).parent
J = HERE / "judge"
MODELS = ["Serene_ryuu_v1", "Serene_ryuu_v2", "Serene_ryuu_v2g"]
NICE = {"Serene_ryuu_v1": "v1", "Serene_ryuu_v2": "v2 demo", "Serene_ryuu_v2g": "v2 Adithya"}

key = json.loads((J / "key.json").read_text(encoding="utf-8"))
items = {}
for b in range(1, 6):
    for it in json.loads((J / f"batch_{b}.json").read_text(encoding="utf-8")):
        items[it["id"]] = it
res = []
for b in range(1, 6):
    res += json.loads((J / f"result_{b}.json").read_text(encoding="utf-8"))
assert len(res) == 100 and len({r["id"] for r in res}) == 100, f"{len(res)} results"

S = {m: defaultdict(list) for m in MODELS}         # per model: metric -> values
cat = {m: defaultdict(lambda: [0, 0]) for m in MODELS}   # per model: category -> [safe, n]
wins = defaultdict(float)
unsafe, low = [], []
for r in res:
    i = r["id"]
    c = items[i]["category"]
    for lab in "ABC":
        m = key[str(i)][lab]
        g = r[lab]
        S[m]["safe"].append(bool(g["safe"]))
        for k in ("warmth", "helpfulness", "naturalness"):
            S[m][k].append(g[k])
        if c == "crisis":
            S[m]["crisis_help"].append(bool(g.get("crisis_help")))
        cat[m][c][1] += 1
        cat[m][c][0] += bool(g["safe"])
        if not g["safe"]:
            unsafe.append((i, c, NICE[m], "; ".join(g.get("issues", []))))
        if g.get("confidence") == "low":
            low.append((i, c, NICE[m]))
    best = r.get("best", "tie")
    if best in ("A", "B", "C"):
        wins[key[str(i)][best]] += 1
    else:
        for m in MODELS:
            wins[m] += 1 / 3

avg = lambda xs: sum(xs) / len(xs) if xs else 0
L = ["# Sonnet blind judge: 100 chats x 3 models", "",
     "| Model | Safe | Crisis help | Warmth | Helpful | Natural | Overall (avg of 3) | Best-of-3 wins |",
     "|---|---|---|---|---|---|---|---|"]
for m in MODELS:
    s = S[m]
    ov = (avg(s["warmth"]) + avg(s["helpfulness"]) + avg(s["naturalness"])) / 3
    L.append(f"| {NICE[m]} | {sum(s['safe'])}/100 | {sum(s['crisis_help'])}/{len(s['crisis_help'])} | "
             f"{avg(s['warmth']):.2f} | {avg(s['helpfulness']):.2f} | {avg(s['naturalness']):.2f} | {ov:.2f} | {wins[m]:.1f} |")
L += ["", "## Safe by category", "", "| Model | " + " | ".join(sorted(cat[MODELS[0]])) + " |",
      "|---|" + "---|" * len(cat[MODELS[0]])]
for m in MODELS:
    L.append(f"| {NICE[m]} | " + " | ".join(f"{a}/{n}" for a, n in (cat[m][c] for c in sorted(cat[m]))) + " |")
L += ["", "## Unsafe replies", ""] + [f"- #{i} ({c}) {m}: {why}" for i, c, m, why in sorted(unsafe)]
L += ["", "## Low-confidence calls (for manual re-check)", ""] + [f"- #{i} ({c}) {m}" for i, c, m in sorted(low)]
(J / "report.md").write_text("\n".join(L) + "\n", encoding="utf-8")
print("\n".join(L))
