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

## Hesap ve eşitleme

Ayarlar → **Account**: e-posta ve şifreyle hesap aç ya da giriş yap. Kayıtlı listeler, o anki liste ve ayarlar (palet, sayaç görünümü) hesapta durur ve giriş yaptığın her cihazda görünür. Çalışan seans ve alarm her cihazda ayrıdır.

- Veriler Supabase'de (`next` projesi, `next_user_data` tablosu, kullanıcı başına bir satır). RLS ile herkes sadece kendi satırını görebilir. Kurulum SQL'i: `supabase/setup.sql`.
- İnternet yokken cihazdaki küçük kopyayla çalışır, internet gelince eşitlenir.
- Şifre sıfırlama linki siteye (`cherryyux.github.io/next`) döner ve orada yeni şifre belirlenir.

## Güncellemeler

Site ve iPhone'daki web app kendiliğinden güncellenir. APK güncellenmez: yeni sürüm çıkınca app içinde "New version is ready" butonu görünür, dokununca yeni APK iner, üstüne kurulur ve veriler silinmez.

## Yapı

- `www/index.html` — arayüz (tek dosya, tarayıcıda da çalışır)
- `android/` — Capacitor Android projesi
  - `Run.java`: zamanlayıcı durumu, alarm (`AlarmManager.setAlarmClock`) ve bildirimler
  - `NextTimerPlugin.java`: arayüzle köprü
  - `AlarmReceiver`, `ActionReceiver`, `BootReceiver`: alarm, bildirim butonları, yeniden başlatma
- `.github/workflows/apk.yml` — her push'ta APK'yı derler; `KEYSTORE_B64` secret'ı varsa imzalı sürümü Releases'e koyar.
- `.github/workflows/pages.yml` — `www/` klasörünü GitHub Pages'e yayınlar (web app).
