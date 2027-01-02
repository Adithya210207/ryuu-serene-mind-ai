"""Uploads Serene_ryuu_v1 to Hugging Face (public model repo <user>/L3-Serene_ryuu_v1-GGUF;
L3 is short for Llama 3; Meta's licence asks for "Llama 3" itself, the owner chose L3).
Log in first, yourself:  hf auth login     Then:  py upload.py [--small-only]   (safe to re-run: it resumes)

Same approach as TQQ Chatbox's upload.py: this connection often resets requests to huggingface.co, so every
step retries, and Xet is switched off (classic large-file upload). The .gguf is hard-linked into the card
folder from ..\\finetune\\ollama\\serene-v1-stheno-q8_0.gguf (no 8.5 GB copy).
"""
import os, sys, time
os.environ.setdefault("HF_HUB_DISABLE_XET", "1")          # must be set before importing huggingface_hub
from huggingface_hub import HfApi

HERE = os.path.dirname(os.path.abspath(__file__))
SOURCE = os.path.join(os.path.dirname(HERE), "finetune", "ollama", "serene-v1-stheno-q8_0.gguf")
FOLDER = os.path.join(HERE, "Serene_ryuu_v1-GGUF")
NAME = "Serene_ryuu_v1"
SMALL_ONLY = "--small-only" in sys.argv
api = HfApi()


def retry(what, fn, tries=40):
    for k in range(1, tries + 1):
        try:
            return fn()
        except Exception as e:
            msg = str(e).splitlines()[0][:120]
            if k == tries:
                raise
            wait = min(60, 3 * k)
            print(f"  {what}: try {k} failed ({msg}); retrying in {wait}s", flush=True)
            time.sleep(wait)


user = retry("login check", lambda: api.whoami()["name"])
print("logged in as:", user, flush=True)
repo = f"{user}/L3-{NAME}-GGUF"
retry("create repo", lambda: api.create_repo(repo, repo_type="model", private=False, exist_ok=True))
print(f"{repo}: page files ...", flush=True)
retry("page files", lambda: api.upload_folder(repo_id=repo, repo_type="model", folder_path=FOLDER,
                                              allow_patterns=["README.md", "Modelfile", "portrait.jpg",
                                                              "LLAMA3_LICENSE.txt", "Notice.txt"],
                                              commit_message=f"{NAME}: model card, Modelfile and portrait"))
if SMALL_ONLY:
    print(f"OK (small files) https://huggingface.co/{repo}", flush=True)
    sys.exit(0)
gguf = os.path.join(FOLDER, f"{NAME}.gguf")
if not os.path.exists(gguf):
    os.link(SOURCE, gguf)                                   # hard link, no copy
print(f"{repo}: uploading {NAME}.gguf (8.5 GB) ...", flush=True)
retry("model file", lambda: api.upload_large_folder(repo_id=repo, repo_type="model", folder_path=FOLDER,
                                                    allow_patterns=["*.gguf"]), tries=20)
print(f"DONE {repo}  https://huggingface.co/{repo}", flush=True)
print("ALL DONE", flush=True)
