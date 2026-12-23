"""Download the offline Quran ONNX ASR model and sherpa-onnx Android AAR.

Fetches:
- Abdou/quran-asr-small (`model.int8.onnx`, `tokens.txt`, `LICENSE`) from Hugging Face (MIT)
- `sherpa-onnx-static-link-onnxruntime-2.0.4.aar` from k2-fsa/sherpa-onnx releases
"""
from __future__ import annotations

import argparse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS_DIR = ROOT / "android" / "app" / "src" / "main" / "assets"
MODELS_DIR = ASSETS_DIR / "models"
LIBS_DIR = ROOT / "android" / "app" / "libs"

MODEL_REPO = "Abdou/quran-asr-small"
SHERPA_VERSION = "2.0.4"

ARTIFACTS = [
    (
        f"https://huggingface.co/{MODEL_REPO}/resolve/main/model.int8.onnx",
        MODELS_DIR / "quran-asr-small.int8.onnx",
        20_000_000,
    ),
    (
        f"https://huggingface.co/{MODEL_REPO}/resolve/main/tokens.txt",
        MODELS_DIR / "tokens.txt",
        50,
    ),
    (
        f"https://huggingface.co/{MODEL_REPO}/resolve/main/LICENSE",
        ASSETS_DIR / "ASR_MODEL_LICENSE.txt",
        100,
    ),
    (
        f"https://github.com/k2-fsa/sherpa-onnx/releases/download/v{SHERPA_VERSION}/"
        f"sherpa-onnx-static-link-onnxruntime-{SHERPA_VERSION}.aar",
        LIBS_DIR / f"sherpa-onnx-{SHERPA_VERSION}.aar",
        20_000_000,
    ),
]


def download_file(url: str, destination: Path, min_bytes: int, force: bool = False) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    if not force and destination.is_file() and destination.stat().st_size >= min_bytes:
        print(f"Hazır (atlandı): {destination.relative_to(ROOT)} ({destination.stat().st_size / 1_000_000:.1f} MB)")
        return

    print(f"İndiriliyor: {url}")
    req = urllib.request.Request(url, headers={"User-Agent": "quran-recitation-tracker"})
    tmp_path = destination.with_suffix(destination.suffix + ".part")
    with urllib.request.urlopen(req) as resp, tmp_path.open("wb") as out:
        while chunk := resp.read(1024 * 1024):
            out.write(chunk)
    if tmp_path.stat().st_size < min_bytes:
        tmp_path.unlink(missing_ok=True)
        raise SystemExit(f"İndirilen dosya beklenenden küçük: {destination}")
    tmp_path.replace(destination)
    print(f"Tamamlandı: {destination.relative_to(ROOT)} ({destination.stat().st_size / 1_000_000:.1f} MB)")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--force", action="store_true", help="Re-download existing files")
    args = parser.parse_args()
    for url, dest, min_bytes in ARTIFACTS:
        download_file(url, dest, min_bytes, force=args.force)
    print("Android çevrimdışı ASR varlıkları hazır.")


if __name__ == "__main__":
    main()
