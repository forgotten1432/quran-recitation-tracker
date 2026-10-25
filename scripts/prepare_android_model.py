"""Export the Quran-tuned Hugging Face Whisper checkpoint for Android/whisper.cpp.

The upstream converter serializes Hugging Face fine-tuned Whisper weights as
FP16 GGML. We supply its mel-filter asset from the exact checkpoint processor
so the export does not depend on a separately downloaded Whisper package.
"""
from __future__ import annotations

import argparse
import os
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MODEL_ID = "NightPrince/stt-arabic-whisper-finetuned-diactires"
MODEL_REVISION = "4590ee2d9dff78fa8b6ee411c05aaa2360a26526"
CONVERTER = ROOT / "native" / "whisper.cpp" / "models" / "convert-h5-to-ggml.py"
OUTPUT_DIR = ROOT / "android" / "app" / "src" / "main" / "assets" / "models"


def find_local_checkpoint() -> Path | None:
    snapshot_root = (
        ROOT / "data" / "hf_cache" / "hub"
        / "models--NightPrince--stt-arabic-whisper-finetuned-diactires"
        / "snapshots"
    )
    pinned_snapshot = snapshot_root / MODEL_REVISION
    if (pinned_snapshot / "model.safetensors").is_file():
        return pinned_snapshot
    return None


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", type=Path, help="Local Hugging Face model directory")
    parser.add_argument("--output", type=Path, default=OUTPUT_DIR / "ggml-quran-f16.bin")
    args = parser.parse_args()

    if not CONVERTER.is_file():
        raise SystemExit("whisper.cpp eksik. Önce: git submodule update --init --recursive")

    model_path = args.model or find_local_checkpoint()
    env = os.environ.copy()
    env.setdefault("HF_HOME", str(ROOT / "data" / "hf_cache"))

    if model_path is None:
        # Download once into the repository-local cache; the cache is gitignored.
        from huggingface_hub import snapshot_download

        model_path = Path(snapshot_download(MODEL_ID, revision=MODEL_REVISION, cache_dir=env["HF_HOME"]))

    from transformers import AutoProcessor
    import numpy as np

    processor = AutoProcessor.from_pretrained(model_path, local_files_only=True)
    mel_filters = np.asarray(processor.feature_extractor.mel_filters).T
    args.output.parent.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="quran-whisper-export-") as temp_dir:
        whisper_root = Path(temp_dir) / "whisper"
        asset_dir = whisper_root / "whisper" / "assets"
        asset_dir.mkdir(parents=True)
        np.savez(asset_dir / "mel_filters.npz", mel_80=mel_filters)
        subprocess.run(
            [
                sys.executable,
                str(CONVERTER),
                str(model_path),
                str(whisper_root),
                str(args.output.parent),
            ],
            check=True,
            env=env,
        )
        generated = args.output.parent / "ggml-model.bin"
        if not generated.is_file() or generated.stat().st_size < 100_000_000:
            raise SystemExit("Model dışa aktarımı eksik veya beklenenden küçük.")
        if generated != args.output:
            generated.replace(args.output)

    print(f"Android modeli hazır: {args.output} ({args.output.stat().st_size / 1_000_000:.0f} MB)")


if __name__ == "__main__":
    main()
