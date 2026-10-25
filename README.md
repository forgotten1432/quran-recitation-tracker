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

Android için modelin uygulamaya gömüldüğü, internet ve sunucu istemeyen yerel APK da bulunur. Web PWA seçeneği ayrıca kullanılabilir; mikrofon için HTTPS gerekir.

### Android APK oluşturma

Android Studio, Android SDK, NDK `26.1.10909125`, JDK 17 veya üstü ve Python 3.11+ gerekir. Model kaynak dosyası Git'e eklenmez; derleme öncesinde yerel olarak çevrilir.

```bash
git clone --recurse-submodules https://github.com/forgotten1432/quran-recitation-tracker.git
cd quran-recitation-tracker
python -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
python scripts/prepare_android_model.py
cd android
./gradlew assembleDebug
```

Debug APK: `android/app/build/outputs/apk/debug/app-debug.apk`. Kişisel kurulum için optimize edilmiş release APK: `android/app/build/outputs/apk/release/app-release.apk`. Uygulama Android 8+ ve 64 bit ARM telefonlar için derlenir. Model dosyası yaklaşık 465 MB'dır; release APK yaklaşık 472 MB olur. İlk açılışta model cihaz belleğine yüklenir. 6 GB veya üzeri RAM önerilir. Uygulama tam harekeli Tanzil metnini ve ASR modelini cihazda tutar; ses sunucuya gönderilmez.

Ezber modu ayet metnini ve tanınan Arapça transkripti ekranda göstermez; yalnızca okuma ve kelime/hareke farkı sayılarını verir. Sure ve ayet aralığını seç, mikrofon iznini ver. Okurken uygulama yaklaşık her 3 saniyede bir o ana kadar biriken sesi yeniden çözümler ve sonuç sayaçlarını günceller. Durdurunca son bir tam karşılaştırma yapılır ve henüz okunmayan kelimeler atlama olarak işaretlenir. Bu, düşük gecikmeli fonem akışı değildir: Whisper her güncellemede sesin başından itibaren yeniden çözümleme yapar, bu nedenle telefonun hızına göre uyarılar birkaç saniye gecikebilir ve geçici ASR hataları sayıları kısa süreli değiştirebilir. Tanıma sonucu model tahminidir; farklı okuyuşlarda yanlış sonuçlar oluşabilir. Tecvid, mahreç veya akustik puanlama yapılmaz.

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

`data/quran-uthmani.txt` ve `data/quran.json`, Tanzil'in tam harekeli Uthmani metnini içerir (6.236 ayet). Kaynak metin değiştirilmemiştir; Tanzil telif ve lisans bildirimi `data/TANZIL_LICENSE.txt` dosyasında ve Android varlıklarında yer alır. Kaynak ve güncel koşullar: https://tanzil.net/docs/Text_License

## Canlı ASR

WebSocket `/ws/recite` 16 kHz mono PCM16 little-endian bayt parçaları alır. `app/asr.py`, ilk ses geldiğinde `NightPrince/stt-arabic-whisper-finetuned-diactires` modelini Hugging Face üzerinden indirip yerel olarak yükler. Modelin cache dizini `data/hf_cache` olur (yaklaşık yüzlerce MB indirme ve ilk yüklemede bekleme gerekir). Modeli değiştirmek için `QURAN_ASR_MODEL` ortam değişkenini kullanın.

Bu Whisper Small modeli Kur’an kıraati üzerinde fine-tune edilmiştir ve harekeli Arapça çıktı hedefler. Android APK için model, Apache-2.0 lisanslı kaynak ağırlıklardan whisper.cpp FP16 biçimine aktarılır. Kaynak ve lisans: https://huggingface.co/NightPrince/stt-arabic-whisper-finetuned-diactires. Model kartındaki küçük, sınırlı okuyucu testlerinde bile farklı okuyuşlarda hata artmıştır. ASR sonucu kesin değerlendirme değildir; renkler model transkripsiyonunu Mushaf ile karşılaştırır.

Whisper, 30 saniyeye kadar kısa ses pencerelerinde çalışır. Genel Arapça ASR çıktısına otomatik hareke eklenmez; bu, gerçek hareke hatasını gizleyebilir. Arayüz ve motor tecvid, med süresi, mahreç veya akustik puanlama yapmaz.
