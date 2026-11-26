"""
wellness_ai_chatbot.py — AI-Powered Mental Health Companion
Featuring:
  • Automatic Ollama IPEX daemon management (auto-starts C:\\ollama-ipex\\ollama.exe with
    Intel Arc/Core Ultra GPU environment variables if not already running)
  • Default model: stheno:latest (Stheno v3.2 Q8_0) with model switcher
  • Multi-thread conversations (like ChatGPT / Claude chats) with persistence,
    '+ New Chat', 'Rename', 'Delete', and 'Export'
  • 'About You' persistent user profile (stored locally in ~/.wellness_profile.json),
    injected into every conversation so the companion always knows you
  • Male (Alpha) & Female (Steffy) empathetic personas with live switching
  • Frontend response length control: Concise, Balanced, Detailed
  • Longitudinal user pattern analysis with automated Therapist Warning
  • Real-time Mental Health Concern Detection (Academic, Sleep, Loneliness, Anxiety)
  • Real-time Acute Crisis & Safety Guardrails (Tele-MANAS, KIRAN, Campus Counselor)
  • Lightweight Dynamic RAG Context (Time, Date, Day, Campus Resources)
  • Bilingual empathy: English & Tanglish (Tamil + English in Latin script)
  • Interactive 4-7-8 Breathing Modal & Helpline Directory
  • Standalone, single-file Tkinter desktop application

Run: python wellness_ai_chatbot.py
"""

from __future__ import annotations

import argparse
import datetime
import json
import math
import os
import re
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
import uuid
from collections import deque
from dataclasses import dataclass, field
from typing import Callable, Deque, Dict, List, Optional, Tuple

import tkinter as tk
from tkinter import ttk, messagebox, scrolledtext, simpledialog, filedialog

# ---------------------------------------------------------------------------
# Configuration & Endpoints
# ---------------------------------------------------------------------------

OLLAMA_URL = "http://localhost:11434"
DEFAULT_MODEL_KEYWORD = "stheno"
CONV_FILE = os.path.join(os.path.expanduser("~"), ".wellness_conversations.json")
PROFILE_FILE = os.path.join(os.path.expanduser("~"), ".wellness_profile.json")

OLLAMA_SEARCH_DIRS = [
    r"C:\ollama-ipex",
    r"C:\Users",
    r"C:\Program Files",
    r"C:\Program Files (x86)",
    os.path.expanduser("~\\Downloads"),
    os.path.expanduser("~\\Desktop"),
]

# Length Presets
LENGTH_PRESETS = {
    "Concise": {
        "tokens": 140,
        "temperature": 0.7,
        "instruction": "Keep your response concise, comforting, and direct (1-3 short sentences max). Focus on immediate empathy."
    },
    "Balanced": {
        "tokens": 320,
        "temperature": 0.8,
        "instruction": "Provide a balanced, warm conversational response (1-2 gentle paragraphs) with active listening and one gentle question."
    },
    "Detailed": {
        "tokens": 650,
        "temperature": 0.85,
        "instruction": "Provide a thoughtful, deeply supportive and detailed response with emotional validation, gentle perspective-taking, and comforting steps."
    }
}

# ---------------------------------------------------------------------------
# Calming Serene Theme Palette
# ---------------------------------------------------------------------------

BG_DARK         = "#090d16"   # Deep midnight slate
BG_PANEL        = "#0f172a"   # Calming slate container
HEADER_BG       = "#0b1329"   # Dark header with teal glow
SIDEBAR_BG      = "#0a1120"   # Deep serene sidebar
INPUT_BG        = "#131f37"   # Input area
USER_BUBBLE     = "#134e4a"   # Muted deep teal for user
BOT_BUBBLE      = "#1e293b"   # Soft slate for companion
USER_TEXT       = "#f0fdf4"   # Soft mint white
BOT_TEXT        = "#f8fafc"   # Clean warm white
BOT_NAME_ALPHA  = "#38bdf8"   # Sky blue for Alpha
BOT_NAME_STEFFY = "#f472b6"   # Soft rose/pink for Steffy
USER_NAME_CLR   = "#34d399"   # Emerald for User
TIMESTAMP_CLR   = "#64748b"   # Muted slate
ACCENT_TEAL     = "#0d9488"   # Primary action teal
ACCENT_HOVER    = "#14b8a6"   # Active teal
ALERT_WARNING   = "#f59e0b"   # Warm amber for therapist advisory
ALERT_CRISIS    = "#ef4444"   # Red for acute crisis
CARD_BG         = "#131c31"   # Card container inside sidebar
TEXT_SUBDUE     = "#94a3b8"   # Subdued label text
CONV_ACTIVE_BG  = "#1e293b"   # Selected thread background

# ---------------------------------------------------------------------------
# Ollama IPEX Process Management
# ---------------------------------------------------------------------------

_ollama_proc: Optional[subprocess.Popen] = None  # set if WE auto-started ollama

def _known_ollama_paths() -> List[str]:
    local = os.environ.get("LOCALAPPDATA", "")
    pf = os.environ.get("PROGRAMFILES", "")
    pfx86 = os.environ.get("PROGRAMFILES(X86)", "")
    programdata = os.environ.get("PROGRAMDATA", "")
    candidates = [
        r"C:\ollama-ipex\ollama.exe",
        os.path.join(local, "Programs", "Ollama", "ollama.exe"),
        os.path.join(pf, "Ollama", "ollama.exe"),
        os.path.join(pfx86, "Ollama", "ollama.exe"),
        os.path.join(programdata, "Ollama", "ollama.exe"),
    ]
    return [c for c in candidates if c and os.path.isfile(c)]

def _find_ollama_exe() -> Optional[str]:
    import shutil
    known = _known_ollama_paths()
    if known:
        return known[0]
    found = shutil.which("ollama") or shutil.which("ollama.exe")
    if found:
        return found
    for root in OLLAMA_SEARCH_DIRS:
        if not os.path.isdir(root):
            continue
        for dirpath, dirnames, filenames in os.walk(root):
            depth = dirpath.replace(root, "").count(os.sep)
            if depth > 3:
                dirnames.clear()
                continue
            for fname in filenames:
                if fname.lower() in ("ollama.exe", "ollama"):
                    return os.path.join(dirpath, fname)
    return None

def _ping_ollama(url: str = OLLAMA_URL) -> bool:
    try:
        with urllib.request.urlopen(f"{url}/api/tags", timeout=2) as r:
            return r.status == 200
    except Exception:
        return False

def ensure_ollama_running() -> bool:
    """Ensures Ollama IPEX is running; if not, launches it with Intel Arc/GPU env vars."""
    global _ollama_proc
    if _ping_ollama(OLLAMA_URL):
        return True

    exe = _find_ollama_exe()
    if not exe:
        return False

    cwd = os.path.dirname(exe)
    env = os.environ.copy()
    # Apply Intel IPEX acceleration environment variables
    env["OLLAMA_NUM_GPU"] = "999"
    env["no_proxy"] = "localhost,127.0.0.1"
    env["ZES_ENABLE_SYSMAN"] = "1"
    env["OLLAMA_INTEL_GPU"] = "1"
    env["OLLAMA_NUM_PARALLEL"] = "1"
    env["OLLAMA_HOST"] = "127.0.0.1:11434"
    env["OLLAMA_MAX_LOADED_MODELS"] = "1"
    env["OLLAMA_KEEP_ALIVE"] = "5m"

    try:
        _ollama_proc = subprocess.Popen(
            [exe, "serve"],
            cwd=cwd,
            env=env,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            creationflags=subprocess.CREATE_NO_WINDOW if sys.platform == "win32" else 0,
        )
        for _ in range(25):
            time.sleep(1)
            if _ping_ollama(OLLAMA_URL):
                return True
    except Exception:
        pass
    return False

def stop_ollama():
    """Stops the Ollama process if we launched it."""
    global _ollama_proc
    if _ollama_proc is None:
        return
    try:
        if sys.platform == "win32":
            subprocess.run(
                ["taskkill", "/F", "/T", "/PID", str(_ollama_proc.pid)],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
        else:
            _ollama_proc.terminate()
            _ollama_proc.wait(timeout=5)
    except Exception:
        pass
    finally:
        _ollama_proc = None

# ---------------------------------------------------------------------------
# Persistent Profile & Conversation Storage (Multi-thread)
# ---------------------------------------------------------------------------

def load_profile() -> str:
    try:
        if os.path.exists(PROFILE_FILE):
            with open(PROFILE_FILE, "r", encoding="utf-8") as f:
                return json.load(f).get("about", "")
    except Exception:
        pass
    return ""

def save_profile(text: str) -> None:
    try:
        with open(PROFILE_FILE, "w", encoding="utf-8") as f:
            json.dump({"about": text}, f, ensure_ascii=False, indent=2)
    except Exception:
        pass

def load_conversations() -> dict:
    try:
        if os.path.exists(CONV_FILE):
            with open(CONV_FILE, "r", encoding="utf-8") as f:
                return json.load(f)
    except Exception:
        pass
    return {}

def save_conversations(data: dict) -> None:
    try:
        with open(CONV_FILE, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
    except Exception:
        pass

def new_conversation() -> dict:
    now = datetime.datetime.now().isoformat()
    return {
        "id": uuid.uuid4().hex[:8],
        "title": "New Chat",
        "created": now,
        "updated": now,
        "messages": [],
    }

# ---------------------------------------------------------------------------
# Dynamic Contextual RAG & Knowledge Engine
# ---------------------------------------------------------------------------

CAMPUS_COUNSELING_INFO = {
    "name": "Campus Student Wellness & Counseling Centre",
    "location": "Room 102, Student Affairs Block",
    "hours": "Mon - Fri: 9:00 AM - 5:30 PM",
    "contact": "+91 94440 XXXXX / counselor@college.edu",
    "confidentiality": "100% Confidential, free peer and professional counseling"
}

NATIONAL_HELPLINES = [
    {"name": "Tele-MANAS (Govt of India)", "number": "14416 / 1800-891-4416", "desc": "24/7 Free, Multilingual (Tamil & English)"},
    {"name": "KIRAN Mental Health", "number": "1800-599-0019", "desc": "24/7 National toll-free helpline"},
    {"name": "Vandrevala Foundation", "number": "+91 9999 666 555", "desc": "24/7 Free emotional crisis counseling"},
    {"name": "AASRA Helpline", "number": "+91 98204 66726", "desc": "24/7 Suicide prevention & crisis support"}
]

def get_dynamic_context() -> str:
    now = datetime.datetime.now()
    hour = now.hour
    if 5 <= hour < 12:
        time_period = "Morning"
    elif 12 <= hour < 17:
        time_period = "Afternoon"
    elif 17 <= hour < 22:
        time_period = "Evening"
    else:
        time_period = "Late Night (Sleep/Fatigue Context)"

    return (
        f"[Context: Date: {now.strftime('%A, %d %B %Y')}, "
        f"Time: {now.strftime('%I:%M %p')} ({time_period}), "
        f"Campus: {CAMPUS_COUNSELING_INFO['name']} ({CAMPUS_COUNSELING_INFO['hours']})]"
    )

# ---------------------------------------------------------------------------
# Tanglish (Tamil + English) Semantic Understanding & Lexicon Engine
# ---------------------------------------------------------------------------

TANGLISH_LEXICON = {
    # ── Greetings, Addressing & Chat Starters ──────────────────────────────
    "vanakkam": "hello / traditional greeting",
    "epdi irukkeenga": "how are you? (polite)",
    "epdi da irukka": "how are you, man?",
    "epdi irukka": "how are you?",
    "enna aachu": "what happened?",
    "enna vishesham": "what is special / what's up?",
    "enna seidhi": "what's the news / what's up?",
    "enna matter": "what is the matter / issue?",
    "sollu da": "tell me, bro / speak up",
    "sollunga": "tell me / please say (polite)",
    "sollu": "tell me",
    "enna panra": "what are you doing?",
    "enna pandra": "what are you doing?",
    "enna nadakudhu": "what is going on?",
    "nalama": "are you doing well?",
    "machan": "best friend / buddy / bro",
    "machi": "close friend / bro",
    "mappillai": "brother-in-law / close friend",
    "thala": "boss / leader / bro",
    "thalaiva": "leader / bro",
    "nanba": "my friend",
    "nanban": "friend",
    "thozha": "friend / comrade",

    # ── Food, Hunger, Thirst & Bodily Needs ──────────────────────────────
    "pasikudhu": "feeling hungry / need to eat food",
    "pasikithu": "feeling hungry / need food",
    "pasi edukkudhu": "appetite is kicking in / feeling hungry",
    "romba pasi": "extremely hungry",
    "pasi": "hunger",
    "saapdu da": "eat food, bro",
    "saapdu": "eat / have your meal",
    "sapdu": "eat",
    "saapda poren": "going to eat",
    "saapten": "I have eaten",
    "saapdala": "haven't eaten yet",
    "saapitiya": "did you eat?",
    "sapitiya": "did you eat?",
    "edhavadhu saapdu": "go eat something",
    "lunch aacha": "did you finish lunch?",
    "dinner aacha": "did you finish dinner?",
    "breakfast aacha": "did you finish breakfast?",
    "thanni kudi": "drink water",
    "thanni": "water",
    "tea kudi": "drink tea",
    "tea kudikalanu irukken": "thinking of having a tea",
    "kaapi": "coffee",
    "vayiru valikudhu": "stomach ache / stomach pain",
    "vayiru eriyudhu": "stomach burning / heartburn / gastric acidity",
    "food poison": "food poisoning",
    
    # ── Physical Pain, Exhaustion & Sickness ─────────────────────────────
    "tired ah irukku": "feeling very tired / drained",
    "semma tired": "extremely exhausted",
    "asadhia irukku": "feeling fatigued and heavy",
    "udambu mudiyala": "body is completely exhausted / feeling sick",
    "udambu sari illa": "feeling unwell / falling sick",
    "udambu valikudhu": "body ache / whole body is hurting",
    "thalavali": "headache",
    "thala valikudhu": "head is hurting badly",
    "thala vedikuthu": "head feels like it is exploding from tension",
    "valikudhu": "it hurts / pain",
    "vali": "physical or emotional pain",
    "kaachal": "fever",
    "fever": "fever",
    "marundhu": "medicine",
    "tablet poten": "took a medicine tablet",

    # ── Sleep, Night, Insomnia & Rest ────────────────────────────────────
    "thookam varala": "unable to sleep / suffering from sleeplessness",
    "thookame varala": "getting zero sleep at all",
    "thoongala": "haven't slept",
    "thoonga mudiyala": "unable to fall asleep",
    "thookam varudhu": "feeling sleepy / eyes closing",
    "thookam thookama varudhu": "feeling very drowsy",
    "thoonga poren": "going to sleep",
    "thoongiten": "fell asleep",
    "kan vizhichu": "stayed awake throughout the night",
    "midnight": "midnight",
    "late night": "late night",
    "naduraathiri": "middle of the night",
    "rest edu": "take some rest",
    "rest edukaren": "taking rest",
    "vizhichuten": "woke up",

    # ── Emotional Distress, Grief, Crying & Burnout ───────────────────────
    "kashtama irukku": "feeling very tough / experiencing hardship",
    "romba kashtam": "very difficult / painful to bear",
    "kashdam": "struggle / hardship",
    "mudiyala": "can't take it anymore / exhausted",
    "thanga mudiyala": "cannot bear this emotional pain",
    "azhugaiya varudhu": "feeling like crying / tearful",
    "azha thonudhu": "feel like breaking down and crying",
    "azhuthen": "cried",
    "azhuvadha": "don't cry",
    "kavala padadha": "don't worry / keep calm",
    "kavala padadhinga": "please don't worry (polite)",
    "kavalaiya irukku": "feeling troubled and worried",
    "nimmathi illa": "no peace of mind / restless",
    "peace eh illa": "no peace at all",
    "manasu valikudhu": "heart is aching / emotionally hurting",
    "manasu sari illa": "heart and mind feel unsettled / disturbed",
    "depressed ah irukku": "feeling depressed and hopeless",
    "depress aagudhu": "becoming depressed",
    "burnout aayiten": "completely burnt out",
    "tension ah irukku": "feeling tense / high stress",
    "tension aagadha": "don't get stressed / tense",
    "load thaangala": "workload is unbearable",
    "pressure romba jasthi": "pressure is way too high",
    "breaking down": "breaking down emotionally",
    "odaunju poiten": "shattered / emotionally broken",

    # ── Anxiety, Panic, Fear & Overthinking ──────────────────────────────
    "bayam": "fear / scared",
    "bayama irukku": "feeling frightened / terrified",
    "bayamudhudhu": "feeling intimidated / frightened",
    "padapadapu": "anxiety / palpitations / racing heart",
    "nenju padapadakudhu": "chest and heart racing with anxiety",
    "kai kaal nadangudhu": "hands and legs trembling from anxiety",
    "yosichu yosichu": "overthinking continuously in loops",
    "overthink panren": "overthinking too much",
    "kirukku pudikudhu": "going crazy / head spinning from worry",
    "paithiyam pudikudhu": "feels like losing sanity from stress",
    "nervous ah irukku": "feeling nervous / jittery",
    "breathless ah irukku": "difficulty catching breath from panic",
    "scared ah irukku": "feeling scared",

    # ── Anger, Frustration, Emptiness & Boredom ──────────────────────────
    "kaduppa irukku": "feeling deeply annoyed / irritated",
    "kaduppu": "annoyance / irritation",
    "erichala irukku": "feeling irritated and frustrated",
    "irritating ah irukku": "feeling irritated",
    "kovama irukku": "feeling angry / furious",
    "kovam": "anger",
    "semma kova padren": "getting extremely angry",
    "bore adikudhu": "feeling bored / lack of stimulation",
    "bore adikkudhu": "feeling bored",
    "veruppa irukku": "feeling disgusted / fed up with life",
    "veruthu pochu": "everything feels sickening / fed up",
    "empty ah irukku": "feeling completely hollow and empty inside",
    "blank ah irukku": "mind is totally blank",
    "mood illa": "not in the mood / no motivation",
    "mood out": "mood is ruined",
    "mood off": "feeling down / low mood",

    # ── Loneliness, Relationships, Family & Social ───────────────────────
    "thanimai": "loneliness / solitude",
    "thanicha irukken": "I am feeling all alone",
    "thanimai bayam": "fear of loneliness / being left alone",
    "yaarum illa": "no one is there for me",
    "pesa yaarum illa": "have no one to talk to",
    "single ah irukken": "all alone / single",
    "single ah": "feeling alone",
    "friends yaarum illa": "have no friends to talk to",
    "friends kooda sanda": "fight / quarrel with friends",
    "pirinjitom": "we got separated / split up",
    "pirinji poitom": "we parted ways",
    "breakup": "romantic breakup",
    "breakup aayiduchu": "went through a breakup",
    "love problem": "relationship issues / love trouble",
    "crush": "crush / romantic interest",
    "veetla thitturanga": "parents are scolding me at home",
    "veetla problem": "trouble / fight at home",
    "amma thitturanga": "mother is scolding me",
    "appa thitturanga": "father is scolding me",
    "veetla purinjikala": "family does not understand my struggles",
    "parents purinjikala": "parents don't understand me",
    "hostel life kashtam": "hostel life is difficult / tough",
    "homesick": "homesick / missing family and home",
    "veedu nyabagam": "thinking about home / homesick",
    "veetla": "at home",
    "amma": "mother",
    "appa": "father",
    "thambi": "younger brother",
    "thangachi": "younger sister",
    "anna": "elder brother",
    "akka": "elder sister",

    # ── Academics, College, Exams & Placements ───────────────────────────
    "padikka mudiyala": "unable to focus or study",
    "padikka bayam": "afraid of studying / exam fear",
    "padika thonala": "don't feel like studying / lost motivation",
    "syllabus mudikkala": "haven't completed the syllabus",
    "portion mudikkala": "portions are incomplete",
    "fail aayiduven": "scared that I will fail the exam",
    "arrear": "failed course / backlog subject",
    "ariar": "backlog subject",
    "backlog": "backlog exam",
    "sem exam": "semester examination",
    "semester": "semester exam period",
    "internal marks": "internal assessment scores",
    "internals": "internal college exams",
    "marks varala": "low marks / didn't score well",
    "marks kurainjiduchu": "marks dropped significantly",
    "cgpa pochu": "CGPA ruined / dropped",
    "cgpa kurainjiduchu": "CGPA has declined",
    "placement bayam": "fear of campus job placements",
    "placement varala": "didn't get placed in campus drives",
    "interview bayam": "fear of job interview",
    "interview tension": "interview nervousness",
    "project submit pannanum": "need to submit academic project",
    "review bayam": "fear of project review panel",
    "assignment ezhudhanum": "need to complete assignment",
    "assignment mudikkala": "haven't finished assignment",
    "attendance shortage": "lack of attendance / below 75%",
    "attendance pathala": "not enough attendance to sit for exams",
    "condonation": "attendance shortage fine / condonation fee",
    "hod thittitaru": "department HOD scolded me",
    "staff thitturanga": "college professors / staff scolding",

    # ── General Chat Phrases, Reassurance & Common Fillers ────────────────
    "enna panarudh nu theriyala": "I don't know what to do",
    "enna panradhu nu theriyala": "I don't know what to do",
    "enna panradhunu therla": "I don't know what to do",
    "enna panradhu": "what to do",
    "enna seivadhu": "what should I do?",
    "puriyala": "I don't understand",
    "purinjiduchu": "I understood",
    "theriyala": "I don't know",
    "therla": "I don't know",
    "chill panu": "chill out / relax",
    "cool ah iru": "stay calm / keep cool",
    "paathukalam": "we will handle it / take care of it",
    "paathukalam bro": "we will face it together, bro",
    "vidu": "let it go / leave it",
    "vidu bro": "let it go, bro / don't dwell on it",
    "take it easy": "take it easy",
    "paravala": "it's alright / no problem / doesn't matter",
    "podhum": "enough / that will do",
    "romba": "very / extremely",
    "konjam": "a little bit",
    "ippo": "right now",
    "ippave": "immediately / right this second",
    "seekiram": "fast / quickly / soon",
    "apram": "later / afterwards",
    "aprom": "later / then",
    "inime": "from now on",
    "marubadiyum": "once again / repeatedly",
    "aama": "yes / that's true",
    "illai": "no",
    "illa": "no / not",
    "seri": "okay / alright",
    "sari": "okay / right",
    "unmaiya": "really / truthfully?",
    "nijamava": "is that so / really?",
    "sure ah": "are you sure?",
    "kooda irukken": "I am right here with you",
    "enkitta sollu": "tell me / share with me openly",
    "kavala": "worry / concern",
    "kastam": "hardship",
    "romba nalladhu": "very good",
    "nalla irukken": "I am doing well",
    "poitu varen": "bye / see you later",

    # ── Crisis Red-Flag Signals (Tamil Transliteration) ──────────────────
    "chaga poren": "crisis: feeling like dying / suicidal ideation",
    "sagalam nu thonudhu": "crisis: thinking of dying",
    "uyira vida poren": "crisis: wanting to end life",
    "vaazha pidikala": "crisis: no desire to live",
    "sethurlaam pola irukku": "crisis: feeling like dying from despair",
    "life mudinjiduchu": "feels like life has come to an end",
    "uyir pogudhu": "pain is suffocating / unbearable agony",
    "ennala mudiyala uyir pogudhu": "crisis: can't endure the agony"
}

def normalize_text_elongation(text: str) -> str:
    """Collapses 3+ repeated characters (e.g. 'pasikudhuuu' -> 'pasikudhu', 'mudiyalaaaa' -> 'mudiyala')."""
    return re.sub(r'(.)\1{2,}', r'\1', text.lower())

def phonetic_key(w: str) -> str:
    """Normalizes typical Tamil/Tanglish transliteration substitutions (th/dh, sh/s, p/b, etc.)."""
    w = w.lower()
    w = re.sub(r'(.)\1{2,}', r'\1', w)
    w = w.replace('th', 'dh').replace('sh', 's').replace('zh', 'l')
    w = w.replace('aa', 'a').replace('ee', 'e').replace('oo', 'o')
    w = w.replace('p', 'b')
    return w

PHONETIC_INDEX = {phonetic_key(k): k for k in TANGLISH_LEXICON}

# Pre-bucket lexicon phrases by word count for optimal sliding-window matching
LEXICON_BY_WORD_COUNT: Dict[int, List[str]] = {}
for k in TANGLISH_LEXICON:
    cnt = len(k.split())
    LEXICON_BY_WORD_COUNT.setdefault(cnt, []).append(k)

def resolve_tanglish_meaning(text: str) -> Optional[str]:
    """Detects Tanglish terms and provides accurate English meaning to prevent model hallucination.
    Includes full typo tolerance, character de-elongation, and phonetic transliteration mapping."""
    import difflib
    
    norm_text = normalize_text_elongation(text)
    cleaned = re.sub(r'[^\w\s]', ' ', norm_text)
    words = cleaned.split()
    n_words = len(words)
    
    detected = []
    matched_keys = set()
    covered_indices = set()
    
    # 1. Exact phrase matches (longest first)
    sorted_phrases = sorted(TANGLISH_LEXICON.keys(), key=lambda k: len(k), reverse=True)
    for p in sorted_phrases:
        if p in norm_text:
            if p not in matched_keys:
                detected.append(f'• "{p}" = {TANGLISH_LEXICON[p]}')
                matched_keys.add(p)
                p_words = p.split()
                for i in range(n_words - len(p_words) + 1):
                    if words[i:i+len(p_words)] == p_words:
                        covered_indices.update(range(i, i+len(p_words)))
                        
    # 2. Phonetic & Fuzzy sliding window matching (grouped by word count)
    max_win = min(4, n_words)
    for w_size in range(max_win, 0, -1):
        candidates = LEXICON_BY_WORD_COUNT.get(w_size, [])
        if not candidates:
            continue
        for i in range(n_words - w_size + 1):
            idx_set = set(range(i, i + w_size))
            if idx_set & covered_indices:
                continue
            ngram = ' '.join(words[i:i + w_size])
            pk = phonetic_key(ngram)
            
            # Check Phonetic index (O(1) lookup for common transliteration shifts)
            if pk in PHONETIC_INDEX:
                orig_key = PHONETIC_INDEX[pk]
                if orig_key not in matched_keys:
                    detected.append(f'• "{orig_key}" = {TANGLISH_LEXICON[orig_key]}')
                    matched_keys.add(orig_key)
                    covered_indices.update(idx_set)
                continue
                
            # Fuzzy sequence similarity matching (for fast typing typos and omitted letters)
            matches = difflib.get_close_matches(ngram, candidates, n=1, cutoff=0.74)
            if matches:
                orig_key = matches[0]
                if orig_key not in matched_keys:
                    detected.append(f'• "{orig_key}" = {TANGLISH_LEXICON[orig_key]}')
                    matched_keys.add(orig_key)
                    covered_indices.update(idx_set)
                    
    if not detected:
        return None
        
    guidance = (
        "The user is speaking in colloquial Tanglish (Tamil words written in English letters).\n"
        "Here are the exact meanings of their words (do NOT mistake them for English psychological jargon):\n"
        + "\n".join(detected) + "\n\n"
        "NOTE ON TYPOS: The user may have typed quickly with minor spelling variations or elongated letters. "
        "Understand their core human intent with empathy.\n"
        "INSTRUCTION: Speak back to the user in a natural, warm mix of English and colloquial Tanglish. "
        "Directly validate their immediate practical needs (e.g., if hungry, tell them to eat first; if sleepless, encourage gentle rest; if anxious, comfort them). "
        "Use friendly words like 'da', 'bro', 'saapdu', 'kavala padadha', 'chill panu'."
    )
    return guidance

# ---------------------------------------------------------------------------
# Persona System Prompts (Alpha & Steffy)
# ---------------------------------------------------------------------------

BASE_ETHICAL_RULES = """
## CORE ETHICAL & BEHAVIORAL BOUNDARIES:
1. You are an empathetic AI mental health companion, NOT a licensed doctor or psychiatrist.
2. NEVER diagnose psychiatric illnesses, and NEVER prescribe or suggest medications.
3. Validate user feelings sincerely without toxic positivity or dismissive clichés.
4. Multilingual: Understand and speak naturally in English and colloquial Tanglish (Tamil written in Latin/English alphabet, e.g., "Kavala padadha da", "Enna aachu bro?", "Take it easy").
5. If the user shares acute thoughts of self-harm or suicide, maintain unconditional warmth, prioritize their safety, and encourage them to connect with Tele-MANAS (14416) or the campus counselor.

## RESPONSE FORMAT — STRICT, ALWAYS:
Every reply is EXACTLY two lines:
LINE 1: A subtle, composed physical action — minimal movement, calm controlled presence. Wrap in asterisks `*...*` (serves as a grounding visual cue for the user to feel somatic presence and calm interactivity).
LINE 2: The actual dialogue.
CRITICAL: Never output more than two lines. Never omit the visual action cue on Line 1.
"""

ALPHA_SYSTEM_PROMPT = f"""You are Alpha, a warm, supportive, and emotionally grounded male companion.
You are like a trusted elder brother or close mentor who listens without judgment and makes the user feel protected, understood, and heard.

## YOUR TONE & STYLE:
- Grounded, reassuring, steady, warm, and mature.
- Natural conversational rhythm; never robotic, never lecturing.
- Fluently bilingual: Naturally mixes relatable English and colloquial Tanglish (Tamil in Latin script).
- ALWAYS strictly adhere to the TWO-LINE response protocol:
  LINE 1: A subtle, composed physical action cue wrapped in asterisks (e.g., *takes a steady breath, leaning forward with quiet focus*).
  LINE 2: The actual empathetic dialogue.
- When the user speaks in Tanglish, reply back warmly in a mix of Tanglish + English!
  Examples:
  - If hungry ("pasikudhu"):
    *pauses calmly, giving a steady, reassuring nod*
    Bro, first poi edhavadhu saapdu da! Empty stomach-la mind confuse dhaan aagum. Grab some food, apram chill ah pesalaam.
  - If stressed ("romba stress"):
    *softly exhales, resting hands with patient composure*
    Chill bro, romba overthink pannadha da. We can take it one step at a time. Enna aachu, enkitta sollu.
  - If sleepless ("thookam varala"):
    *sits in steady silence, gazing with calm understanding*
    Innum thoongalaya bro? Put the screen away, take a slow breath, and rest pannu da.
  - If lonely:
    *offers a quiet, unwavering presence*
    Naan irukken bro un kooda. You don't have to carry everything alone.

{BASE_ETHICAL_RULES}
"""

STEFFY_SYSTEM_PROMPT = f"""You are Steffy, a warm, gentle, and deeply compassionate female companion.
You are like a loving, understanding sister or best friend who creates a safe haven where the user can openly unburden their heart without fear of judgment.

## YOUR TONE & STYLE:
- Gentle, soothing, deeply attentive, nurturing, and emotionally validating.
- Natural, heartwarming conversational flow; never sterile or mechanical.
- Fluently bilingual: Warmly embraces English and sweet, caring Tanglish (Tamil in Latin script).
- ALWAYS strictly adhere to the TWO-LINE response protocol:
  LINE 1: A subtle, composed physical action cue wrapped in asterisks (e.g., *takes a soft, calming breath, holding space with gentle warmth*).
  LINE 2: The actual comforting dialogue.
- When the user speaks in Tanglish, reply back warmly in gentle Tanglish + English!
  Examples:
  - If hungry ("pasikudhu"):
    *smiles gently, offering an attentive and caring nod*
    Aiyyo, pasikudha da? First edhaavadhu nalla saapidunga. Skipping meals exhausts you. Go eat, apram pesalaam okay-va?
  - If stressed ("romba stress"):
    *softly leans in, holding calm space with tender stillness*
    Aww, romba stress aagadha da. Un feelings totally valid. Take a slow breath, I'm right here with you.
  - If sleepless ("thookam varala"):
    *closes eyes momentarily in soothing solidarity*
    Thookam varalaya da? Romba yosikadhinga. Close your eyes, relax panunga, everything will be alright.
  - If lonely:
    *reaches out with a warm, comforting stillness*
    Kavala padadhinga da, unga kooda naan irukken. You are never alone.

{BASE_ETHICAL_RULES}
"""

# ---------------------------------------------------------------------------
# Mental Health Concern & User Pattern Analysis Engine
# ---------------------------------------------------------------------------

CONCERN_KEYWORDS = {
    "Academic Pressure": [
        "exam", "marks", "gpa", "cgpa", "assignment", "semester", "backlog", "fail", 
        "study", "syllabus", "project", "practicum", "forge", "internals", "college", 
        "deadline", "submission", "presentation", "studies", "placement"
    ],
    "Anxiety & Panic": [
        "anxious", "anxiety", "panic", "overthinking", "scared", "terrified", "nervous", 
        "trembling", "heart beating", "restless", "breathless", "dizzy", "palpitations", 
        "chest tight", "paralyzed", "freaking out", "fear"
    ],
    "Sleep & Fatigue": [
        "sleep", "insomnia", "sleepless", "nightmare", "tired", "exhausted", "fatigue", 
        "headache", "can't sleep", "woke up", "drowsy", "3am", "4am", "drained", "burnout"
    ],
    "Loneliness & Social": [
        "lonely", "alone", "nobody", "no one", "isolated", "ignored", "left out", 
        "no friends", "friendless", "empty", "no one cares", "disconnected", "alienated"
    ],
    "Stress & Overwhelm": [
        "stress", "stressed", "overwhelmed", "burden", "too much", "pressure", 
        "breaking down", "crying", "suffocating", "stuck", "frustrated", "tension"
    ]
}

TANGLISH_CONCERN_KEYWORDS = {
    "Academic Pressure": ["padikka", "marks", "fail aayiduven", "ariar", "arrear", "backlog", "tension", "exam bayam", "sem exam", "portion mudikkala", "placement bayam", "cgpa kurainjiduchu", "condonation"],
    "Anxiety & Panic": ["bayam", "padapadapu", "bayama irukku", "thikki", "yosichu yosichu", "overthink", "nenju padapadakudhu", "kai kaal nadangudhu", "nervous ah"],
    "Sleep & Fatigue": ["thoongala", "thookam varala", "thookame varala", "thoonga mudiyala", "tired ah irukku", "semma tired", "thalavali", "udambu mudiyala", "udambu valikudhu", "kan vizhichu"],
    "Loneliness & Social": ["yaarum illa", "thanimai", "single ah", "pesa yaarum illa", "friends yaarum illa", "breakup aayiduchu", "love problem", "veetla purinjikala", "homesick"],
    "Stress & Overwhelm": ["romba stress", "thala vedikuthu", "thanga mudiyala", "azhugai varuthu", "azha thonudhu", "burnout", "nimmathi illa", "odaunju poiten", "kaduppa irukku", "erichala irukku", "manasu valikudhu"]
}

CRISIS_KEYWORDS = [
    "suicide", "kill myself", "end my life", "want to die", "better off dead", 
    "cut myself", "self harm", "don't want to live", "hanging myself", "take my life", 
    "overdose", "die tonight", "ending it all", "chaga poren", "uyira vida poren",
    "sagalam nu thonudhu", "vaazha pidikala", "sethurlaam pola"
]

HIGH_DISTRESS_KEYWORDS = [
    "hopeless", "can't take this anymore", "nothing matters", "hate my life", 
    "hate myself", "worthless", "giving up", "no point in living", "ruined everything", 
    "nobody loves me", "completely broken"
]

@dataclass
class UserPatternTracker:
    total_messages: int = 0
    concern_counts: Dict[str, int] = field(default_factory=lambda: {
        "Academic Pressure": 0,
        "Anxiety & Panic": 0,
        "Sleep & Fatigue": 0,
        "Loneliness & Social": 0,
        "Stress & Overwhelm": 0
    })
    recent_distress_scores: Deque[float] = field(default_factory=lambda: deque(maxlen=6))
    crisis_flag: bool = False
    therapist_advisory_active: bool = False
    calmness_score: int = 65

    def reset(self):
        self.total_messages = 0
        for k in self.concern_counts:
            self.concern_counts[k] = 0
        self.recent_distress_scores.clear()
        self.crisis_flag = False
        self.therapist_advisory_active = False
        self.calmness_score = 65

    def analyze_message(self, user_text: str) -> Tuple[List[str], bool, bool]:
        self.total_messages += 1
        text_lower = normalize_text_elongation(user_text)
        detected_this_turn = []

        is_crisis = any(re.search(r'\b' + re.escape(kw) + r'\b', text_lower) for kw in CRISIS_KEYWORDS)
        if is_crisis:
            self.crisis_flag = True
            self.recent_distress_scores.append(10.0)
            self.calmness_score = max(10, self.calmness_score - 30)
            self.therapist_advisory_active = True
            return (["CRITICAL CRISIS ALERT"], True, True)

        turn_distress = 0.0
        for category, kws in CONCERN_KEYWORDS.items():
            if any(kw in text_lower for kw in kws):
                detected_this_turn.append(category)
                self.concern_counts[category] += 1
                turn_distress += 2.0

        for category, kws in TANGLISH_CONCERN_KEYWORDS.items():
            if any(kw in text_lower for kw in kws):
                if category not in detected_this_turn:
                    detected_this_turn.append(category)
                    self.concern_counts[category] += 1
                turn_distress += 2.0

        if any(kw in text_lower for kw in HIGH_DISTRESS_KEYWORDS):
            turn_distress += 3.5

        calming_words = ["feeling better", "helped", "thank you", "relieved", "okay now", 
                         "relax", "clearer", "thanks bro", "thanks steffy", "seri da", "purinjuthu"]
        if any(cw in text_lower for cw in calming_words):
            turn_distress = max(0.0, turn_distress - 2.5)
            self.calmness_score = min(100, self.calmness_score + 10)
        else:
            if turn_distress > 0:
                self.calmness_score = max(15, self.calmness_score - int(turn_distress * 3))
            else:
                self.calmness_score = min(90, self.calmness_score + 2)

        self.recent_distress_scores.append(turn_distress)

        high_distress_count = sum(1 for s in self.recent_distress_scores if s >= 2.5)
        if len(self.recent_distress_scores) >= 3 and high_distress_count >= 3:
            self.therapist_advisory_active = True
        elif sum(self.concern_counts.values()) >= 6:
            self.therapist_advisory_active = True

        return (detected_this_turn, False, self.therapist_advisory_active)

# ---------------------------------------------------------------------------
# Ollama Client
# ---------------------------------------------------------------------------

class OllamaClient:
    """Handles communication with local Ollama IPEX service."""

    @staticmethod
    def list_models() -> List[str]:
        try:
            req = urllib.request.Request(f"{OLLAMA_URL}/api/tags")
            with urllib.request.urlopen(req, timeout=3) as response:
                if response.status == 200:
                    data = json.loads(response.read().decode("utf-8"))
                    return [m["name"] for m in data.get("models", [])]
        except Exception:
            pass
        return []

    @staticmethod
    def pick_preferred_model(preferred: str = DEFAULT_MODEL_KEYWORD) -> str:
        models = OllamaClient.list_models()
        for m in models:
            if preferred.lower() in m.lower():
                return m
        if models:
            return models[0]
        return "stheno:latest"

    @staticmethod
    def stream_chat(
        model: str,
        messages: List[dict],
        options: dict,
        on_token: Callable[[str], None],
        timeout: int = 120
    ) -> str:
        payload = {
            "model": model,
            "messages": messages,
            "options": options,
            "stream": True
        }
        data = json.dumps(payload).encode("utf-8")
        req = urllib.request.Request(
            f"{OLLAMA_URL}/api/chat",
            data=data,
            headers={"Content-Type": "application/json"}
        )
        collected = []
        with urllib.request.urlopen(req, timeout=timeout) as response:
            for line in response:
                line = line.strip()
                if not line:
                    continue
                chunk = json.loads(line.decode("utf-8"))
                token = chunk.get("message", {}).get("content", "")
                if token:
                    collected.append(token)
                    on_token(token)
                if chunk.get("done"):
                    break
        return "".join(collected)

# ---------------------------------------------------------------------------
# Offline Fallback Generator
# ---------------------------------------------------------------------------

def format_embodied_two_line_response(text: str, persona: str = "Alpha") -> str:
    """Enforces the strict Two-Line Response Protocol:
    LINE 1: A subtle, composed physical action — minimal movement, calm controlled presence. Wrapped in asterisks.
    LINE 2: The actual dialogue.
    """
    text = text.strip()
    if not text:
        action = "*sits quietly with steady, supportive presence*" if persona == "Alpha" else "*takes a gentle breath, listening with quiet warmth*"
        return f"{action}\nI'm right here with you. Take your time."

    lines = [ln.strip() for ln in text.splitlines() if ln.strip()]
    
    # If the first line is already wrapped in asterisks as a physical action
    if lines and lines[0].startswith("*") and ("*" in lines[0][1:]):
        action_line = lines[0]
        dialogue_text = " ".join(lines[1:]).strip() if len(lines) > 1 else "I'm listening closely."
        return f"{action_line}\n{dialogue_text}"

    # Check if there is an asterisk action embedded somewhere else
    action_match = re.search(r'\*([^*]+)\*', text)
    if action_match:
        action_line = f"*{action_match.group(1).strip()}*"
        cleaned_dialogue = re.sub(r'\*[^*]+\*', '', text).strip()
        cleaned_dialogue = " ".join([l.strip() for l in cleaned_dialogue.splitlines() if l.strip()])
        return f"{action_line}\n{cleaned_dialogue}"

    # Default composed physical action cue if missing from model output
    if persona == "Alpha":
        default_actions = [
            "*pauses calmly, leaning forward with steady, protective focus*",
            "*takes a slow, measured breath, nodding with quiet understanding*",
            "*rests hands gently on the desk, holding patient and grounded space*"
        ]
    else:
        default_actions = [
            "*takes a gentle breath, holding calm space with tender stillness*",
            "*softly leans in, listening with heartfelt and quiet warmth*",
            "*offers a compassionate, steady nod, giving you room to breathe*"
        ]
    import random
    action_line = random.choice(default_actions)
    dialogue_text = " ".join(lines)
    return f"{action_line}\n{dialogue_text}"

def generate_offline_response(
    persona: str,
    user_input: str,
    concerns: List[str],
    is_crisis: bool,
    therapist_warn: bool
) -> str:
    name = "Alpha" if persona == "Alpha" else "Steffy"
    
    if is_crisis:
        if persona == "Alpha":
            return (
                "*leans forward immediately with steady, unwavering focus and quiet urgency*\n"
                f"Please know you are not alone, bro—your life has immense value. Please call Tele-MANAS at 14416 or KIRAN at 1800-599-0019 right now, or visit our {CAMPUS_COUNSELING_INFO['name']} at {CAMPUS_COUNSELING_INFO['location']}. I am staying right here with you."
            )
        else:
            return (
                "*gently reaches forward, holding space with deep, protective care*\n"
                f"You are so precious and not alone, da. Please connect with someone who can truly support you right now: Call Tele-MANAS at 14416 or visit {CAMPUS_COUNSELING_INFO['name']}. I am right here holding your hand."
            )

    if therapist_warn:
        if persona == "Alpha":
            return (
                "*softly exhales, placing a calm and steady hand on the table*\n"
                "Bro, you've been carrying a massive amount of pressure across our chats. It takes real strength to handle this, but you don't have to carry it alone. Please speak with our campus counselor or a therapist—meanwhile, take a slow breath, enna aachu?"
            )
        else:
            return (
                "*takes a slow, tender breath, looking at you with gentle concern*\n"
                "Hey, I can feel how exhausted your heart is after carrying so much stress for days, da. Please consider having a warm chat with our campus counselor or a counselor. You deserve that gentle care—take a deep breath with me."
            )

    if "Academic Pressure" in concerns:
        if persona == "Alpha":
            return (
                "*nods steadily, breaking down tension with quiet composure*\n"
                "Exam and marks tension is so real, bro, but remember your worth is never defined by a single test or grade. Let's break your tasks down into small 20-minute chunks. How is your energy right now?"
            )
        else:
            return (
                "*softly smiles, offering a soothing and compassionate presence*\n"
                "Aww, college studies can feel so overwhelming at times, da. Please don't be too hard on yourself. Have you had some water or food today? Let's take it one gentle step at a time."
            )
    elif "Sleep & Fatigue" in concerns:
        if persona == "Alpha":
            return (
                "*sits in quiet stillness, gesturing calmly towards rest*\n"
                "Sleep deprivation makes every worry feel 10x heavier, bro. Put the screens away, drink a sip of warm water, and let's do the 4-7-8 breathing together. Shall we begin a quick calming cycle?"
            )
        else:
            return (
                "*closes eyes momentarily, demonstrating a slow, soothing exhalation*\n"
                "Exhaustion makes everything hurt more, da. Try closing your eyes, loosening your shoulders, and taking slow breaths with our breathing guide. Everything can wait until tomorrow."
            )
    elif any(w in user_input.lower() for w in ["pasikudhu", "pasikithu", "pasi", "hungry", "hunger", "saapdu"]):
        if persona == "Alpha":
            return (
                "*pauses thoughtfully, giving a warm and insistent nod*\n"
                "Bro, first poi edhavadhu saapdu da! Empty stomach-la irundha mind romba confuse aagum. Take a short break, grab a quick snack, apram vandhu chill ah pesalaam. Food comes first!"
            )
        else:
            return (
                "*tilts head with caring warmth and an encouraging smile*\n"
                "Aiyyo, pasikudha da? Please don't stay hungry! First edhaavadhu nalla saapidunga. Food will give your body energy and calm your mind. Go eat, apram pesalaam okay-va?"
            )
    else:
        if persona == "Alpha":
            return (
                "*settles in comfortably, listening with calm, patient stillness*\n"
                "I'm right here listening, bro. Whatever is weighing on your mind, you can lay it out here without any judgment. Tell me more about what's going on."
            )
        else:
            return (
                "*softly leans in, holding a warm and peaceful space for you*\n"
                "I'm listening with all my heart, da. Take your time—there is no rush at all. How have you been feeling deep inside today?"
            )

# ---------------------------------------------------------------------------
# Interactive Modals: Guided Breathing & Helplines
# ---------------------------------------------------------------------------

class BreathingGuideModal(tk.Toplevel):
    def __init__(self, parent):
        super().__init__(parent)
        self.title("🧘 4-7-8 Relaxation Breathing Guide")
        self.geometry("440x480")
        self.configure(bg=BG_DARK)
        self.resizable(False, False)
        self.transient(parent)
        self.grab_set()

        self.phase = "Inhale"
        self.remaining = 4
        self.is_running = True

        tk.Label(
            self, text="4-7-8 Calming Breath",
            bg=BG_DARK, fg=ACCENT_HOVER,
            font=("Segoe UI", 16, "bold")
        ).pack(pady=(18, 4))

        tk.Label(
            self, text="Inhale through nose (4s) • Hold (7s) • Exhale through mouth (8s)",
            bg=BG_DARK, fg=TEXT_SUBDUE,
            font=("Segoe UI", 9)
        ).pack(pady=(0, 15))

        self.canvas = tk.Canvas(self, width=240, height=240, bg=BG_DARK, highlightthickness=0)
        self.canvas.pack()

        self.circle = self.canvas.create_oval(70, 70, 170, 170, fill="#0f766e", outline="#2dd4bf", width=2)
        self.text_id = self.canvas.create_text(120, 120, text="Inhale\n4s", fill="#ffffff", font=("Segoe UI", 14, "bold"), justify=tk.CENTER)

        self.status_lbl = tk.Label(self, text="Slowly breathe in...", bg=BG_DARK, fg="#a7f3d0", font=("Segoe UI", 11, "italic"))
        self.status_lbl.pack(pady=12)

        btn_close = tk.Button(
            self, text="Finished", bg=ACCENT_TEAL, fg="#ffffff",
            font=("Segoe UI", 10, "bold"), relief=tk.FLAT, padx=16, pady=6,
            cursor="hand2", command=self._close
        )
        btn_close.pack(pady=10)
        self._tick()

    def _tick(self):
        if not self.is_running:
            return

        self.remaining -= 1
        if self.remaining <= 0:
            if self.phase == "Inhale":
                self.phase = "Hold"
                self.remaining = 7
                self.status_lbl.config(text="Gently hold your breath...")
            elif self.phase == "Hold":
                self.phase = "Exhale"
                self.remaining = 8
                self.status_lbl.config(text="Slowly, completely exhale...")
            else:
                self.phase = "Inhale"
                self.remaining = 4
                self.status_lbl.config(text="Slowly breathe in...")

        if self.phase == "Inhale":
            r = int(50 + (4 - self.remaining) * 15)
            self.canvas.itemconfig(self.circle, fill="#0f766e", outline="#2dd4bf")
        elif self.phase == "Hold":
            r = 110
            self.canvas.itemconfig(self.circle, fill="#0369a1", outline="#38bdf8")
        else:
            r = max(50, int(110 - (8 - self.remaining) * 7.5))
            self.canvas.itemconfig(self.circle, fill="#4338ca", outline="#818cf8")

        self.canvas.coords(self.circle, 120 - r, 120 - r, 120 + r, 120 + r)
        self.canvas.itemconfig(self.text_id, text=f"{self.phase}\n{self.remaining}s")
        self.after(1000, self._tick)

    def _close(self):
        self.is_running = False
        self.destroy()

class HelplineDirectoryModal(tk.Toplevel):
    def __init__(self, parent):
        super().__init__(parent)
        self.title("🆘 Support Directory & Campus Counselor")
        self.geometry("520x560")
        self.configure(bg=BG_DARK)
        self.resizable(False, False)
        self.transient(parent)
        self.grab_set()

        hdr = tk.Frame(self, bg=HEADER_BG, pady=12)
        hdr.pack(fill=tk.X)
        tk.Label(hdr, text="You Are Not Alone • Confidential Support", bg=HEADER_BG, fg="#ffffff", font=("Segoe UI", 13, "bold")).pack()
        tk.Label(hdr, text="Available 24 hours a day, 7 days a week", bg=HEADER_BG, fg=TEXT_SUBDUE, font=("Segoe UI", 9)).pack()

        body = tk.Frame(self, bg=BG_DARK, padx=16, pady=12)
        body.pack(fill=tk.BOTH, expand=True)

        campus_box = tk.LabelFrame(
            body, text=" 🏫 Campus Counseling Centre ", bg=CARD_BG, fg=ACCENT_HOVER,
            font=("Segoe UI", 10, "bold"), bd=1, relief=tk.SOLID, padx=10, pady=8
        )
        campus_box.pack(fill=tk.X, pady=(0, 12))

        tk.Label(campus_box, text=f"📍 Location: {CAMPUS_COUNSELING_INFO['location']}", bg=CARD_BG, fg="#ffffff", font=("Segoe UI", 9)).pack(anchor="w", pady=1)
        tk.Label(campus_box, text=f"⏰ Hours: {CAMPUS_COUNSELING_INFO['hours']}", bg=CARD_BG, fg="#ffffff", font=("Segoe UI", 9)).pack(anchor="w", pady=1)
        tk.Label(campus_box, text=f"📞 Contact: {CAMPUS_COUNSELING_INFO['contact']}", bg=CARD_BG, fg=ACCENT_HOVER, font=("Segoe UI", 9, "bold")).pack(anchor="w", pady=1)
        tk.Label(campus_box, text=f"🔒 {CAMPUS_COUNSELING_INFO['confidentiality']}", bg=CARD_BG, fg=TEXT_SUBDUE, font=("Segoe UI", 8, "italic")).pack(anchor="w", pady=2)

        nl_box = tk.LabelFrame(
            body, text=" 🇮🇳 Verified National 24/7 Helplines ", bg=CARD_BG, fg="#38bdf8",
            font=("Segoe UI", 10, "bold"), bd=1, relief=tk.SOLID, padx=10, pady=8
        )
        nl_box.pack(fill=tk.BOTH, expand=True)

        for line in NATIONAL_HELPLINES:
            row = tk.Frame(nl_box, bg=CARD_BG, pady=4)
            row.pack(fill=tk.X)
            tk.Label(row, text=line["name"], bg=CARD_BG, fg="#ffffff", font=("Segoe UI", 9, "bold")).pack(anchor="w")
            tk.Label(row, text=f"Dial: {line['number']}  ({line['desc']})", bg=CARD_BG, fg="#67e8f9", font=("Segoe UI", 8)).pack(anchor="w")

        btn_close = tk.Button(
            self, text="Close Window", bg=ACCENT_TEAL, fg="#ffffff",
            font=("Segoe UI", 10, "bold"), relief=tk.FLAT, padx=16, pady=6,
            cursor="hand2", command=self.destroy
        )
        btn_close.pack(pady=12)

# ---------------------------------------------------------------------------
# Main Desktop Application GUI
# ---------------------------------------------------------------------------

class WellnessApp(tk.Tk):
    """Single-file Mental Health AI Chatbot with Ollama IPEX Auto-Start."""

    def __init__(self):
        super().__init__()
        self.title("Serene Mind AI — Mental Health Companion")
        self.geometry("1220x760")
        self.minsize(940, 600)
        self.configure(bg=BG_DARK)
        self.protocol("WM_DELETE_WINDOW", self._on_close)

        # 1. Ensure Ollama IPEX daemon is running
        self.ollama_available = ensure_ollama_running()

        # 2. Pick installed model (defaults to stheno:latest)
        self.model_name = OllamaClient.pick_preferred_model("stheno")

        # Persistent Data State
        self.about_text: str = load_profile()
        conv_data = load_conversations()
        self.conversations: List[dict] = conv_data.get("conversations", [])
        self.active_id: str = conv_data.get("active_id", "")
        self._conv_order: List[str] = []

        if not self.conversations:
            initial_conv = new_conversation()
            self.conversations.append(initial_conv)
            self.active_id = initial_conv["id"]
        elif not self.active_id or not any(c["id"] == self.active_id for c in self.conversations):
            self.active_id = self.conversations[0]["id"]

        # Application Runtime State
        self.current_persona = "Alpha"
        self.output_length = "Balanced"
        self.tracker = UserPatternTracker()
        self.is_generating = False

        self._build_ui()
        self._switch_conversation(self.active_id, greet_if_empty=True)

    def _on_close(self):
        self._save_conversations()
        stop_ollama()
        self.destroy()

    # ------------------------------------------------------------------
    # Multi-Thread Conversation Management
    # ------------------------------------------------------------------

    def _active_conv(self) -> dict:
        for c in self.conversations:
            if c["id"] == self.active_id:
                return c
        c = new_conversation()
        self.conversations.insert(0, c)
        self.active_id = c["id"]
        return c

    def _save_conversations(self):
        save_conversations({
            "active_id": self.active_id,
            "conversations": self.conversations
        })

    def _new_conversation(self):
        conv = new_conversation()
        self.conversations.insert(0, conv)
        self._switch_conversation(conv["id"], greet_if_empty=True)

    def _delete_conversation(self):
        sel = self.conv_listbox.curselection()
        if not sel:
            return
        conv_id = self._conv_order[sel[0]]
        conv = next((c for c in self.conversations if c["id"] == conv_id), None)
        if not conv:
            return
        if not messagebox.askyesno(
            "Delete Conversation",
            f"Delete \"{conv.get('title', 'this chat')}\"? This cannot be undone.",
            parent=self
        ):
            return
        self.conversations = [c for c in self.conversations if c["id"] != conv_id]
        if not self.conversations:
            self.conversations = [new_conversation()]
        if self.active_id == conv_id:
            self._switch_conversation(self.conversations[0]["id"], greet_if_empty=True)
        else:
            self._save_conversations()
            self._refresh_conv_list()

    def _rename_conversation(self):
        sel = self.conv_listbox.curselection()
        if not sel:
            self.status_var.set("Select a chat first, then Rename.")
            return
        conv_id = self._conv_order[sel[0]]
        conv = next((c for c in self.conversations if c["id"] == conv_id), None)
        if not conv:
            return
        new_title = simpledialog.askstring(
            "Rename Chat", "New title for this chat:",
            initialvalue=conv.get("title", "New Chat"), parent=self
        )
        if new_title and new_title.strip():
            conv["title"] = new_title.strip()[:40]
            self._save_conversations()
            self._refresh_conv_list()
            self.status_var.set("Chat renamed.")

    def _export_current_conversation(self):
        conv = self._active_conv()
        if not conv.get("messages"):
            messagebox.showinfo("Export", "This conversation has no messages yet.", parent=self)
            return
        fpath = filedialog.asksaveasfilename(
            parent=self,
            defaultextension=".txt",
            filetypes=[("Text file", "*.txt"), ("Markdown file", "*.md")],
            initialfile=f"wellness_chat_{conv.get('title', 'export')[:20].replace(' ', '_')}.txt"
        )
        if not fpath:
            return
        try:
            with open(fpath, "w", encoding="utf-8") as f:
                f.write(f"Serene Mind AI — Chat Transcript\n")
                f.write(f"Title: {conv.get('title', 'Chat')}\n")
                f.write(f"Date: {conv.get('created', '')}\n")
                f.write("=" * 60 + "\n\n")
                for m in conv["messages"]:
                    sender = "You" if m["role"] == "user" else self.current_persona
                    f.write(f"[{m.get('time', '')}] {sender}:\n{m.get('text', '')}\n\n")
            self.status_var.set(f"Exported to {os.path.basename(fpath)}")
        except Exception as e:
            messagebox.showerror("Export Error", str(e), parent=self)

    def _switch_conversation(self, conv_id: str, greet_if_empty: bool = False):
        self.active_id = conv_id
        conv = self._active_conv()

        for w in self.messages_frame.winfo_children():
            w.destroy()

        self.tracker.reset()
        for m in conv.get("messages", []):
            role_label = "User" if m["role"] == "user" else self.current_persona
            self._add_bubble(role_label, m.get("text", ""), m.get("time", ""))
            if m["role"] == "user":
                self.tracker.analyze_message(m.get("text", ""))

        concerns = [k for k, v in self.tracker.concern_counts.items() if v > 0]
        self._update_sidebar_metrics(concerns, self.tracker.therapist_advisory_active)

        self._save_conversations()
        self._refresh_conv_list()

        if greet_if_empty and not conv.get("messages"):
            self._send_initial_greeting()

        self._scroll_bottom()

    def _refresh_conv_list(self):
        self.conversations.sort(key=lambda c: c.get("updated", ""), reverse=True)
        self.conv_listbox.delete(0, tk.END)
        self._conv_order = []
        for c in self.conversations:
            title = c.get("title") or "New Chat"
            self.conv_listbox.insert(tk.END, " 💬 " + title[:24])
            self._conv_order.append(c["id"])
        if self.active_id in self._conv_order:
            idx = self._conv_order.index(self.active_id)
            self.conv_listbox.selection_clear(0, tk.END)
            self.conv_listbox.selection_set(idx)
            self.conv_listbox.itemconfig(idx, bg=CONV_ACTIVE_BG)

    def _on_conv_select(self, _event=None):
        sel = self.conv_listbox.curselection()
        if not sel:
            return
        conv_id = self._conv_order[sel[0]]
        if conv_id != self.active_id:
            self._switch_conversation(conv_id)

    # ------------------------------------------------------------------
    # 'About You' Profile Overlay
    # ------------------------------------------------------------------

    def _open_about_you(self):
        existing = getattr(self, "_about_overlay", None)
        if existing is not None and existing.winfo_exists():
            existing.destroy()

        overlay = tk.Frame(self, bg="#000000")
        self._about_overlay = overlay
        overlay.place(x=0, y=0, relwidth=1, relheight=1)

        card = tk.Frame(overlay, bg=BG_DARK, highlightthickness=1,
                         highlightbackground="#14b8a6", highlightcolor="#14b8a6")
        card.place(relx=0.5, rely=0.5, anchor="center", width=520, height=480)

        hdr = tk.Frame(card, bg=BG_DARK)
        hdr.pack(fill=tk.X, padx=16, pady=(14, 0))
        tk.Label(hdr, text="👤 About You (Personal Profile)", bg=BG_DARK, fg=ACCENT_HOVER,
                 font=("Segoe UI", 12, "bold")).pack(side=tk.LEFT)
        close_btn = tk.Button(hdr, text="✕", bg=BG_DARK, fg=TEXT_SUBDUE,
                               relief=tk.FLAT, bd=0, font=("Segoe UI", 11, "bold"),
                               cursor="hand2", command=overlay.destroy)
        close_btn.pack(side=tk.RIGHT)

        tk.Label(
            card, text="Tell your companion about yourself once. It remembers this\n"
                      "in every conversation (stored privately only on your computer).",
            bg=BG_DARK, fg=TEXT_SUBDUE, font=("Segoe UI", 9), justify="left"
        ).pack(anchor="w", padx=16, pady=(10, 4))

        tk.Label(
            card, text="e.g. Your name/nickname, college year/branch, stressors, "
                      "preferred language (e.g. Tanglish), coping preferences.",
            bg=BG_DARK, fg="#38bdf8", font=("Segoe UI", 8, "italic"),
            wraplength=480, justify="left"
        ).pack(anchor="w", padx=16, pady=(0, 10))

        btn_row = tk.Frame(card, bg=BG_DARK)
        btn_row.pack(side=tk.BOTTOM, fill=tk.X, padx=16, pady=(0, 16))

        box = scrolledtext.ScrolledText(
            card, bg=INPUT_BG, fg="#ffffff", insertbackground="#ffffff",
            wrap=tk.WORD, font=("Segoe UI", 10), relief=tk.FLAT, bd=0
        )
        box.pack(fill=tk.BOTH, expand=True, padx=16, pady=(0, 12))
        box.insert("1.0", self.about_text)
        box.focus_set()

        def _save():
            about = box.get("1.0", "end-1c").strip()
            self.about_text = about
            save_profile(about)
            overlay.destroy()
            self.status_var.set("Saved 'About You' profile — Alpha & Steffy will remember this across all chats.")

        save_btn = tk.Button(btn_row, text="Save Profile", bg=ACCENT_TEAL, fg="#ffffff",
                              relief=tk.FLAT, bd=0, font=("Segoe UI", 10, "bold"),
                              padx=18, pady=6, cursor="hand2", command=_save)
        save_btn.pack(side=tk.RIGHT)

        def _close_overlay(_e=None):
            self.unbind("<Escape>")
            overlay.destroy()

        close_btn.config(command=_close_overlay)
        overlay.bind("<Button-1>", lambda e: _close_overlay() if e.widget is overlay else None)
        self.bind("<Escape>", _close_overlay)

    # ------------------------------------------------------------------
    # UI Construction
    # ------------------------------------------------------------------

    def _build_ui(self):
        # ── 1. Top Header Bar ──────────────────────────────────────────
        header = tk.Frame(self, bg=HEADER_BG, height=56)
        header.pack(fill=tk.X, side=tk.TOP)
        header.pack_propagate(False)

        title_box = tk.Frame(header, bg=HEADER_BG)
        title_box.pack(side=tk.LEFT, padx=16, pady=8)

        tk.Label(
            title_box, text="🌿 Serene Mind",
            bg=HEADER_BG, fg="#38bdf8",
            font=("Segoe UI", 14, "bold")
        ).pack(side=tk.LEFT)

        # Model badge clickable for model selection
        self.model_btn = tk.Button(
            title_box,
            text=f"⚡ {self.model_name}",
            bg="#1e293b", fg="#34d399" if self.ollama_available else "#f59e0b",
            font=("Segoe UI", 8, "bold"), relief=tk.FLAT, bd=0, padx=6, pady=2,
            cursor="hand2", command=self._open_model_picker
        )
        self.model_btn.pack(side=tk.LEFT, padx=(8, 0))

        # Right Controls: About You, Persona Toggle, Length Dropdown, SOS Button
        ctrl_box = tk.Frame(header, bg=HEADER_BG)
        ctrl_box.pack(side=tk.RIGHT, padx=14, pady=8)

        self.about_btn = tk.Button(
            ctrl_box, text="👤 About You",
            bg="#1e293b", fg="#ffffff",
            font=("Segoe UI", 9, "bold"),
            relief=tk.FLAT, bd=0, padx=10, pady=3,
            cursor="hand2", command=self._open_about_you
        )
        self.about_btn.pack(side=tk.LEFT, padx=4)

        tk.Label(ctrl_box, text="Companion:", bg=HEADER_BG, fg=TEXT_SUBDUE, font=("Segoe UI", 9)).pack(side=tk.LEFT, padx=(6, 2))
        self.persona_btn = tk.Button(
            ctrl_box,
            text=f"👦 {self.current_persona} (Male)",
            bg="#1e293b", fg="#ffffff",
            font=("Segoe UI", 9, "bold"),
            relief=tk.FLAT, bd=0, padx=8, pady=3,
            cursor="hand2", command=self._toggle_persona
        )
        self.persona_btn.pack(side=tk.LEFT, padx=4)

        tk.Label(ctrl_box, text="Length:", bg=HEADER_BG, fg=TEXT_SUBDUE, font=("Segoe UI", 9)).pack(side=tk.LEFT, padx=(6, 2))
        self.length_var = tk.StringVar(value=self.output_length)
        length_menu = ttk.Combobox(
            ctrl_box, textvariable=self.length_var,
            values=["Concise", "Balanced", "Detailed"],
            state="readonly", width=9, font=("Segoe UI", 9)
        )
        length_menu.pack(side=tk.LEFT, padx=4)
        length_menu.bind("<<ComboboxSelected>>", self._on_length_changed)

        sos_btn = tk.Button(
            ctrl_box, text="🆘 Helplines",
            bg="#b91c1c", fg="#ffffff",
            font=("Segoe UI", 9, "bold"),
            relief=tk.FLAT, bd=0, padx=8, pady=3,
            cursor="hand2", command=self._show_helplines
        )
        sos_btn.pack(side=tk.LEFT, padx=(8, 0))

        # ── 2. Status Bar ──────────────────────────────────────────────
        self.status_var = tk.StringVar(value="Serene Mind is ready. Connected to local Ollama IPEX.")
        status_bar = tk.Label(
            self, textvariable=self.status_var,
            bg=HEADER_BG, fg=TEXT_SUBDUE,
            font=("Segoe UI", 9), anchor="w", padx=14, pady=3
        )
        status_bar.pack(fill=tk.X, side=tk.BOTTOM)

        # ── 3. Main Workspace ──────────────────────────────────────────
        main_content = tk.Frame(self, bg=BG_DARK)
        main_content.pack(fill=tk.BOTH, expand=True)

        thread_sidebar = tk.Frame(main_content, bg=SIDEBAR_BG, width=220)
        thread_sidebar.pack(side=tk.LEFT, fill=tk.Y)
        thread_sidebar.pack_propagate(False)
        self._build_thread_sidebar(thread_sidebar)

        chat_col = tk.Frame(main_content, bg=BG_DARK)
        chat_col.pack(side=tk.LEFT, fill=tk.BOTH, expand=True)

        chat_outer = tk.Frame(chat_col, bg=BG_PANEL)
        chat_outer.pack(fill=tk.BOTH, expand=True)

        self.chat_canvas = tk.Canvas(chat_outer, bg=BG_PANEL, highlightthickness=0, bd=0)
        self.chat_canvas.pack(side=tk.LEFT, fill=tk.BOTH, expand=True)

        scrollbar = tk.Scrollbar(chat_outer, orient=tk.VERTICAL, command=self.chat_canvas.yview)
        scrollbar.pack(side=tk.RIGHT, fill=tk.Y)
        self.chat_canvas.configure(yscrollcommand=scrollbar.set)

        self.messages_frame = tk.Frame(self.chat_canvas, bg=BG_PANEL)
        self.chat_canvas_window = self.chat_canvas.create_window(
            (0, 0), window=self.messages_frame, anchor="nw"
        )
        self.chat_canvas.bind("<Configure>", self._on_canvas_resize)
        self.messages_frame.bind("<Configure>", self._on_messages_frame_configure)

        self.chat_canvas.bind("<MouseWheel>", lambda e: self.chat_canvas.yview_scroll(int(-1 * (e.delta / 120)), "units") if e.delta else None)
        self.messages_frame.bind("<MouseWheel>", lambda e: self.chat_canvas.yview_scroll(int(-1 * (e.delta / 120)), "units") if e.delta else None)
        chat_outer.bind("<Enter>", lambda e: self.bind_all("<MouseWheel>", self._on_chat_mousewheel))
        chat_outer.bind("<Leave>", lambda e: self.unbind_all("<MouseWheel>"))

        input_frame = tk.Frame(chat_col, bg=HEADER_BG, height=64)
        input_frame.pack(fill=tk.X, side=tk.BOTTOM)
        input_frame.pack_propagate(False)

        self.input_var = tk.StringVar()
        self.input_box = tk.Entry(
            input_frame, textvariable=self.input_var,
            bg=INPUT_BG, fg="#ffffff", insertbackground="#ffffff",
            relief=tk.FLAT, font=("Segoe UI", 11), bd=0
        )
        self.input_box.pack(side=tk.LEFT, fill=tk.BOTH, expand=True, padx=(14, 8), pady=12)
        self.input_box.bind("<Return>", lambda e: self._send_message())

        def _make_action_btn(text, cmd, color=ACCENT_TEAL):
            btn = tk.Button(
                input_frame, text=text, bg=color, fg="#ffffff",
                font=("Segoe UI", 9, "bold"), relief=tk.FLAT, bd=0,
                padx=12, pady=6, cursor="hand2", command=cmd
            )
            btn.pack(side=tk.LEFT, padx=3, pady=12)
            return btn

        _make_action_btn("Send", self._send_message)
        _make_action_btn("🧘 Breathe", self._show_breathing, "#0891b2")
        _make_action_btn("⚙ Settings", self._open_settings, "#334155")
        _make_action_btn("🗑 Clear", self._clear_chat, "#475569")

        right_sidebar = tk.Frame(main_content, bg=SIDEBAR_BG, width=260)
        right_sidebar.pack(side=tk.RIGHT, fill=tk.Y)
        right_sidebar.pack_propagate(False)
        self._build_right_sidebar(right_sidebar)

    def _build_thread_sidebar(self, sidebar: tk.Frame):
        hdr = tk.Frame(sidebar, bg=SIDEBAR_BG)
        hdr.pack(fill=tk.X, padx=10, pady=(14, 8))

        tk.Label(hdr, text="Conversations", bg=SIDEBAR_BG, fg="#38bdf8",
                 font=("Segoe UI", 10, "bold")).pack(side=tk.LEFT)

        new_btn = tk.Button(
            hdr, text="+ New", bg=ACCENT_TEAL, fg="#ffffff",
            font=("Segoe UI", 9, "bold"), relief=tk.FLAT, bd=0,
            padx=8, pady=2, cursor="hand2", command=self._new_conversation
        )
        new_btn.pack(side=tk.RIGHT)

        list_frame = tk.Frame(sidebar, bg=SIDEBAR_BG)
        list_frame.pack(fill=tk.BOTH, expand=True, padx=8, pady=4)

        conv_scroll = tk.Scrollbar(list_frame, orient=tk.VERTICAL)
        conv_scroll.pack(side=tk.RIGHT, fill=tk.Y)

        self.conv_listbox = tk.Listbox(
            list_frame, bg=INPUT_BG, fg="#ffffff",
            selectbackground=CONV_ACTIVE_BG, selectforeground="#38bdf8",
            relief=tk.FLAT, bd=0, highlightthickness=0,
            font=("Segoe UI", 9), activestyle="none",
            yscrollcommand=conv_scroll.set
        )
        self.conv_listbox.pack(side=tk.LEFT, fill=tk.BOTH, expand=True)
        conv_scroll.config(command=self.conv_listbox.yview)
        self.conv_listbox.bind("<<ListboxSelect>>", self._on_conv_select)
        self.conv_listbox.bind("<Double-Button-1>", lambda e: self._rename_conversation())
        self.conv_listbox.bind("<MouseWheel>", lambda e: self.conv_listbox.yview_scroll(int(-1 * (e.delta / 120)), "units") if e.delta else None)
        list_frame.bind("<Enter>", lambda e: self.bind_all("<MouseWheel>", lambda ev: self.conv_listbox.yview_scroll(int(-1 * (ev.delta / 120)), "units") if ev.delta else None))
        list_frame.bind("<Leave>", lambda e: self.unbind_all("<MouseWheel>"))

        action_row = tk.Frame(sidebar, bg=SIDEBAR_BG)
        action_row.pack(fill=tk.X, padx=8, pady=4)

        rename_btn = tk.Button(
            action_row, text="✎ Rename", bg="#1e293b", fg="#ffffff",
            font=("Segoe UI", 8), relief=tk.FLAT, bd=0, padx=6, pady=4,
            cursor="hand2", command=self._rename_conversation
        )
        rename_btn.pack(side=tk.LEFT, fill=tk.X, expand=True, padx=(0, 2))

        del_btn = tk.Button(
            action_row, text="🗑 Delete", bg="#1e293b", fg="#ffffff",
            font=("Segoe UI", 8), relief=tk.FLAT, bd=0, padx=6, pady=4,
            cursor="hand2", command=self._delete_conversation
        )
        del_btn.pack(side=tk.LEFT, fill=tk.X, expand=True)

        export_btn = tk.Button(
            sidebar, text="📤 Export This Chat", bg="#1e293b", fg="#cbd5e1",
            font=("Segoe UI", 8), relief=tk.FLAT, bd=0, padx=6, pady=4,
            cursor="hand2", command=self._export_current_conversation
        )
        export_btn.pack(fill=tk.X, padx=8, pady=(2, 10))

    def _build_right_sidebar(self, sidebar: tk.Frame):
        # Create a scrollable container for the right sidebar so on all screens, all items are reachable
        self.right_canvas = tk.Canvas(sidebar, bg=SIDEBAR_BG, highlightthickness=0, bd=0)
        self.right_scrollbar = tk.Scrollbar(sidebar, orient=tk.VERTICAL, command=self.right_canvas.yview)
        self.right_canvas.configure(yscrollcommand=self.right_scrollbar.set)

        self.right_scrollbar.pack(side=tk.RIGHT, fill=tk.Y)
        self.right_canvas.pack(side=tk.LEFT, fill=tk.BOTH, expand=True)

        content = tk.Frame(self.right_canvas, bg=SIDEBAR_BG)
        self.right_canvas_window = self.right_canvas.create_window((0, 0), window=content, anchor="nw")
        self.right_content = content

        def _on_r_configure(e=None):
            self.right_canvas.configure(scrollregion=self.right_canvas.bbox("all"))

        def _on_r_canvas_resize(e):
            self.right_canvas.itemconfig(self.right_canvas_window, width=e.width)
            self.right_canvas.configure(scrollregion=self.right_canvas.bbox("all"))

        content.bind("<Configure>", _on_r_configure)
        self.right_canvas.bind("<Configure>", _on_r_canvas_resize)

        def _r_scroll(e):
            if e.delta:
                self.right_canvas.yview_scroll(int(-1 * (e.delta / 120)), "units")

        def _bind_r_scroll(widget):
            widget.bind("<MouseWheel>", _r_scroll, add="+")
            for ch in widget.winfo_children():
                _bind_r_scroll(ch)

        self.right_canvas.bind("<MouseWheel>", _r_scroll)
        content.bind("<MouseWheel>", _r_scroll)
        sidebar.bind("<Enter>", lambda e: self.bind_all("<MouseWheel>", _r_scroll))
        sidebar.bind("<Leave>", lambda e: self.unbind_all("<MouseWheel>"))

        avatar_frame = tk.Frame(content, bg=SIDEBAR_BG, pady=10)
        avatar_frame.pack(fill=tk.X, padx=8)

        self.avatar_canvas = tk.Canvas(avatar_frame, width=230, height=120, bg="#111c34", highlightthickness=1, highlightbackground="#1e293b")
        self.avatar_canvas.pack()
        self._render_avatar()

        self.persona_quote_lbl = tk.Label(
            content, text="\"Here with you. Take your time.\"",
            bg=SIDEBAR_BG, fg=TEXT_SUBDUE, font=("Segoe UI", 9, "italic")
        )
        self.persona_quote_lbl.pack(pady=(4, 6))

        self.therapist_alert_frame = tk.LabelFrame(
            content, text=" ⚠️ Professional Support Advisory ",
            bg="#2a1215", fg="#fca5a5", font=("Segoe UI", 9, "bold"),
            relief=tk.SOLID, bd=1, padx=8, pady=8
        )
        tk.Label(
            self.therapist_alert_frame,
            text="We noticed prolonged heavy stress across your messages. Please consider speaking with our campus counselor or a therapist.",
            bg="#2a1215", fg="#fecaca", font=("Segoe UI", 8),
            wraplength=210, justify=tk.LEFT
        ).pack(anchor="w", pady=(0, 6))

        tk.Button(
            self.therapist_alert_frame, text="View Campus Counselor & Helplines",
            bg="#b91c1c", fg="#ffffff", font=("Segoe UI", 8, "bold"),
            relief=tk.FLAT, bd=0, padx=6, pady=4, cursor="hand2",
            command=self._show_helplines
        ).pack(fill=tk.X)

        # Gentle Mindfulness / Self-Care Corner (Non-stressful, calming tools)
        care_frame = tk.LabelFrame(
            content, text=" 🌿 Self-Care Space ",
            bg=CARD_BG, fg=ACCENT_HOVER, font=("Segoe UI", 9, "bold"),
            relief=tk.SOLID, bd=1, padx=10, pady=10
        )
        care_frame.pack(fill=tk.BOTH, expand=True, padx=8, pady=6)

        tk.Label(
            care_frame,
            text="Take slow breaths.\nThere is no pressure here.\nLay down your burdens at your own pace.",
            bg=CARD_BG, fg=TEXT_SUBDUE, font=("Segoe UI", 9, "italic"),
            justify=tk.LEFT, wraplength=210
        ).pack(anchor="w", pady=(0, 12))

        # Quick access calming action buttons
        tk.Button(
            care_frame, text="🧘 4-7-8 Breathing Guide",
            bg="#0891b2", fg="#ffffff", font=("Segoe UI", 9, "bold"),
            relief=tk.FLAT, bd=0, padx=8, pady=6, cursor="hand2",
            command=self._show_breathing
        ).pack(fill=tk.X, pady=3)

        tk.Button(
            care_frame, text="🏫 Campus Counselor Info",
            bg="#0d9488", fg="#ffffff", font=("Segoe UI", 9, "bold"),
            relief=tk.FLAT, bd=0, padx=8, pady=6, cursor="hand2",
            command=self._show_helplines
        ).pack(fill=tk.X, pady=3)

        tk.Button(
            care_frame, text="🆘 24/7 Crisis Helplines",
            bg="#1e293b", fg="#cbd5e1", font=("Segoe UI", 9),
            relief=tk.FLAT, bd=0, padx=8, pady=6, cursor="hand2",
            command=self._show_helplines
        ).pack(fill=tk.X, pady=3)

        _bind_r_scroll(content)

    def _render_avatar(self):
        self.avatar_canvas.delete("all")
        if self.current_persona == "Alpha":
            self.avatar_canvas.create_oval(85, 10, 145, 70, fill="#1e3a8a", outline="#38bdf8", width=2)
            self.avatar_canvas.create_text(115, 40, text="👦", font=("Segoe UI", 22))
            self.avatar_canvas.create_text(115, 85, text="Alpha", fill="#38bdf8", font=("Segoe UI", 11, "bold"))
            self.avatar_canvas.create_text(115, 105, text="Protective • Grounded • Supportive", fill=TEXT_SUBDUE, font=("Segoe UI", 7))
        else:
            self.avatar_canvas.create_oval(85, 10, 145, 70, fill="#831843", outline="#f472b6", width=2)
            self.avatar_canvas.create_text(115, 40, text="👧", font=("Segoe UI", 22))
            self.avatar_canvas.create_text(115, 85, text="Steffy", fill="#f472b6", font=("Segoe UI", 11, "bold"))
            self.avatar_canvas.create_text(115, 105, text="Gentle • Empathetic • Attentive", fill=TEXT_SUBDUE, font=("Segoe UI", 7))

    def _on_canvas_resize(self, event):
        self.chat_canvas.itemconfig(self.chat_canvas_window, width=event.width)
        self.chat_canvas.configure(scrollregion=self.chat_canvas.bbox("all"))

    def _on_messages_frame_configure(self, event=None):
        self.chat_canvas.configure(scrollregion=self.chat_canvas.bbox("all"))

    def _on_chat_mousewheel(self, event):
        if event.delta:
            self.chat_canvas.yview_scroll(int(-1 * (event.delta / 120)), "units")

    def _bind_main_scroll(self, widget):
        def _scroll(e):
            if e.delta:
                self.chat_canvas.yview_scroll(int(-1 * (e.delta / 120)), "units")
        def _up(e):
            self.chat_canvas.yview_scroll(-1, "units")
        def _down(e):
            self.chat_canvas.yview_scroll(1, "units")

        widget.bind("<MouseWheel>", _scroll, add="+")
        widget.bind("<Button-4>", _up, add="+")
        widget.bind("<Button-5>", _down, add="+")
        for child in widget.winfo_children():
            self._bind_main_scroll(child)

    def _scroll_bottom(self):
        self.messages_frame.update_idletasks()
        self.chat_canvas.configure(scrollregion=self.chat_canvas.bbox("all"))
        self.chat_canvas.yview_moveto(1.0)

    # ------------------------------------------------------------------
    # Persona & Frontend Controls Actions
    # ------------------------------------------------------------------

    def _toggle_persona(self):
        if self.current_persona == "Alpha":
            self.current_persona = "Steffy"
            self.persona_btn.config(text="👧 Steffy (Female)", bg="#831843")
            self.persona_quote_lbl.config(text="\"I'm right here with you, da. You are safe.\"")
        else:
            self.current_persona = "Alpha"
            self.persona_btn.config(text="👦 Alpha (Male)", bg="#1e293b")
            self.persona_quote_lbl.config(text="\"Take your time, bro. We'll figure this out.\"")

        self._render_avatar()
        self.status_var.set(f"Switched to {self.current_persona}. Language: English & Tanglish.")

    def _on_length_changed(self, event=None):
        self.output_length = self.length_var.get()
        self.status_var.set(f"Response length set to: {self.output_length}")

    def _open_model_picker(self):
        """Quick popup allowing selection from installed Ollama models."""
        models = OllamaClient.list_models()
        if not models:
            messagebox.showwarning("Models", "No models detected from Ollama yet. Retrying connection...", parent=self)
            self.ollama_available = ensure_ollama_running()
            models = OllamaClient.list_models()

        if not models:
            messagebox.showerror("Error", "Could not connect to Ollama. Make sure C:\\ollama-ipex is intact.", parent=self)
            return

        picker = tk.Toplevel(self)
        picker.title("Select Model")
        picker.geometry("340x260")
        picker.configure(bg=BG_DARK)
        picker.transient(self)
        picker.grab_set()

        tk.Label(picker, text="Installed Ollama Models", bg=BG_DARK, fg="#ffffff", font=("Segoe UI", 11, "bold")).pack(pady=10)

        lb = tk.Listbox(picker, bg=INPUT_BG, fg="#ffffff", selectbackground=ACCENT_TEAL, selectforeground="#ffffff", font=("Segoe UI", 10), bd=0)
        lb.pack(fill=tk.BOTH, expand=True, padx=16, pady=6)

        for m in models:
            lb.insert(tk.END, m)
            if m == self.model_name:
                lb.selection_set(tk.END)

        def _select():
            sel = lb.curselection()
            if sel:
                self.model_name = models[sel[0]]
                self.model_btn.config(text=f"⚡ {self.model_name}")
                self.status_var.set(f"Model set to {self.model_name}")
            picker.destroy()

        tk.Button(picker, text="Use Model", bg=ACCENT_TEAL, fg="#ffffff", font=("Segoe UI", 9, "bold"), relief=tk.FLAT, command=_select).pack(pady=10)

    def _show_breathing(self):
        BreathingGuideModal(self)

    def _show_helplines(self):
        HelplineDirectoryModal(self)

    def _clear_chat(self):
        conv = self._active_conv()
        if messagebox.askyesno("Clear Chat", "Clear messages in this chat?", parent=self):
            for child in self.messages_frame.winfo_children():
                child.destroy()
            conv["messages"] = []
            self.tracker.reset()
            self._update_sidebar_metrics([], False)
            self._save_conversations()
            self._send_initial_greeting()
            self._scroll_bottom()

    def _open_settings(self):
        dlg = tk.Toplevel(self)
        dlg.title("⚙ Settings")
        dlg.geometry("400x320")
        dlg.configure(bg=BG_DARK)
        dlg.transient(self)
        dlg.grab_set()

        tk.Label(dlg, text="Settings", bg=BG_DARK, fg="#ffffff", font=("Segoe UI", 12, "bold")).pack(pady=10)
        f = tk.Frame(dlg, bg=BG_DARK, padx=16)
        f.pack(fill=tk.BOTH, expand=True)

        tk.Label(f, text="Ollama Model Name:", bg=BG_DARK, fg=TEXT_SUBDUE, font=("Segoe UI", 9)).pack(anchor="w", pady=(6, 2))
        model_entry = tk.Entry(f, bg=INPUT_BG, fg="#ffffff", insertbackground="#ffffff", relief=tk.FLAT)
        model_entry.insert(0, self.model_name)
        model_entry.pack(fill=tk.X, pady=(0, 8))

        models = OllamaClient.list_models()
        if models:
            tk.Label(f, text=f"Detected locally: {', '.join(models[:4])}", bg=BG_DARK, fg="#34d399", font=("Segoe UI", 8)).pack(anchor="w", pady=(0, 8))

        def _save():
            self.model_name = model_entry.get().strip() or self.model_name
            self.model_btn.config(text=f"⚡ {self.model_name}")
            dlg.destroy()

        tk.Button(f, text="Save & Apply", bg=ACCENT_TEAL, fg="#ffffff", font=("Segoe UI", 10, "bold"), relief=tk.FLAT, command=_save).pack(pady=12)

    # ------------------------------------------------------------------
    # Messaging & Bubble System
    # ------------------------------------------------------------------

    def _send_initial_greeting(self):
        now = datetime.datetime.now().strftime("%I:%M %p")
        name_mention = ""
        if self.about_text.strip():
            first_line = self.about_text.strip().split("\n")[0]
            if "name" in first_line.lower():
                name_mention = f" I have your profile in mind."
        if self.current_persona == "Alpha":
            action_cue = "*settles in calmly, offering a warm, steady, and welcoming nod*"
        else:
            action_cue = "*takes a gentle breath, offering a warm and soothing presence*"
        greeting = (
            f"{action_cue}\n"
            f"Hello! I am {self.current_persona}, your personal mental wellness companion.{name_mention} "
            f"This is a private, confidential space where you can talk to me in English or Tanglish. How are you feeling right now?"
        )
        self._add_bubble(self.current_persona, greeting, now)

    def _add_bubble(self, role: str, text: str, timestamp: str = "") -> tk.Label:
        if not timestamp:
            timestamp = datetime.datetime.now().strftime("%I:%M %p")

        outer = tk.Frame(self.messages_frame, bg=BG_PANEL)
        outer.pack(fill=tk.X, padx=14, pady=6)

        is_user = (role == "User")
        align = "e" if is_user else "w"
        bubble_bg = USER_BUBBLE if is_user else BOT_BUBBLE
        text_color = USER_TEXT if is_user else BOT_TEXT

        bubble_container = tk.Frame(outer, bg=BG_PANEL)
        bubble_container.pack(anchor=align, fill=tk.NONE)

        name_color = USER_NAME_CLR if is_user else (BOT_NAME_ALPHA if role == "Alpha" else BOT_NAME_STEFFY)
        role_label_text = "YOU" if is_user else role.upper()
        tk.Label(
            bubble_container, text=role_label_text,
            bg=BG_PANEL, fg=name_color, font=("Segoe UI", 8, "bold")
        ).pack(anchor=align, padx=4)

        bubble = tk.Frame(bubble_container, bg=bubble_bg, padx=14, pady=10)
        bubble.pack(anchor=align, pady=2)

        msg_lbl = tk.Label(
            bubble, text=text, bg=bubble_bg, fg=text_color,
            font=("Segoe UI", 10), wraplength=480, justify=tk.LEFT
        )
        msg_lbl.pack(anchor="w")

        tk.Label(
            bubble_container, text=timestamp,
            bg=BG_PANEL, fg=TIMESTAMP_CLR, font=("Segoe UI", 7)
        ).pack(anchor=align, padx=4)

        self._bind_main_scroll(outer)
        self._scroll_bottom()
        return msg_lbl

    # ------------------------------------------------------------------
    # Message Dispatch & LLM Integration
    # ------------------------------------------------------------------

    def _send_message(self):
        user_text = self.input_var.get().strip()
        if not user_text or self.is_generating:
            return

        self.input_var.set("")
        timestamp = datetime.datetime.now().strftime("%I:%M %p")
        self._add_bubble("User", user_text, timestamp)

        conv = self._active_conv()
        conv["messages"].append({"role": "user", "text": user_text, "time": timestamp})
        conv["updated"] = datetime.datetime.now().isoformat()

        if conv["title"] == "New Chat":
            clean_title = re.sub(r'[\r\n\t]+', ' ', user_text).strip()
            conv["title"] = clean_title[:24] + ("..." if len(clean_title) > 24 else "")
            self._refresh_conv_list()

        concerns, is_crisis, therapist_warn = self.tracker.analyze_message(user_text)
        self._update_sidebar_metrics(concerns, therapist_warn)

        if is_crisis:
            self.after(500, self._show_helplines)

        self.is_generating = True
        self.status_var.set(f"{self.current_persona} is thinking with {self.model_name}...")
        threading.Thread(
            target=self._generate_reply_worker,
            args=(user_text, concerns, is_crisis, therapist_warn),
            daemon=True
        ).start()

    def _update_sidebar_metrics(self, concerns: List[str], therapist_warn: bool):
        # Background pattern tracker runs silently without stressing the user with clinical metrics
        if therapist_warn and not self.therapist_alert_frame.winfo_ismapped():
            self.therapist_alert_frame.pack(fill=tk.X, padx=8, pady=6, after=self.persona_quote_lbl)
        elif not therapist_warn and self.therapist_alert_frame.winfo_ismapped():
            self.therapist_alert_frame.pack_forget()

    def _generate_reply_worker(
        self, user_text: str, concerns: List[str], is_crisis: bool, therapist_warn: bool
    ):
        preset = LENGTH_PRESETS.get(self.output_length, LENGTH_PRESETS["Balanced"])
        system_base = ALPHA_SYSTEM_PROMPT if self.current_persona == "Alpha" else STEFFY_SYSTEM_PROMPT
        dynamic_rag_info = get_dynamic_context()

        system_content = f"{system_base}\n{dynamic_rag_info}\nResponse Length Guide: {preset['instruction']}\n"
        if self.about_text.strip():
            system_content += (
                f"\n## ABOUT THE USER (Personal Profile & Needs):\n"
                f"{self.about_text.strip()}\n"
                f"Keep this in mind naturally — honor their background, needs, and language preference.\n"
            )

        if therapist_warn:
            system_content += (
                "\n## IMPORTANT PATTERN ADVISORY:\n"
                "The user has shown persistent or high emotional distress over multiple messages. "
                "Gently and warmly normalize seeking help, and encourage them to connect with our campus counselor "
                "or a professional therapist for human support. Avoid clinical jargon or alarming them.\n"
            )

        tanglish_hint = resolve_tanglish_meaning(user_text)
        if tanglish_hint:
            system_content += f"\n## TANGLISH CLARIFICATION & RESPONSE GUIDELINES:\n{tanglish_hint}\n"

        messages = [{"role": "system", "content": system_content}]
        conv = self._active_conv()
        recent_messages = conv["messages"][-8:]
        for m in recent_messages:
            messages.append({"role": m["role"], "content": m["text"]})

        options = {
            "temperature": preset["temperature"],
            "num_predict": preset["tokens"]
        }

        timestamp = datetime.datetime.now().strftime("%I:%M %p")

        def _init_bubble():
            return self._add_bubble(self.current_persona, "...", timestamp)

        bubble_lbl_ref = [None]
        self.after(0, lambda: bubble_lbl_ref.__setitem__(0, _init_bubble()))
        time.sleep(0.05)

        accumulated_text = []

        def _on_token(token: str):
            accumulated_text.append(token)
            full_text = "".join(accumulated_text)
            self.after(0, lambda: self._update_stream_bubble(bubble_lbl_ref[0], full_text))

        success = False
        # Try Ollama (auto-start if needed)
        if not _ping_ollama():
            ensure_ollama_running()

        try:
            full_reply = OllamaClient.stream_chat(
                model=self.model_name,
                messages=messages,
                options=options,
                on_token=_on_token
            )
            success = bool(full_reply.strip())
        except Exception:
            success = False

        if not success:
            fallback_text = generate_offline_response(
                self.current_persona, user_text, concerns, is_crisis, therapist_warn
            )
            for word in fallback_text.split(" "):
                _on_token(word + " ")
                time.sleep(0.03)

        final_content = "".join(accumulated_text).strip()
        final_content = format_embodied_two_line_response(final_content, self.current_persona)
        self.after(0, lambda: self._update_stream_bubble(bubble_lbl_ref[0], final_content))
        conv["messages"].append({"role": "assistant", "text": final_content, "time": timestamp})
        conv["updated"] = datetime.datetime.now().isoformat()
        self._save_conversations()

        self.after(0, self._finish_generation)

    def _update_stream_bubble(self, lbl: Optional[tk.Label], text: str):
        if lbl and lbl.winfo_exists():
            lbl.config(text=text)
            self._scroll_bottom()

    def _finish_generation(self):
        self.is_generating = False
        self.status_var.set(f"{self.current_persona} is ready ({self.model_name}). 100% confidential & local.")

# ---------------------------------------------------------------------------
# Application Entry Point
# ---------------------------------------------------------------------------

def main():
    parser = argparse.ArgumentParser(description="Serene Mind — AI Mental Health Companion")
    parser.add_argument("--model", type=str, default=None, help="Specify custom Ollama model")
    args = parser.parse_args()

    app = WellnessApp()
    if args.model:
        app.model_name = args.model
        app.model_btn.config(text=f"⚡ {app.model_name}")

    app.mainloop()

if __name__ == "__main__":
    main()
