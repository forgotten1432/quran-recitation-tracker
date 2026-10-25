"""Quran text loading and conservative Arabic text normalization."""
from __future__ import annotations
import json
import unicodedata
from pathlib import Path
from typing import Any
ROOT = Path(__file__).resolve().parent.parent
DATA_PATH = ROOT / "data" / "quran.json"
ARABIC_MARKS = {chr(code) for code in range(0x0610, 0x061B)} | {chr(code) for code in range(0x064B, 0x0660)} | {"ـ", "ٰ", "ٖ", "ٗ", "٘", "ٙ", "ٚ", "ٛ", "ٜ"}
def strip_marks(text: str) -> str:
    """Remove Arabic marks for matching; never alter canonical display text."""
    return "".join(ch for ch in unicodedata.normalize("NFC", text) if ch not in ARABIC_MARKS and ch != "ـ").strip()
def marks_by_base(text: str) -> list[tuple[str, str]]:
    groups: list[tuple[str, str]] = []
    for ch in unicodedata.normalize("NFC", text):
        if ch in ARABIC_MARKS or ch == "ـ":
            if groups:
                base, marks = groups[-1]; groups[-1] = (base, marks + ch)
        else: groups.append((ch, ""))
    return groups
def load_quran() -> list[dict[str, Any]]:
    path = DATA_PATH if DATA_PATH.exists() else ROOT / "data" / "sample_fatiha.json"
    return json.loads(path.read_text(encoding="utf-8"))
def enrich_verse(verse: dict[str, Any]) -> dict[str, Any]:
    return {**verse, "words": [{"full": w, "search": strip_marks(w)} for w in verse["text"].split()]}
