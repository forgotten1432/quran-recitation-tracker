# Kur'an Okuyuş Takip MVP

FastAPI + WebSocket + tarayıcı mikrofonu ile kelime sırası ve hareke karşılaştırması için başlangıç projesi.

## Çalıştırma

Python 3.11 veya üstü gerekir.

```bash
python -m venv .venv
source .venv/bin/activate  # Windows: .venv\\Scripts\\activate
pip install -r requirements.txt
uvicorn app.main:app --reload
```

Tarayıcıda http://127.0.0.1:8000 adresini açın. Sure ve ayet aralığını seçin. Demo karşılaştırması için harekeli Arapça metni yazıp “Metni karşılaştır” düğmesine basın.

## Mobil kullanım

Arayüz telefon ekranına göre düzenlenmiştir ve PWA olarak ana ekrana kurulabilir. Uygulamayı kurmak ve telefon mikrofonunu kullanmak için HTTPS adresinden açılmalıdır. iPhone/iPad'de Safari paylaş menüsünden “Ana Ekrana Ekle”; Android'de Chrome menüsünden “Uygulamayı yükle” seçin.

`http://127.0.0.1:8000` yalnızca sunucunun çalıştığı bilgisayarda erişilir. Telefonda kullanmak için bu uygulamayı HTTPS sağlayan bir sunucuda yayınlayın ve o HTTPS adresini telefonda açın. Telefon ile bilgisayar arasındaki düz HTTP bağlantısı mikrofon izni vermez.

## Oracle Cloud kurulumu

Aşağıdaki Docker kurulumu FastAPI, WebSocket, ASR modeli ve mobil PWA'yı tek HTTPS alan adında çalıştırır. Model ağırlıkları kalıcı Docker volume'ünde tutulur; ilk ASR kullanımında yaklaşık 1 GB indirme yapılır. 4 CPU / 24 GB RAM bu model için yeterli kaynak sağlar.

1. Alan adının A kaydını Oracle sunucusunun genel IPv4 adresine yönlendirin.
2. Oracle NSG/Security List ve sunucu güvenlik duvarında TCP 80 ve 443'e izin verin. SSH erişimini yalnızca kendi IP adresinizle sınırlandırın.
3. Ubuntu sunucuda Docker Engine ve Docker Compose eklentisini kurun; özel GitHub deposunu sunucuya klonlayın.
4. Proje klasöründe `cp .env.example .env` çalıştırın. `.env` içinde `QURAN_DOMAIN` değerini kendi alan adınızla değiştirin; `APP_PASSWORD` için uzun ve tahmin edilmesi zor bir parola, `APP_SESSION_SECRET` için `openssl rand -hex 32` çıktısı kullanın. `.env` dosyasını GitHub'a göndermeyin.
5. `docker compose up -d --build` komutunu çalıştırın. Caddy TLS sertifikasını otomatik alır; siteyi `https://QURAN_DOMAIN` üzerinden açın.

Hugging Face ASR ağırlıkları sunucuya indirilir ve kalıcı volume'de tutulur. Uygulama parola ile korunur; giriş oturumu güvenli, HTTP-only cookie kullanır. Sunucu güncellemeleri için yeni Git commit'inden sonra `docker compose up -d --build` çalıştırın.

## Veri

Uygulama ilk açılışta Fatiha'nın yedi ayetlik örnek metnini içerir. Tam metni yerel olarak eklemek için Tanzil'in indirme sayfasından Uthmani veya harekeli Imlaei metnini indirin:

1. Tanzil sure|ayet|metin satır biçimini `data/quran-uthmani.txt` olarak kaydedin.
2. `python scripts/import_tanzil.py` komutunu çalıştırın.
3. Uygulama `data/quran.json` dosyasını kullanır.

Tanzil metnini değiştirmeyin. Kaynağı ve lisans bildirimini uygulamada koruyun; https://tanzil.net/docs/Text_License

## Canlı ASR

WebSocket `/ws/recite` 16 kHz mono PCM16 little-endian bayt parçaları alır. `app/asr.py`, ilk ses geldiğinde `NightPrince/stt-arabic-whisper-finetuned-diactires` modelini Hugging Face üzerinden indirip yerel olarak yükler. Modelin cache dizini `data/hf_cache` olur (yaklaşık yüzlerce MB indirme ve ilk yüklemede bekleme gerekir). Modeli değiştirmek için `QURAN_ASR_MODEL` ortam değişkenini kullanın.

Bu Whisper Small modeli Kur’an kıraati üzerinde fine-tune edilmiştir ve harekeli Arapça çıktı hedefler. Model kartındaki değerlendirme sınırlı test örneklerine ve eğitimdeki okuyuculara bağlıdır; başka okuyucularda hata artabilir. Bu nedenle ASR sonucu, referans Mushaf karşılaştırmasına yardımcı olur; kesin değerlendirme değildir. Kaynak: https://huggingface.co/NightPrince/stt-arabic-whisper-finetuned-diactires.

Whisper, 30 saniyeye kadar kısa ses pencerelerinde çalışır. Genel Arapça ASR çıktısına otomatik hareke eklenmez; bu, gerçek hareke hatasını gizleyebilir. Arayüz ve motor tecvid, med süresi, mahreç veya akustik puanlama yapmaz.
