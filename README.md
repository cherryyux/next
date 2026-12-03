# Next

Görevleri ve sürelerini yaz, **Start**'a bas. Görevler sırayla geri sayılır; süre bitince alarm çalar ve sıradakini başlatmak isteyip istemediğini sorar. Erken bitirirsen **Next**'e bas.

- Ekran kilitliyken de alarm çalar, bildirimden **Start [sıradaki]**, **Not yet** ve **+5 min** seçilebilir.
- Her görevin kendi neon rengi var; renkli noktaya dokununca değişir.
- Süreler: `25` = dakika, `1h 30`, `1:15`, `40s`.

## Kurulum

1. Telefondan [son sürümün](../../releases/latest) sayfasına gir, `next.apk` dosyasını indir.
2. Dosyayı aç. Android "bilinmeyen kaynak" izni sorarsa tarayıcına izin ver.
3. İlk **Start**'ta bildirim izni ister. Uygulama içinde sarı bir uyarı çıkarsa ona dokunup izni aç (kilit ekranında alarm için).

Yeni sürüm kurmak için aynı adımları tekrarla; listen silinmez.

## Web app (iPhone, bilgisayar)

Adres: **https://cherryyux.github.io/next/**

- **iPhone:** Safari'de aç, Paylaş → **Ana Ekrana Ekle**.
- **Android / bilgisayar:** Chrome'da aç, menü → **Uygulamayı yükle** (ya da adres çubuğundaki yükle simgesi).
- İnternetsiz de açılır, güncellemeler kendiliğinden gelir.
- Alarm sadece sayfa açıkken ve ekran yanıkken çalar; bilgisayarda sekme arkadaysa bildirim gelir. Kilit ekranında çalan alarm için Android APK'yı kullan.

## Eşitleme (Sync)

Ayarlar → **Sync** → **Turn on sync** bir kod verir (ör. `K7QX-M2PA-9RTD-HV3N`). Diğer cihazda **I have a code** ile aynı kodu yaz: kayıtlı listeler, o anki liste ve ayarlar (palet, sayaç görünümü) eşitlenir. Çalışan seans ve alarm her cihazda ayrıdır.

- Veriler Supabase'de (`next` projesi, `next_sync` tablosu). Kodun kendisi gönderilmez; cihaz koddan SHA-256 anahtar üretir.
- Tabloya doğrudan erişim kapalı (RLS açık, politika yok); app sadece `next_pull` / `next_push` fonksiyonlarını anahtarla çağırabilir. Kurulum SQL'i: `supabase/setup.sql`.
- İnternet yokken cihazdaki küçük kopyayla çalışır, internet gelince eşitlenir.

## Yapı

- `www/index.html` — arayüz (tek dosya, tarayıcıda da çalışır)
- `android/` — Capacitor Android projesi
  - `Run.java`: zamanlayıcı durumu, alarm (`AlarmManager.setAlarmClock`) ve bildirimler
  - `NextTimerPlugin.java`: arayüzle köprü
  - `AlarmReceiver`, `ActionReceiver`, `BootReceiver`: alarm, bildirim butonları, yeniden başlatma
- `.github/workflows/apk.yml` — her push'ta APK'yı derler; `KEYSTORE_B64` secret'ı varsa imzalı sürümü Releases'e koyar.
- `.github/workflows/pages.yml` — `www/` klasörünü GitHub Pages'e yayınlar (web app).
