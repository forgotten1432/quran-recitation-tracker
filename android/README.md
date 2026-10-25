# Android app

This is the offline Android client for Quran Recitation Tracker. It records one selected ayah at a time, runs the Quran-tuned Arabic Whisper model locally through whisper.cpp, and compares the recognized tashkeel with the bundled Tanzil text.

See the repository README for setup and build instructions. Generate the model asset with `python scripts/prepare_android_model.py` before building. The large model file is intentionally gitignored; the release APK contains it.

The recognizer returns an estimate. It does not evaluate tajweed, makhraj, or recitation timing.
