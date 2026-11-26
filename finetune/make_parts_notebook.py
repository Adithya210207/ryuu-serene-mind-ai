"""Builds rebuild_from_parts_colab.ipynb: for a Google account whose Drive does NOT have the adapter.
Upload the adapter pieces (adapter_v2.part00 ... part16, made with `split -b 9400000`) to session
storage, then Run all on a T4: it joins + checks the zip, merges the LoRA into Stheno (Unsloth) and
writes a q8_0 GGUF, then copies it to this account's Drive.

Run:  python make_parts_notebook.py
"""
import json
from pathlib import Path

VERSION = "v2"
MD5 = "42809ca64d14e274d2f1bf7f1601cdcd"   # md5 of serene_v2_lora_8bit_r16_2ep.zip
cells = []


def md(t):
    cells.append({"cell_type": "markdown", "metadata": {}, "source": t.strip("\n")})


def code(t):
    cells.append({"cell_type": "code", "metadata": {}, "execution_count": None, "outputs": [], "source": t.strip("\n")})


md(f"# Serene {VERSION}: GGUF from uploaded adapter pieces (T4)")
code("!nvidia-smi")
code("""
%%capture
!pip install unsloth
""")
code(f"""
VERSION = "{VERSION}"
ZIP = f"serene_{{VERSION}}_lora_8bit_r16_2ep.zip"
ADAPTER_DIR = f"serene_{{VERSION}}_lora"
GGUF_DIR = f"serene{{VERSION}}_gguf"
OUT = f"serene-{{VERSION}}-stheno-q8_0.gguf"
!cat adapter_{{VERSION}}.part* > {{ZIP}}
md5 = !md5sum {{ZIP}}
print(md5)
assert md5[0].startswith("{MD5}"), "pieces don't add up: upload all 17 parts"
!unzip -o -q {{ZIP}}
""")
code("""
from unsloth import FastLanguageModel
model, tokenizer = FastLanguageModel.from_pretrained(model_name=ADAPTER_DIR, max_seq_length=2048,
                                                     load_in_4bit=False, dtype=None)
model.save_pretrained_gguf(GGUF_DIR, tokenizer, quantization_method="q8_0")
import glob, os
gguf_files = glob.glob(f"{GGUF_DIR}*/*.gguf")
print(gguf_files, [os.path.getsize(f) for f in gguf_files])
assert gguf_files
""")
code("""
from google.colab import drive
import shutil
drive.mount("/content/drive")
shutil.copy(gguf_files[0], f"/content/drive/MyDrive/{OUT}")
print("Copied", os.path.getsize(gguf_files[0]), "bytes ->", OUT)
drive.flush_and_unmount()
print("Flushed to Drive.")
""")

nb = {"cells": cells, "metadata": {"accelerator": "GPU", "colab": {"provenance": [], "gpuType": "T4"},
                                   "kernelspec": {"display_name": "Python 3", "name": "python3"},
                                   "language_info": {"name": "python"}}, "nbformat": 4, "nbformat_minor": 0}
out = Path(__file__).with_name("rebuild_from_parts_colab.ipynb")
out.write_text(json.dumps(nb, indent=1), encoding="utf-8")
print("Wrote", out)
