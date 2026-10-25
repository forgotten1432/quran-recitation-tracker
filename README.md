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

## Mobil kullanım

Arayüz telefon ekranına göre düzenlenmiştir ve PWA olarak ana ekrana kurulabilir. Kurulum ve telefon mikrofonu için uygulama HTTPS adresinden açılmalıdır. iPhone/iPad'de Safari paylaş menüsünden “Ana Ekrana Ekle”; Android'de Chrome menüsünden “Uygulamayı yükle” seçin.

`http://127.0.0.1:8000` yalnızca sunucunun çalıştığı bilgisayarda erişilir. Telefonda kullanmak için bu uygulamayı HTTPS sağlayan bir sunucuda yayınlayın ve HTTPS adresini telefonda açın. Telefon ile bilgisayar arasındaki düz HTTP bağlantısı mikrofon izni vermez.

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
