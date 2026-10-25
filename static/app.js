const $ = (id) => document.getElementById(id);
let verses = [], socket, stream, audioContext, processor, source;
const wsUrl = `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws/recite`;
function selected() { return verses.map(({surah, ayah}) => ({surah, ayah})); }
function showConnection(text, online=false) { $('connection').innerHTML = `<i></i> ${text}`; $('connection').classList.toggle('online', online); }
async function loadVerses() {
  const q = new URLSearchParams({surah:$('surah').value,start:$('start').value,end:$('end').value});
  const res = await fetch(`/api/verses?${q}`); verses = await res.json(); render();
}
function render(items=[]) {
  const byIndex = new Map(items.filter(x=>x.referenceIndex!==null&&x.referenceIndex!==undefined).map(x=>[x.referenceIndex,x])); let index=0;
  $('verses').innerHTML = verses.map(v => {
    const words=v.text.split(' ').map(word => { const state=byIndex.get(index++)?.status || 'pending'; return `<span class="word ${state}" title="${state}">${word}</span>`; }).join(' ');
    return `<span class="verse">${words}<span class="ayah">۞ ${v.ayah}</span> </span>`;
  }).join('');
}
function openSocket() {
  socket = new WebSocket(wsUrl);
  socket.onopen = () => { showConnection('Bağlı', true); socket.send(JSON.stringify({type:'config',sampleRate:16000})); };
  socket.onclose = () => showConnection('Bağlantı kapalı');
  socket.onerror = () => showConnection('Bağlantı hatası');
  socket.onmessage = ({data}) => {
    const msg=JSON.parse(data);
    if(msg.type==='result') render(msg.items);
    if(msg.type==='status' && msg.asr==='loading') $('micHint').textContent='ASR modeli indiriliyor / yükleniyor…';
    if(msg.type==='status' && msg.asr==='ready') $('micHint').textContent='ASR modeli hazır · yerel transkripsiyon';
    if(msg.type==='transcript') { $('transcript').value=msg.text; compare(msg.text); }
    if(msg.type==='error') { $('micHint').textContent=msg.message; }
  };
}
function waitForSocket() {
  if (socket?.readyState === WebSocket.OPEN) return Promise.resolve();
  return new Promise((resolve,reject)=>{
    const timer=setTimeout(()=>reject(new Error('Sunucu bağlantısı zaman aşımına uğradı.')),5000);
    const ready=()=>{clearTimeout(timer);resolve();};
    if(!socket || socket.readyState===WebSocket.CLOSED) openSocket();
    socket.addEventListener('open',ready,{once:true});
    socket.addEventListener('error',()=>{clearTimeout(timer);reject(new Error('WebSocket bağlantısı kurulamadı.'));},{once:true});
  });
}
function compare(text=$('transcript').value) {
  if (!socket || socket.readyState!==WebSocket.OPEN) return;
  socket.send(JSON.stringify({type:'demo',text,verses:selected()}));
}
async function initializeApp() {
  const response = await fetch('/api/session');
  const state = await response.json();
  if (!state.authenticated) { $('authGate').hidden=false; return; }
  $('authGate').hidden=true; openSocket(); await loadVerses();
}
$('loginForm').addEventListener('submit', async (event)=>{
  event.preventDefault(); $('authError').textContent='';
  try {
    const response=await fetch('/api/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({password:$('appPassword').value})});
    if(!response.ok) { const error=await response.json(); throw new Error(error.detail||'Giriş başarısız.'); }
    $('appPassword').value=''; await initializeApp();
  } catch(error) { $('authError').textContent=error.message; }
});
$('load').onclick=loadVerses;
$('compareBtn').onclick=()=>compare();
$('startBtn').onclick=async()=>{
  try {
    if(!verses.length) await loadVerses();
    await waitForSocket();
    if(!window.isSecureContext) throw new Error('Mobil mikrofona erişmek için uygulama HTTPS üzerinden açılmalı.');
    if(!navigator.mediaDevices?.getUserMedia) throw new Error('Bu cihazda kullanılabilir mikrofon bulunamadı.');
    stream=await navigator.mediaDevices.getUserMedia({audio:{channelCount:1, echoCancellation:true, noiseSuppression:true}});
    audioContext=new (window.AudioContext||window.webkitAudioContext)(); await audioContext.resume();
    source=audioContext.createMediaStreamSource(stream); processor=audioContext.createScriptProcessor(4096,1,1);
    processor.onaudioprocess=(event)=>{
      if(!socket || socket.readyState!==WebSocket.OPEN) return;
      const input=event.inputBuffer.getChannelData(0), ratio=audioContext.sampleRate/16000, size=Math.floor(input.length/ratio), pcm=new Int16Array(size);
      for(let i=0;i<size;i++){const val=input[Math.floor(i*ratio)]; pcm[i]=Math.max(-1,Math.min(1,val))*32767;}
      socket.send(pcm.buffer);
    };
    socket.send(JSON.stringify({type:'config',sampleRate:16000,verses:selected()}));
    source.connect(processor); processor.connect(audioContext.destination);
    $('startBtn').disabled=true; $('stopBtn').disabled=false; $('micHint').textContent='Mikrofon açık · PCM 16 kHz';
  } catch(err) { $('micHint').textContent=err.message; }
};
$('stopBtn').onclick=()=>{
  if(processor){processor.disconnect();processor=null;} if(source){source.disconnect();source=null;}
  if(stream){stream.getTracks().forEach(t=>t.stop());stream=null;} if(audioContext){audioContext.close();audioContext=null;}
  $('startBtn').disabled=false; $('stopBtn').disabled=true; $('micHint').textContent='Okuma durduruldu';
};
initializeApp().catch(()=>{showConnection('Sunucuya bağlanılamadı');});
if ('serviceWorker' in navigator && window.isSecureContext) navigator.serviceWorker.register('/sw.js').catch(()=>{});
