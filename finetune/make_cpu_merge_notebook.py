"""Builds cpu_merge_colab.ipynb: merges a Serene LoRA adapter (zip in Google Drive) into the
original Stheno weights and converts to a q8_0 GGUF, on a CPU-only Colab runtime.
Use it when Colab's free GPU quota is used up. No retraining, no GPU.

How the merge works: for every LoRA target layer, W_merged = W + (B @ A) * (lora_alpha / r),
done one safetensors shard at a time so it fits in ~12 GB RAM. Then llama.cpp's
convert_hf_to_gguf.py writes the q8_0 GGUF, which is copied to Drive.

Run:  python make_cpu_merge_notebook.py   (edit VERSION first)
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
# Serene {VERSION}: merge the LoRA into Stheno and export q8_0 GGUF on CPU (no GPU needed)
Runtime type: **CPU** is fine. Run all. Needs ~9 GB free in Google Drive.
""")
code("""
!git clone -q --depth 1 https://github.com/ggml-org/llama.cpp
!pip install -q -r llama.cpp/requirements/requirements-convert_hf_to_gguf.txt
!pip install -q huggingface_hub safetensors
""")
code(f"""
VERSION = "{VERSION}"
ZIP = f"serene_{{VERSION}}_lora_8bit_r16_2ep.zip"
ADAPTER_DIR = f"serene_{{VERSION}}_lora"
OUT = f"serene-{{VERSION}}-stheno-q8_0.gguf"
from google.colab import drive
import shutil, os
drive.mount("/content/drive")
shutil.copy(f"/content/drive/MyDrive/{{ZIP}}", ZIP)
!unzip -o -q {{ZIP}}
print(sorted(os.listdir(ADAPTER_DIR)))
""")
code("""
from huggingface_hub import snapshot_download
base = snapshot_download("Sao10K/L3-8B-Stheno-v3.2", local_dir="base",
                         allow_patterns=["*.safetensors", "*.json", "tokenizer*"])
print(sorted(os.listdir(base)))
""")
code("""
import json, glob, torch
from safetensors.torch import load_file, save_file
cfg = json.load(open(f"{ADAPTER_DIR}/adapter_config.json"))
assert not cfg.get("use_dora") and not cfg.get("modules_to_save"), cfg
scale = cfg["lora_alpha"] / ((cfg["r"] ** 0.5) if cfg.get("use_rslora") else cfg["r"])
lora = load_file(f"{ADAPTER_DIR}/adapter_model.safetensors")
pairs = {}
for k, v in lora.items():
    for part in ("A", "B"):
        tag = f".lora_{part}.weight"
        if k.endswith(tag):
            pairs.setdefault(k[: -len(tag)], {})[part] = v
delta = {p.replace("base_model.model.", "", 1) + ".weight": d for p, d in pairs.items()}
print("LoRA layers:", len(delta), "scale:", scale)

os.makedirs("merged", exist_ok=True)
done = 0
for shard in sorted(glob.glob("base/*.safetensors")):
    t = load_file(shard)
    for k in list(t.keys()):
        if k in delta:
            W = t[k]
            d = delta[k]
            t[k] = (W.float() + (d["B"].float() @ d["A"].float()) * scale).to(W.dtype)
            done += 1
    save_file(t, "merged/" + os.path.basename(shard), metadata={"format": "pt"})
    del t
    print("merged", os.path.basename(shard), done)
assert done == len(delta), f"only {done} of {len(delta)} layers matched"
for f in glob.glob("base/*.json") + glob.glob("base/tokenizer*"):
    shutil.copy(f, "merged/")
print("MERGE OK:", done, "layers")
""")
code("""
!python llama.cpp/convert_hf_to_gguf.py merged --outtype q8_0 --outfile {OUT}
print(os.path.getsize(OUT), "bytes")
""")
code("""
shutil.copy(OUT, f"/content/drive/MyDrive/{OUT}")
print("Copied", OUT, os.path.getsize(OUT), "bytes")
drive.flush_and_unmount()
print("Flushed to Drive.")
""")

nb = {"cells": cells, "metadata": {"colab": {"provenance": []},
                                   "kernelspec": {"display_name": "Python 3", "name": "python3"},
                                   "language_info": {"name": "python"}}, "nbformat": 4, "nbformat_minor": 0}
out = Path(__file__).with_name("cpu_merge_colab.ipynb")
out.write_text(json.dumps(nb, indent=1), encoding="utf-8")
print("Wrote", out)
