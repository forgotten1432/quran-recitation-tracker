# Android App (v0.2.0)

Offline Android client for Quran Recitation Tracker powered by **sherpa-onnx** and **Abdou/quran-asr-small** (33M Conformer-CTC INT8 ONNX, ~35 MB, MIT license).

## Key Features
- **Fast on-device ASR**: Runs fully offline on CPU in tens of milliseconds using `sherpa-onnx` (`model.int8.onnx` + `tokens.txt`), trained on 36 Hafs reciters and 283 hours of ordinary phone recordings (`tarteel-ai/tlog`).
- **Tarteel-style Smart Memorization Mode (Akıllı Ezber Modu)**: Words stay hidden as fixed-width pills and reveal as you recite across the entire selected ayah range, with automatic scrolling, one-tap word hints (`İpucu`), and a toggle to switch to open Mushaf mode.
- **Uthmani Normalization & Live Alignment**: Strips Tanzil's prepended Basmala from Ayah 1 (surahs 2..114), ignores optional leading Isti'adha/Basmala, handles Uthmani rasm variants and compound splits, and tracks progress monotonically without jumping ahead on repeated phrases.

## Build Instructions

Requires JDK 17+ and Android SDK (API 34). No NDK or CMake build is required.

```bash
python3 scripts/prepare_android_model.py
cd android
./gradlew :lib:testDebugUnitTest :app:assembleRelease
```

The release APK is written to `android/app/build/outputs/apk/release/quran-recitation-tracker-v0.2.0.apk`.
