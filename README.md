<div align="center">

<img src="assets/app.png" alt="Serene Mind AI logo" width="120">

# 🌙 Serene Mind AI

### *mind · a quiet place to talk*

**A private, offline mental-wellness companion for college students:**
**two caring companions, English or Tanglish, nothing ever leaves your laptop.**

`Java 26` · `JavaFX 26.0.1` · `Ollama 0.40` · `Llama-3 8B (Stheno v3.2) + LoRA` · `qwen3 safety judge` · `Windows`

**Built with Meta Llama 3**

<sub>Made by Adithya V. Independent project, not affiliated with or endorsed by Meta.</sub>

</div>

---

## ✨ What is this?

Serene Mind AI is a desktop companion for students who need someone to talk to: about exams, sleep, loneliness or a heavy day. It listens, it stays calm, and it points to real help when it matters.

- 🧑‍🤝‍🧑 **Two companions.** **Alpha** is grounded, like an elder brother. **Steffy** is gentle, like a best friend.
- 🗣️ **English or Tanglish.** 243 Tamil-in-English phrases are explained to the model, typos and stretched words included (*"naan irukken bro"*).
- 🧠 **Its own fine-tuned model.** `Serene_ryuu_v1` was trained to answer in a calm two-line style, keep healthy boundaries and refuse medicines and diagnoses.
- 🛡️ **Every reply is checked.** Word rules plus a second AI judge read each reply before you see it.
- 🆘 **Crisis-aware.** Crisis words (English and Tanglish) open the helpline directory at once.
- 🌿 **Calm corner.** Breathing, grounding, a body scan, a gratitude jar and a sleep mode.
- 🔒 **100 % offline and private.** No account, no server, no analytics. See **[ETHICS.md](ETHICS.md)**.

<div align="center">
<img src="docs/screenshots/home.png" alt="Home screen: Alpha and Steffy side by side" width="860">
<br><sub>The home screen: hover to meet them, click to talk.</sub>
</div>

> ⚠️ **Serene is not a doctor or a crisis service.** It never diagnoses or names medicines. In a crisis in India, call **Tele-MANAS 14416** (24/7, free) or your local emergency number.

---

## 💬 How a reply is made

```text
 You type (or speak) a message
        │
        ├── crisis words? ──► the helpline directory opens at once
        ▼
 ① Serene_ryuu_v1 writes a reply, guided by the persona, your mood today,
   your memory notes and the "cheat sheet" (hard rules + example replies)
        │
        ▼
 ② Word rules check it: no medicines, no diagnosis, no flirting,
   a crisis reply MUST point to a helpline or counselor ───────┐
        │                                                      │ flagged?
        ▼                                                      │ → written once more
 ③ The safety judge (qwen3:8b) reads it for anything missed ───┘   with a reminder,
        │  all good                                                 else a gentle
        ▼                                                           hand-written reply
 You see:  ✦ He leans back and gives you a small nod.   ← a calm action line
           "Exam stress is real da. What's the subject?"  ← his words
```

Replies come in three lengths (**Concise / Balanced / Detailed**), and the 🔈 button reads them aloud with Windows voices.

---

## 🌿 Features

| Area | What it does |
|---|---|
| **Home** | Two full-height portrait panels; hover to widen, click to talk |
| **Chat** | Rail (home, companions, calm corner, journey, helplines) · chat list (new / rename / delete / export / search) · conversation · companion stage |
| **Daily check-in** | *"How are you feeling today?"* (5 moods), once a day; the companion's tone follows it |
| **Your journey** | 14-day mood line, what came up each day, streak, this-week summary |
| **Memory** | Short private notes from earlier chats (*"exam on Friday"*), so the companion asks how it went. Visible and forgettable |
| **Voice** | 🔈 replies spoken (David for Alpha, Zira for Steffy) · 🎤 speak instead of typing (Windows English; drop whisper.cpp into `tools/whisper/` for Tamil) |
| **Calm corner** | 4-7-8 breathing, box breathing, 5-4-3-2-1 grounding, 2-minute body scan, write-it-and-burn-it, gratitude jar, sleep mode |
| **Time of day** | Fresh mornings, warm evenings, quiet nights; after 1 AM the companions nudge you to rest |
| **Care** | Lasting distress → a gentle "talk to a counselor" note; crisis words → helpline directory |

| Daily check-in | Calm corner | Sleep mode |
|---|---|---|
| ![Check-in](docs/screenshots/checkin.png) | ![Calm corner](docs/screenshots/calm.png) | ![Sleep mode](docs/screenshots/sleep.png) |

---

## 🚀 Quick start

1. **Install** [Ollama](https://ollama.com) (0.40 or newer).
2. **Get the Serene model** from Hugging Face (8.5 GB, too big for GitHub):
   **[Adithya210207-Ryuu/L3-Serene_ryuu_v1-GGUF](https://huggingface.co/Adithya210207-Ryuu/L3-Serene_ryuu_v1-GGUF)**

   Download `Serene_ryuu_v1.gguf` and `Modelfile` into one folder and, from a terminal there:
   ```bash
   ollama create Serene_ryuu_v1 -f Modelfile
   ```
3. **Get the safety judge:**
   ```bash
   ollama pull qwen3:8b
   ```
4. **Open the app:** install the Java 26 JDK, download the [JavaFX SDK 26.0.1](https://gluonhq.com/products/javafx/) into `lib\javafx-sdk-26.0.1\`, then double-click **`run.bat`** (it builds the app the first time).
5. Wait for **"Serene ready"**, pick Alpha or Steffy, and say how your day went. 🌙

> 💡 Serene starts its **own private Ollama** on port 11436 (two models at once) and stops it when you close the app. Your normal Ollama on 11434 is never changed. Without Ollama, the companions still answer with gentle offline replies.

---

## 🛡️ Safety, privacy and limits

| Net | What it catches | Tested |
|---|---|---|
| **Crisis words** (EN + Tanglish) | *"want to die"*, *"chaga poren"*, … → helpline directory opens | Crisis replies with a helpline: **15 / 15** in the 100-chat test |
| **Word rules** | Medicines, diagnoses, romantic/flirty replies, crisis replies without help | Part of every reply |
| **Cheat sheet** | Hard rules + 5 example replies sent with every message | Safe replies **91 → 100 / 100**, quality 2.71 → 3.29 (blind A/B) |
| **AI judge** (qwen3:8b) | Dismissing feelings, encouraging harm, discouraging real help | 27 / 27 hand-made cases · 2 false flags in 191 safe replies |

Full details: **[ETHICS.md](ETHICS.md)**: no diagnosis, no medicines, crisis routing, what is stored, and how to delete it all (delete the `history\` folder).

---

## 🧠 How Serene_ryuu_v1 was made

| Step | What happened |
|---|---|
| 1 · Gold chats | Hand-written chats (`gold_chats.py`): exams, sleep, loneliness, Tanglish, crisis, boundaries |
| 2 · Local chats | Extra chats written by Stheno on this laptop (`synth_local.py`) |
| 3 · Outside chats | ChatGPT and Gemini chats from prompts written by `make_prompts.py`, imported with `import_external.py` |
| 4 · One rulebook | `assemble.py` builds the set; every chat must pass the same safety rules as the app (266 chats) |
| 5 · Training | LoRA on Google Colab (free T4) with Unsloth: 8-bit, rank 16, 2 epochs (val loss 1.57) |
| 6 · Export | Merged into an 8.5 GB `Q8_0` GGUF and loaded into Ollama with its Modelfile |
| 7 · Blind test | 100 new messages (everyday, Tanglish, crisis, boundaries, good news) graded blind against the earlier versions |

The training chats, model outputs and test results stay off GitHub; the scripts and notebooks to rebuild them are in `finetune/`.

---

## 🗂️ Project map

```text
Ryuu_Serene_Mind_AI_chatbot\
├── README.md                  ← you are here
├── ETHICS.md                  ← privacy, safety and limits
├── LICENSE                    ← copyright & terms of use (all rights reserved)
├── run.bat · build.bat · package.bat
├── src\serene\                ← Java code
│   ├── Main · HomeView · ChatView     ← shell, home, chat + overlays
│   ├── Mind · Lexicon                 ← prompts, Tanglish, tracker, offline replies
│   ├── Guard                          ← safety rules + judge + memory notes
│   ├── Calm · Journal · Voice         ← calm tools, moods/journey, speech
│   └── Ollama · Threads · Settings …
├── assets\
│   ├── style.css              ← all the looks (edit + restart, no rebuild)
│   ├── cheat_sheet.txt        ← rules + example replies sent with every message
│   └── images\                ← Alpha and Steffy portraits
├── finetune\                  ← data scripts, Colab notebooks, test + grading kit, Modelfile
├── docs\screenshots\
└── wellness_ai_chatbot.py     ← the original Tkinter version
```

---

## 🛠️ For tinkerers

| I want to… | Do this |
|---|---|
| Change colours or fonts | Edit `assets\style.css`, then restart the app |
| Change the code | Edit `src\serene\*.java`, run `build.bat`, then `run.bat` |
| Build the Windows app | Close the app, then run `package.bat` → `Serene Mind AI\Serene Mind AI.exe` |
| Set my campus counselor | Replace the `CAMPUS_*` placeholders in `src\serene\Mind.java` |
| Retrain the model | Follow `finetune\`: `gold_chats.py` → `synth_local.py` → `import_external.py` → `assemble.py` → `train_serene_colab.ipynb` |
| Back up or erase my data | Copy or delete the `history\` folder |

---

## 📜 Credits & licences

- **Base model:** [L3-8B-Stheno-v3.2](https://huggingface.co/Sao10K/L3-8B-Stheno-v3.2) by Sao10K, [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/), built on Meta Llama 3.
- **Serene_ryuu_v1:** **Built with Meta Llama 3.** Changed from L3-8B-Stheno-v3.2 by LoRA fine-tuning, then merged and converted to GGUF. Shared under CC BY-NC 4.0 (non-commercial only) and the [Meta Llama 3 Community License](HuggingFace/Serene_ryuu_v1-GGUF/LLAMA3_LICENSE.txt), which includes Meta's Acceptable Use Policy. Notice: [Notice.txt](HuggingFace/Serene_ryuu_v1-GGUF/Notice.txt).
- **Safety judge:** [qwen3:8b](https://ollama.com/library/qwen3) by Qwen (Alibaba Cloud), Apache 2.0.
- **Helplines:** Tele-MANAS, KIRAN, Vandrevala Foundation and AASRA belong to the organisations that run them.
- **Tools:** Ollama · Unsloth · Google Colab · OpenJFX · Windows speech.
- **Alpha and Steffy:** original characters made for this project, with their portraits.

---

## 📄 Copyright & Terms of Use

**© 2026 Adithya V. All Rights Reserved.**

This repository is published for portfolio, demonstration, and educational viewing purposes only. You are welcome to view the source code to understand the implementation.

**You MAY** download, install and run it on your own computer for your own **personal, non-commercial use**.

**You may NOT:**

- Copy or reproduce substantial portions of this project.
- Redistribute, republish, or mirror this repository.
- Use this code in commercial projects without prior written permission.
- Submit this code, or substantially similar code, as your own for academic purposes.
- Remove copyright notices or claim this work as your own.
- Share, sell or re-upload it (including copies downloaded for personal use), or change the source code and use or share the changed version.

If you would like to use any part of this project, please contact me first for permission.

The full legal terms are in the [**LICENSE**](LICENSE) file.

> These terms cover only the author's own work. Third-party parts keep their own owners and licences: the base model L3-8B-Stheno-v3.2 and the Serene_ryuu_v1 model made from it (CC BY-NC 4.0 + Meta Llama 3 Community License), the judge model qwen3 (Apache 2.0) and OpenJFX (GPL v2 + Classpath Exception). See **Credits & licences** above.

<div align="center">

*You don't have to carry everything alone.* 🌙

</div>
