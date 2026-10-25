from __future__ import annotations
import json
from pathlib import Path
from fastapi import FastAPI, WebSocket, WebSocketDisconnect
from starlette.websockets import WebSocketDisconnected
from fastapi.responses import FileResponse, HTMLResponse
from fastapi.staticfiles import StaticFiles
from app.align import compare_words
from app.asr import MODEL_ID, get_asr
from app.quran import enrich_verse, load_quran

app = FastAPI(title="Kur'an Okuyuş Takip MVP")
app.mount("/static", StaticFiles(directory="static"), name="static")
VERSES = [enrich_verse(v) for v in load_quran()]

@app.get("/", response_class=HTMLResponse)
async def home() -> str:
    return (Path(__file__).resolve().parent.parent / "static" / "index.html").read_text(encoding="utf-8")

@app.get("/sw.js")
async def service_worker() -> FileResponse:
    return FileResponse(Path(__file__).resolve().parent.parent / "static" / "sw.js", media_type="application/javascript", headers={"Service-Worker-Allowed": "/"})

@app.get("/api/verses")
async def verses(surah: int = 1, start: int = 1, end: int = 7) -> list[dict]:
    return [v for v in VERSES if v["surah"] == surah and start <= v["ayah"] <= end]

@app.post("/api/compare")
async def compare(payload: dict) -> dict:
    selected = {(int(v["surah"]), int(v["ayah"])) for v in payload.get("verses", [])}
    reference = [w["full"] for v in VERSES if (v["surah"], v["ayah"]) in selected for w in v["words"]]
    heard = str(payload.get("text", "")).split()
    return {"items": compare_words(reference, heard), "recognized": heard}

async def transcribe_chunk(chunk: bytes, ws: WebSocket, provider, sample_rate: int) -> None:
    try:
        await ws.send_json({"type":"status", "asr":"loading", "model":MODEL_ID})
        transcript = await provider.transcribe(chunk, sample_rate)
        await ws.send_json({"type":"status", "asr":"ready", "model":MODEL_ID})
        await ws.send_json({"type":"transcript", "text":transcript})
    except Exception as exc:
        await ws.send_json({"type":"error", "message":str(exc)})

@app.websocket("/ws/recite")
async def recite(ws: WebSocket) -> None:
    await ws.accept()
    provider = get_asr(); sample_rate = 16000; chunk_seconds = 2; buffer = bytearray()
    try:
        while True:
            message = await ws.receive()
            if message.get("text"):
                data = json.loads(message["text"])
                if data.get("type") == "flush" and buffer:
                    await transcribe_chunk(bytes(buffer), ws, provider, sample_rate)
                    buffer.clear()
                    continue
                if "verses" in data: ws.selected_verses = data["verses"]
                if data.get("type") == "config":
                    sample_rate = int(data.get("sampleRate", 16000))
                    chunk_seconds = max(1, min(20, int(data.get("chunkSeconds", 2))))
                    buffer.clear()
                    await ws.send_json({"type":"status", "connected":True, "sampleRate":sample_rate, "asr":"ready", "model":MODEL_ID})
                elif data.get("type") == "demo":
                    selected = {(int(v["surah"]), int(v["ayah"])) for v in data.get("verses", [])}
                    ref = [w["full"] for v in VERSES if (v["surah"], v["ayah"]) in selected for w in v["words"]]
                    heard = str(data.get("text", "")).split()
                    await ws.send_json({"type":"result", "items":compare_words(ref, heard), "recognized":heard})
                continue
            chunk = message.get("bytes")
            if chunk:
                buffer.extend(chunk)
                window_bytes = sample_rate * chunk_seconds * 2
                while len(buffer) >= window_bytes:
                    chunk = bytes(buffer[:window_bytes])
                    del buffer[:window_bytes]
                    await transcribe_chunk(chunk, ws, provider, sample_rate)
    except (WebSocketDisconnect, WebSocketDisconnected):
        return
