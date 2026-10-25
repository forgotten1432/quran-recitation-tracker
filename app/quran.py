"""Quran text loading and conservative Arabic text normalization."""
from __future__ import annotations
import json
import unicodedata
from pathlib import Path
from typing import Any
ROOT = Path(__file__).resolve().parent.parent
DATA_PATH = ROOT / "data" / "quran.json"
ARABIC_MARKS = {chr(code) for code in range(0x0610, 0x061B)} | {chr(code) for code in range(0x064B, 0x0660)} | {"ـ", "ٰ", "ٖ", "ٗ", "٘", "ٙ", "ٚ", "ٛ", "ٜ"}

_LETTER_NORMALIZATION = str.maketrans({
    "آ": "ا", "أ": "ا", "إ": "ا", "ٱ": "ا",
    "ى": "ي", "ة": "ه",
})


def normalize_letter(text: str) -> str:
    """Fold common Uthmani/Imla'i spelling variants for matching only."""
    return text.translate(_LETTER_NORMALIZATION)


def strip_marks(text: str) -> str:
    """Remove Arabic marks for matching; never alter canonical display text."""
    plain = "".join(
        ch
        for ch in unicodedata.normalize("NFC", text)
        if ch not in ARABIC_MARKS and ch != "ـ"
    )
    return normalize_letter(plain).strip()


def normalized_word_variants(text: str) -> set[str]:
    """Return equivalent base spellings with dagger alif omitted or expanded."""
    normalized = unicodedata.normalize("NFC", text)
    without_dagger = strip_marks(normalized)
    with_dagger = normalize_letter("".join(
        "ا" if ch == "ٰ" else ch
        for ch in normalized
        if ch not in ARABIC_MARKS - {"ٰ"} and ch != "ـ"
    )).strip()
    return {without_dagger, with_dagger}


def words_match(first: str, second: str) -> bool:
    return bool(normalized_word_variants(first) & normalized_word_variants(second))


def marks_by_base(text: str, expand_dagger_alif: bool = False) -> list[tuple[str, str]]:
    groups: list[tuple[str, str]] = []
    for ch in unicodedata.normalize("NFC", text):
        if ch == "ٰ":
            if expand_dagger_alif:
                groups.append(("ا", ""))
            continue
        if ch in ARABIC_MARKS or ch == "ـ":
            if groups:
                base, marks = groups[-1]; groups[-1] = (base, marks + ch)
        else: groups.append((normalize_letter(ch), ""))
    return groups
def load_quran() -> list[dict[str, Any]]:
    path = DATA_PATH if DATA_PATH.exists() else ROOT / "data" / "sample_fatiha.json"
    return json.loads(path.read_text(encoding="utf-8"))
def enrich_verse(verse: dict[str, Any]) -> dict[str, Any]:
    return {**verse, "words": [{"full": w, "search": strip_marks(w)} for w in verse["text"].split()]}
