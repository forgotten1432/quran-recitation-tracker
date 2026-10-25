# Android app

This is the offline Android client for Quran Recitation Tracker. While one selected ayah is being read, it sends the accumulated microphone audio to the Quran-tuned Arabic Whisper model about every three seconds and updates the word/tashkeel comparison against the bundled Tanzil text. Stopping performs one final comparison and marks any remaining words as skipped.

See the repository README for setup and build instructions. Generate the model asset with `python scripts/prepare_android_model.py` before building. The large model file is intentionally gitignored; the release APK contains it.

This is near-live partial recognition, not token-by-token streaming: Whisper reprocesses the audio from the start at each update, so feedback latency depends on the phone and temporary ASR errors can change the counts. The recognizer returns an estimate. It does not evaluate tajweed, makhraj, or recitation timing.

In v0.1.2, a wrong word is counted once as a replacement error instead of twice as both a skipped and an extra word. During live tracking, unrecited trailing words remain pending; only after stopping are they reported as omissions.

The memorization screen hides both the reference ayah and the recognized Arabic transcript. It shows only progress and word/haraka difference counts; reference text remains internal for comparison.
