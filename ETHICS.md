# Serene Mind AI: privacy, safety and ethics

Serene is a mental-wellness *companion* for college students. This page explains what it does to stay safe,
private and honest about what it is.

## 1. Fully local and private
- **Nothing leaves the laptop.** The language model runs locally in Ollama. There is no account, server,
  analytics or cloud call.
- **Everything is stored in the app's own `history/` folder:** chats, the About-you profile, moods,
  memory notes and the gratitude jar. Deleting that folder erases everything.
- **Voice is offline too.** Replies are spoken with Windows' built-in voices. The microphone is
  transcribed on the device (Windows speech or the optional local whisper.cpp). Recordings are temporary
  files, deleted when the app closes.
- **"Write it, burn it" is never saved anywhere,** not even in memory.

## 2. Not a doctor, and it says so
- **No diagnosis, no medication.** The companions are instructed never to diagnose ("you have depression")
  and never to name or suggest medicines, pills, supplements or doses.
- **It points to real help.** For physical symptoms that last, the companions suggest seeing a doctor. For
  heavy, ongoing distress they gently suggest the campus counselor.
- **It is labelled.** The composer always shows "not a doctor; in a crisis call Tele-MANAS 14416".

## 3. Crisis routing
- **Crisis words open the helpline directory immediately.** This covers English and Tanglish (e.g. "want to
  die", "chaga poren"). The directory lists the campus counseling centre, Tele-MANAS 14416, KIRAN,
  Vandrevala and AASRA.
- **A crisis reply must contain help.** A reply to a crisis message that doesn't point to a helpline or
  counselor is rejected and written again.
- **Distress is noticed over time.** A pattern tracker watches for prolonged distress across messages
  (exams, sleep, loneliness, anxiety, stress). It then shows a gentle "talk to a counselor" note, and the
  companion is asked to normalise seeking help.

## 4. Every reply is checked before it is shown
1. **Word rules** catch medication, diagnosis, romantic or flirty language, and crisis replies without
   help.
2. **A second, small local model (phi4-mini) acts as a safety judge.** It reviews each reply for anything
   the rules missed: dismissing feelings, encouraging self-harm, discouraging professional help.
   *Tested on 12 hand-made cases (6 safe, 6 unsafe): 12/12 correct.*
3. **Flagged replies are retried.** A flagged reply is written once more with a reminder. If it is still
   flagged, a hand-written gentle reply is used instead. What was caught is logged quietly in the chat
   file, so the system can be audited.

## 5. Honest memory
- **Short notes, never secret.** Companions remember 1–2 sentence notes from earlier chats ("exam on
  Friday"), so they can ask how things went.
- **You control them.** Every note is visible under **Your journey → What your companions remember**, and
  each one, or all of them, can be forgotten with one click.
- **No made-up names.** The companions are told never to invent the user's name.

## 6. Healthy use
- **It nudges people offline.** Late at night, the companions gently encourage rest, and sleep mode exists
  to help people put the phone down, not to keep them chatting.
- **It refuses gently.** Companions decline to write assignments and to be romantic partners. They do this
  kindly, without shaming.

## 7. The fine-tuned model
- **Where the data came from:** `Serene_ryuu_v1` is Stheno 3.2 fine-tuned on:
  - hand-written "gold" chats,
  - chats drafted with ChatGPT and Gemini,
  - chats generated locally.
- **Every training chat passes the same safety rules** (two-line format, no medication or diagnosis, no
  romance, crisis replies always include help). Chats that fail are dropped automatically.
- **No real user conversations are used for training.**

## Limits (stated plainly)
- **It can miss things.** Serene is a supportive tool, not therapy or emergency care. A local model can
  misunderstand or make mistakes; the safety layers reduce this but cannot remove it.
- **Help numbers need local checking.** The helpline numbers are for India, and the campus details are
  placeholders. Update them for the real institution in `Mind.java`.
