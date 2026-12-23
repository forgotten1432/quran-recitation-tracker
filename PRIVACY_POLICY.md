# Gizlilik Politikası — Kur’an Ezber Stüdyosu

**Son güncelleme:** 23 Aralık 2026  
**Uygulama Paketi:** `com.abduresid.quranrecitation`

## 1. Ses ve Mikrofon Verileri
- Uygulama, tilavetinizi takip edebilmek için cihaz mikrofonuna (`RECORD_AUDIO`) erişir.
- **Tüm ses işleme ve yapay zekâ tanıma işlemleri %100 cihaz üzerinde (çevrimdışı) çalışır.**
- Mikrofon sesi hiçbir sunucuya, bulut servisine veya üçüncü tarafa gönderilmez, kaydedilmez ve paylaşılmaz. Ses verisi yalnızca anlık bellekte (RAM) işlenir ve kayıt durdurulduğunda silinir.

## 2. Cihazda Saklanan Yerel Veriler
- Tema tercihi, yazı boyutu, hassasiyet ayarları, yer imleri ve ezber istatistikleri yalnızca telefonunuzun yerel depolama alanında (`SharedPreferences`) saklanır.
- Bu verileri dilediğiniz zaman **Ayarlar → İstatistik ve Oturum Geçmişini Sıfırla** veya uygulamayı kaldırarak tamamen silebilirsiniz.

## 3. İnternet İzni ve Güncelleme Kontrolü
- Uygulama temel işlevleri için internet gerektirmez.
- `INTERNET` izni yalnızca isteğe bağlı olarak yeni uygulama sürümü olup olmadığını denetlemek (sürüm numarası sorgulamak) için kullanılır. Bu istekte hiçbir kişisel veri, ses kaydı veya kimlik bilgisi gönderilmez.

## 4. Üçüncü Taraf Analitik ve Reklam
- Uygulama reklam içermez, kullanıcı takibi yapmaz, analitik SDK'sı veya hesap/giriş sistemi barındırmaz.

## 5. Açık Kaynak ve Metin Lisansları
- Kur'an metni: Tanzil Project (CC BY 3.0, kaynak metin değiştirilmeden kullanılır).
- Çevrimdışı ses tanıma modeli: `Abdou/quran-asr-small` (MIT) ve `sherpa-onnx` (Apache 2.0).
- Mushaf yazı tipi: Amiri Font (SIL Open Font License 1.1).

---

# Privacy Policy — Quran Recitation Studio (English)

**Last updated:** December 23, 2026  
**Package ID:** `com.abduresid.quranrecitation`

1. **Audio & Microphone:** Microphone access (`RECORD_AUDIO`) is used solely for on-device Quran recitation tracking. All speech recognition runs 100% locally offline. Audio is never uploaded, stored on disk, or shared with any third party.
2. **Local Storage:** Preferences, bookmarks, and memorization progress are stored exclusively on your device. You can clear all stats anytime in Settings or by uninstalling the app.
3. **Internet Permission:** Used strictly to check for newer app releases without transmitting personal data or audio.
4. **No Ads or Tracking:** The app contains no advertisements, no analytics SDKs, and no user accounts.
