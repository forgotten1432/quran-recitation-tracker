"""Local Whisper ASR adapter for Quranic Arabic with tashkeel."""
from __future__ import annotations
import os
from pathlib import Path
from threading import Lock
from typing import Protocol

ROOT = Path(__file__).resolve().parent.parent
MODEL_ID = os.getenv("QURAN_ASR_MODEL", "NightPrince/stt-arabic-whisper-finetuned-diactires")
os.environ.setdefault("HF_HOME", str(ROOT / "data" / "hf_cache"))

class ASRProvider(Protocol):
    async def transcribe(self, pcm16: bytes, sample_rate: int = 16000) -> str: ...

class WhisperQuranASR:
    """Lazy-load model weights on first audio so the web UI can start quickly."""
    def __init__(self) -> None:
        self.processor = None
        self.model = None
        self.torch = None
        self.np = None
        self.device = "cpu"
        self._lock = Lock()

    def _load(self) -> None:
        if self.model is not None:
            return
        try:
            import numpy as np
            import torch
            from transformers import WhisperForConditionalGeneration, WhisperProcessor
        except ImportError as exc:
            raise RuntimeError("ASR paketleri kurulu değil. Sunucuyu yeniden başlatmadan önce: pip install -r requirements.txt") from exc
        self.torch, self.np = torch, np
        self.device = "mps" if torch.backends.mps.is_available() else "cpu"
        dtype = torch.float16 if self.device == "mps" else torch.float32
        model_cache = Path(os.environ["HF_HOME"]) / "hub" / f"models--{MODEL_ID.replace('/', '--')}" / "snapshots"
        cached_weights = next(model_cache.glob("*/model.safetensors"), None)
        source = str(cached_weights.parent) if cached_weights else MODEL_ID
        self.processor = WhisperProcessor.from_pretrained(source, local_files_only=cached_weights is not None)
        self.model = WhisperForConditionalGeneration.from_pretrained(
            source, dtype=dtype, local_files_only=cached_weights is not None
        ).to(self.device).eval()

    def transcribe_sync(self, pcm16: bytes, sample_rate: int = 16000) -> str:
        with self._lock:
            self._load()
            assert self.torch is not None and self.np is not None and self.processor is not None and self.model is not None
            audio = self.np.frombuffer(pcm16, dtype=self.np.int16).astype(self.np.float32) / 32768.0
            if audio.size == 0:
                return ""
            inputs = self.processor(audio, sampling_rate=sample_rate, return_tensors="pt")
            features = inputs.input_features.to(device=self.device, dtype=next(self.model.parameters()).dtype)
            with self.torch.inference_mode():
                # This checkpoint documents the Whisper `language`/`task` generation
                # arguments. Supplying forced_decoder_ids plus a long token cap can
                # bypass its saved generation settings and produce repeated junk tokens.
                ids = self.model.generate(features, language="arabic", task="transcribe")
            return self.processor.batch_decode(ids, skip_special_tokens=True)[0].strip()

    async def transcribe(self, pcm16: bytes, sample_rate: int = 16000) -> str:
        # Run CPU/GPU inference outside the event loop so the WebSocket stays responsive.
        import asyncio
        return await asyncio.to_thread(self.transcribe_sync, pcm16, sample_rate)

def get_asr() -> ASRProvider:
    return WhisperQuranASR()
