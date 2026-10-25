from __future__ import annotations
import base64
import hashlib
import hmac
import json
import os
import secrets
import time
from pathlib import Path
from fastapi import FastAPI, HTTPException, Request, Response, WebSocket, WebSocketDisconnect
from starlette.websockets import WebSocketDisconnected
from fastapi.responses import FileResponse, HTMLResponse
from pydantic import BaseModel
from fastapi.staticfiles import StaticFiles
from app.align import compare_words
from app.asr import MODEL_ID, get_asr
from app.quran import enrich_verse, load_quran

app = FastAPI(title="Kur'an Okuyuş Takip MVP")
app.mount("/static", StaticFiles(directory="static"), name="static")
VERSES = [enrich_verse(v) for v in load_quran()]
APP_PASSWORD = os.getenv("APP_PASSWORD", "")
APP_SESSION_SECRET = os.getenv("APP_SESSION_SECRET", "")
SESSION_COOKIE = "quran_session"
SESSION_TTL_SECONDS = 7 * 24 * 60 * 60
if os.getenv("APP_ENV") == "production" and (len(APP_PASSWORD) < 16 or len(APP_SESSION_SECRET) < 32):
    raise RuntimeError("Production requires APP_PASSWORD (16+ chars) and APP_SESSION_SECRET (32+ chars).")

class LoginPayload(BaseModel):
    password: str

def _make_session_token() -> str:
    payload = f"{int(time.time()) + SESSION_TTL_SECONDS}.{secrets.token_urlsafe(24)}"
    encoded = base64.urlsafe_b64encode(payload.encode()).decode().rstrip("=")
    signature = hmac.new(APP_SESSION_SECRET.encode(), encoded.encode(), hashlib.sha256).hexdigest()
    return f"{encoded}.{signature}"

def _is_authorized(cookie: str | None) -> bool:
    if not APP_PASSWORD:
        return True
    if not cookie or "." not in cookie:
        return False
    encoded, signature = cookie.rsplit(".", 1)
    expected = hmac.new(APP_SESSION_SECRET.encode(), encoded.encode(), hashlib.sha256).hexdigest()
    if not hmac.compare_digest(signature, expected):
        return False
    try:
        payload = base64.urlsafe_b64decode(encoded + "=" * (-len(encoded) % 4)).decode()
        expiry = int(payload.split(".", 1)[0])
    except (ValueError, UnicodeDecodeError):
        return False
    return expiry >= int(time.time())

def require_session(request: Request) -> None:
    if not _is_authorized(request.cookies.get(SESSION_COOKIE)):
        raise HTTPException(status_code=401, detail="Oturum açmanız gerekiyor.")

@app.get("/", response_class=HTMLResponse)
async def home() -> str:
    return (Path(__file__).resolve().parent.parent / "static" / "index.html").read_text(encoding="utf-8")

@app.get("/sw.js")
async def service_worker() -> FileResponse:
    return FileResponse(Path(__file__).resolve().parent.parent / "static" / "sw.js", media_type="application/javascript", headers={"Service-Worker-Allowed": "/"})

@app.get("/healthz")
async def health() -> dict[str, str]:
    return {"status": "ok"}

@app.get("/api/session")
async def session_status(request: Request) -> dict[str, bool]:
    return {"authenticated": _is_authorized(request.cookies.get(SESSION_COOKIE))}

@app.post("/api/login")
async def login(payload: LoginPayload, request: Request, response: Response) -> dict[str, bool]:
    if not APP_PASSWORD:
        raise HTTPException(status_code=503, detail="Uygulama parolası yapılandırılmamış.")
    if not hmac.compare_digest(payload.password.encode(), APP_PASSWORD.encode()):
        raise HTTPException(status_code=401, detail="Parola hatalı.")
    response.set_cookie(SESSION_COOKIE, _make_session_token(), max_age=SESSION_TTL_SECONDS, httponly=True, secure=True, samesite="strict", path="/")
    return {"authenticated": True}

@app.post("/api/logout")
async def logout(response: Response) -> dict[str, bool]:
    response.delete_cookie(SESSION_COOKIE, path="/", secure=bool(APP_PASSWORD), httponly=True, samesite="strict")
    return {"authenticated": False}

@app.get("/api/verses")
async def verses(request: Request, surah: int = 1, start: int = 1, end: int = 7) -> list[dict]:
    require_session(request)
    return [v for v in VERSES if v["surah"] == surah and start <= v["ayah"] <= end]

@app.post("/api/compare")
async def compare(payload: dict, request: Request) -> dict:
    require_session(request)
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
    if not _is_authorized(ws.cookies.get(SESSION_COOKIE)):
        await ws.close(code=4401)
        return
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
