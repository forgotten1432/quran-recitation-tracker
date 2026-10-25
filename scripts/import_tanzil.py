"""Import Tanzil pipe-delimited lines (surah|ayah|text) without changing text."""
import json
from pathlib import Path
source = Path("data/quran-uthmani.txt")
if not source.exists():
    raise SystemExit("Önce Tanzil metnini data/quran-uthmani.txt konumuna koyun.")
verses = []
for line in source.read_text(encoding="utf-8").splitlines():
    if not line or line.startswith("#"):
        continue
    fields = line.split("|", 2)
    if len(fields) != 3:
        raise SystemExit(f"Beklenmeyen satır biçimi: {line[:80]}")
    surah, ayah, text = fields
    verses.append({"surah": int(surah), "ayah": int(ayah), "text": text})
if len(verses) < 7:
    raise SystemExit("Metin beklenenden kısa görünüyor; sure|ayet|metin biçimini doğrulayın.")
Path("data/quran.json").write_text(json.dumps(verses, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"{len(verses)} ayet içe aktarıldı; metin değiştirilmedi.")
