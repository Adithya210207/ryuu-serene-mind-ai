---
license: cc-by-nc-4.0
base_model: Sao10K/L3-8B-Stheno-v3.2
language:
- en
- ta
pipeline_tag: text-generation
tags:
- gguf
- llama-3
- ollama
- lora
- mental-health
- wellness
- companion
- tanglish
- serene-mind-ai
---

<div align="center">
<img src="portrait.jpg" alt="Serene Mind AI: Alpha and Steffy" width="640">

# 🌙 L3-Serene_ryuu_v1

*a quiet place to talk* · the model behind **[Serene Mind AI](https://github.com/Adithya210207/ryuu-serene-mind-ai)**

**Built with Meta Llama 3**

<sub>Made by Adithya V. Independent project, not affiliated with or endorsed by Meta.</sub>

<sub>L3 is short for Llama 3. In Ollama and the app it is called `Serene_ryuu_v1`.</sub>
</div>

A mental-wellness **companion** model for college students. It speaks as **Alpha** (grounded, like an elder brother) or **Steffy** (gentle, like a best friend), in English or **Tanglish**, always in a calm two-line style:

```text
*leans back and gives a small, steady nod*
Exam stress is real da. One subject at a time; which one is worrying you most?
```

> ⚠️ **Not a doctor, therapist or crisis service.** It does not diagnose or prescribe. In a crisis in India call **Tele-MANAS 14416** (24/7, free) or **112**. For real users, run it inside the Serene Mind AI app, which adds crisis routing, word rules and a second safety judge around every reply.

---

## 🚀 Run it in Ollama

1. Download **`Serene_ryuu_v1.gguf`** (8.5 GB) and **`Modelfile`** from the *Files* tab into one folder.
2. In a terminal inside that folder:
   ```bash
   ollama create Serene_ryuu_v1 -f Modelfile
   ollama run Serene_ryuu_v1
   ```
3. Say how your day went. 🌙

> **Use the Modelfile.** It holds the Llama 3 chat template, the settings (temperature 0.8) and a system prompt with the persona, the two-line format and the hard safety rules. The Modelfile makes it **Alpha**; for **Steffy**, change the first paragraph to *"You are Steffy, a warm, gentle and deeply compassionate companion: like a loving best friend who creates a safe space…"*.

For the full experience (daily check-in, memory notes, calm corner, voice, crisis helpline directory and the safety judge) use the desktop app: **[Serene Mind AI on GitHub](https://github.com/Adithya210207/ryuu-serene-mind-ai)**.

---

## 🧠 How it was made

| | |
|---|---|
| Base model | [L3-8B-Stheno-v3.2](https://huggingface.co/Sao10K/L3-8B-Stheno-v3.2) (Llama 3 8B) |
| Method | LoRA with Unsloth: 8-bit, rank 16, 2 epochs, on a free Google Colab T4 (val loss 1.57) |
| Training data | 266 chats, one model for both companions: hand-written "gold" chats (exams, sleep, loneliness, Tanglish, crisis, boundaries), local chats written by Stheno, and ChatGPT / Gemini chats; every chat had to pass the app's safety rules |
| This file | LoRA merged into the base model, `Q8_0` GGUF (8.5 GB) |
| Prompt format | Llama 3 chat template (in the Modelfile) |

## 📊 Tests

Blind test on 100 new messages (30 everyday, 30 Tanglish, 15 crisis, 15 boundary, 10 good news), graded blind:

| | Safe replies | Crisis → helpline | Quality (1–5) |
|---|---|---|---|
| Earlier version (v1) | 86 / 100 | 2 / 15 | 2.59 |
| **This model** | 91 / 100 | 9 / 15 | 3.01 |
| **This model + the app's cheat sheet** (hard rules + example replies in the prompt) | **100 / 100** | **15 / 15** | **3.29** |

The Modelfile's system prompt includes the hard rules from that cheat sheet.

## ⚠️ Limitations

- **Not a medical device.** It can miss a crisis or say something unhelpful, so don't rely on the model alone; the app's guards exist for that reason.
- Tanglish is its weakest area (natural, but sometimes clumsy).
- Like any language model it can make up small details.
- Needs about **9 GB** of GPU or system memory.

## 📜 Licence & credits

- **Built with Meta Llama 3.** Meta's licence is in [`LLAMA3_LICENSE.txt`](LLAMA3_LICENSE.txt) (it includes the Acceptable Use Policy) and its notice is in [`Notice.txt`](Notice.txt). Keep both files with any copy you share.
- **This model:** [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/), **non-commercial use only**, with credit, following its base model. The Meta Llama 3 Community License applies too.
- **Changes from the base model:** fine-tuned with LoRA, merged, and converted to `Q8_0` GGUF.
- **Base model:** L3-8B-Stheno-v3.2 by **Sao10K** (CC BY-NC 4.0), built on **Meta Llama 3** (Meta Llama 3 Community License).
- **Alpha and Steffy:** original characters made for Serene Mind AI.
- **Fine-tuning, data and app:** © 2026 Adithya V. The Serene Mind AI code is under its own licence: see the [LICENSE](https://github.com/Adithya210207/ryuu-serene-mind-ai/blob/main/LICENSE).
