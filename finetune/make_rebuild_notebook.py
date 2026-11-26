"""Builds rebuild_gguf_colab.ipynb: turns a trained adapter zip that is already in Google Drive
into a merged q8_0 GGUF in Drive, WITHOUT retraining (~25 min on a free T4).
Edit VERSION below (or in the notebook) and run all cells.

Run:  python make_rebuild_notebook.py
"""
import json
from pathlib import Path

VERSION = "v2"

cells = []


def md(t):
    cells.append({"cell_type": "markdown", "metadata": {}, "source": t.strip("\n")})


def code(t):
    cells.append({"cell_type": "code", "metadata": {}, "execution_count": None, "outputs": [], "source": t.strip("\n")})


md(f"""
# Rebuild the Serene {VERSION} GGUF from the adapter in Drive (no retraining)
Runtime → Change runtime type → **T4 GPU**, then **Run all**. Allow the Drive pop-up if it appears.
Make sure Drive has ~9 GB free (empty the Bin first).
""")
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
DRIVE_NAME = f"serene-{{VERSION}}-stheno-q8_0.gguf"
from google.colab import drive
import shutil, os
drive.mount("/content/drive")
shutil.copy(f"/content/drive/MyDrive/{{ZIP}}", ZIP)
!unzip -o -q {{ZIP}}
print(os.listdir(ADAPTER_DIR))
""")
code("""
from unsloth import FastLanguageModel
model, tokenizer = FastLanguageModel.from_pretrained(model_name=ADAPTER_DIR, max_seq_length=2048,
                                                     load_in_4bit=False, dtype=None)
print("loaded base + adapter")
""")
code("""
model.save_pretrained_gguf(GGUF_DIR, tokenizer, quantization_method="q8_0")
import glob
gguf_files = glob.glob(f"{GGUF_DIR}*/*.gguf")
print(gguf_files)
assert gguf_files, "No GGUF found"
""")
code("""
src = gguf_files[0]
shutil.copy(src, f"/content/drive/MyDrive/{DRIVE_NAME}")
print("Copied", src, os.path.getsize(src), "bytes ->", DRIVE_NAME)
drive.flush_and_unmount()
print("Flushed to Drive.")
""")

nb = {"cells": cells, "metadata": {"accelerator": "GPU", "colab": {"provenance": [], "gpuType": "T4"},
                                   "kernelspec": {"display_name": "Python 3", "name": "python3"},
                                   "language_info": {"name": "python"}}, "nbformat": 4, "nbformat_minor": 0}
out = Path(__file__).with_name("rebuild_gguf_colab.ipynb")
out.write_text(json.dumps(nb, indent=1), encoding="utf-8")
print("Wrote", out)
