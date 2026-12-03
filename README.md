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

## Yapı

- `www/index.html` — arayüz (tek dosya, tarayıcıda da çalışır)
- `android/` — Capacitor Android projesi
  - `Run.java`: zamanlayıcı durumu, alarm (`AlarmManager.setAlarmClock`) ve bildirimler
  - `NextTimerPlugin.java`: arayüzle köprü
  - `AlarmReceiver`, `ActionReceiver`, `BootReceiver`: alarm, bildirim butonları, yeniden başlatma
- `.github/workflows/apk.yml` — her push'ta APK'yı derler; `KEYSTORE_B64` secret'ı varsa imzalı sürümü Releases'e koyar.
