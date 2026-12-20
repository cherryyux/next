# tawa (repo adı: next) — kod haritası

Görev listesini sırayla geri sayan zamanlayıcı. Aynı arayüz iki yerde çalışıyor: tarayıcıda (web app) ve Android APK'nın içinde. Android'de zamanlayıcıyı ve alarmı telefonun kendi kodu (Java) yönetiyor, böylece ekran kilitliyken de alarm çalıyor.

## Büyük resim

```
www/index.html  ──(web'de)──>  zamanlayıcı tarayıcıda çalışır, alarm sadece sayfa açıkken
       │
       └──(APK'da)──> NextTimerPlugin.java ──> Run.java ──> AlarmManager + bildirimler
                                              (kilit ekranında da çalışır)

Hesap açılmışsa: index.html  <──eşitleme──>  Supabase (next_user_data tablosu)
```

## Dosya haritası

| Dosya / klasör | Ne iş yapar |
|---|---|
| `www/index.html` | Uygulamanın tamamı: görünüm (CSS), arayüz ve web'deki zamanlayıcı (JS). Tek dosya. |
| `www/sw.js` | Service worker: dosyaları önbelleğe alır, internet yokken açılmayı sağlar. Sayfanın kendisini her açılışta önce internetten ister, bu yüzden güncellemeler kendiliğinden gelir. |
| `www/manifest.webmanifest`, `www/icons/` | "Ana ekrana ekle" ile uygulama gibi kurulabilmesi için ad ve ikonlar. |
| `www/fonts/` | Yazı tipleri (Rubik, Rubik Mono One), internetsiz de çalışsın diye repoda. |
| `www/vendor/capacitor.js` | Capacitor'ın tarayıcı tarafı. APK derlenirken otomatik kopyalanır. |
| `android/` | Capacitor ile oluşturulmuş Android projesi. Asıl kod `android/app/src/main/java/com/cherryyux/next/` içinde. |
| `supabase/setup.sql` | Hesap verilerinin tutulduğu tabloyu ve güvenlik kurallarını (RLS) kuran SQL. |
| `.github/workflows/pages.yml` | Her push'ta `www/` klasörünü GitHub Pages'e yayınlar → `cherryyux.github.io/next`. |
| `.github/workflows/apk.yml` | Her push'ta APK'yı derler ve imzalı sürümü Releases'e `v1.<numara>` etiketiyle koyar. |
| `capacitor.config.json` | Uygulama kimliği (`com.cherryyux.next`) ve görünen adı (`tawa`). |

## `www/index.html` içinde ne nerede

Dosya tek parça ve satırları uzun. Satır numaraları değiştiği için aşağıdakileri editörde **arama** ile bul.

| Aranacak | Ne yapıyor |
|---|---|
| `const ls=` | `localStorage` yardımcısı: verileri tarayıcıya kaydedip okur. |
| `markDone`, `doneSet`, `today` | Bugün biten görevlerin takibi; günün ne zaman sıfırlanacağı (`dayCfg`). |
| `saveTasks`, `saveLists`, `matchList` | O anki liste ve kayıtlı listeler. |
| `/* engine` | Web'deki zamanlayıcı motorunun başı. `NATIVE` APK içinde mi çalıştığını söyler; `P` Android eklentisidir. |
| `const act=` | Butonların hepsi buradan geçer (`start`, `next`, `pause`, `extend`…). APK'daysa işi Java'ya yollar, web'deyse kendisi yapar. |
| `renderDeck`, `renderList`, `render` | Ekranı yeniden çizen fonksiyonlar. |
| `const tick=` | Her saniye çalışır, kalan süreyi günceller. |
| `STYLES=`, `paint` | Sayaç görünümleri (LED grid, ring, CDJ waveform…) `<canvas>` üzerine çiziliyor. |
| `openSheet`, `drawPals`, `drawDay` | Ayarlar paneli: renk paleti, sayaç stili, gün sınırı. |
| `checkUpdate`, `installUpdate` | APK'da: GitHub'daki son sürümü kontrol eder, yenisi varsa indirip kurar. |
| `SB_URL`, `authFetch` | Supabase adresi ve giriş/kayıt istekleri. |
| `snap`, `merge`, `doSync` | Hesap eşitleme (aşağıda). |

## Veri nerede duruyor

**Cihazda (`localStorage`)**, hepsi `next.` ile başlayan anahtarlarla:
`next.tasks` (o anki liste), `next.lists` (kayıtlı listeler), `next.run` (çalışan seans), `next.today` ve `next.hist` (biten görevler), `next.pal` / `next.style` / `next.day` (ayarlar), `next.auth` (giriş bilgisi), `next.stamps` (eşitleme zaman damgaları).

**Hesapta (Supabase):** `next_user_data` tablosunda kullanıcı başına **tek satır**, `data` sütununda bir JSON. RLS sayesinde herkes sadece kendi satırını görebilir. Tarayıcıdaki `SB_KEY` herkese açık "publishable" anahtardır; güvenliği RLS sağlar.

**Eşitleme nasıl çalışıyor:** `doSync` önce sunucudaki kopyayı çeker (`pull`), `merge` ile cihazdakiyle birleştirir (her parçada zaman damgası yeni olan kazanır, silinen listeler `gone` ile hatırlanır), sonuç farklıysa geri yazar (`push`). Değişiklikten 1,5 saniye sonra kendiliğinden çalışır. Çalışan seans ve alarm eşitlenmez, her cihazda ayrıdır.

## Android tarafı (`android/app/src/main/java/com/cherryyux/next/`)

| Dosya | Ne iş yapar |
|---|---|
| `NextTimerPlugin.java` | JS ile Java arasındaki köprü. `start`, `pause`, `next`, `extend`, `queue`, `status` gibi metotlar `act()`'tan çağrılır. APK güncellemesini indirme/kurma da burada. |
| `Run.java` | Zamanlayıcının beyni: durumu kaydeder, sıradaki göreve geçer, `AlarmManager.setAlarmClock` ile alarmı kurar, bildirimleri gösterir. |
| `AlarmReceiver.java` | Süre bitince Android'in uyandırdığı yer; alarmı çaldırır. |
| `ActionReceiver.java` | Bildirimdeki **Start**, **Not yet**, **+5 min** butonları. |
| `BootReceiver.java` | Telefon yeniden başlayınca alarmı tekrar kurar. |
| `MainActivity.java` | Uygulamanın ana ekranı. Eklentiyi kaydeder; alarm çalarken uygulamanın kilit ekranının üstünde açılmasını sağlar. |

Not: `index.html`'deki bir yorum `NextTimer.java`'dan söz ediyor; o kod bugün `Run.java` ve `NextTimerPlugin.java` olarak ikiye bölünmüş durumda.

## Yayınlama ve sürümler

- `main` dalına her push iki iş başlatır: web app yayını (`pages.yml`) ve APK derlemesi (`apk.yml`).
- APK sürüm numarası GitHub Actions'ın çalışma sayısından gelir (`v1.<run_number>`), `www/version.json`'a yazılır. Uygulama bu numarayı GitHub'daki son sürümle karşılaştırıp "New version is ready" butonunu gösterir.
- İmzalı APK için repo secret'larında `KEYSTORE_B64` olmalı. Yoksa sadece test APK'sı derlenir, Release çıkmaz.
- Uygulamanın adı `tawa` ama paket kimliği (`com.cherryyux.next`), repo adı ve APK dosya adı (`next.apk`) bilerek eski haliyle bırakıldı: değişirse telefondaki uygulama güncellenemez.
