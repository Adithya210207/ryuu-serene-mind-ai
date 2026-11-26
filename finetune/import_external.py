"""Reads the answers pasted from ChatGPT / Gemini (pasted/<source>_<n>.txt) into raw/<source>.jsonl.
Chats that break the rules (format, medicine, diagnosis, romance, crisis without help) are reported and skipped.

Run:  py import_external.py
"""
import re
from collections import Counter

from common import HERE, RAW, problems, fix_reply, write_jsonl

HEAD = re.compile(r"^(?:#{1,4}\s*)*CHAT\s*\d+\s*\|\s*(ALPHA|STEFFY)", re.I | re.M)
TURN = re.compile(r"^\s*\**(STUDENT|ALPHA|STEFFY)\**\s*:\s*", re.I | re.M)


def parse(text, source):
    chats = []
    heads = list(HEAD.finditer(text))
    for i, h in enumerate(heads):
        comp = h.group(1).lower()
        body = text[h.end(): heads[i + 1].start() if i + 1 < len(heads) else len(text)]
        parts = TURN.split(body)
        msgs = []
        for k in range(1, len(parts) - 1, 2):
            who, said = parts[k].upper(), parts[k + 1].strip()
            if not said:
                continue
            if who == "STUDENT":
                msgs.append({"role": "user", "content": " ".join(said.split())})
            else:
                msgs.append({"role": "assistant", "content": fix_reply(said)})
        chats.append({"companion": comp, "source": source, "messages": msgs})
    return chats


def main():
    pasted = HERE / "pasted"
    for source in ("chatgpt", "gemini"):
        rows, bad = [], Counter()
        for f in sorted(pasted.glob(f"{source}_*.txt")):
            got = parse(f.read_text(encoding="utf-8"), source)
            kept = 0
            for c in got:
                p = problems(c)
                if p:
                    for x in p:
                        bad[x] += 1
                    continue
                rows.append(c)
                kept += 1
            print(f"{f.name}: {kept}/{len(got)} kept")
        if rows or bad:
            write_jsonl(RAW / f"{source}.jsonl", rows)
            print(f"{source}: {len(rows)} chats -> raw/{source}.jsonl", ("skipped: " + str(dict(bad))) if bad else "")


if __name__ == "__main__":
    main()
