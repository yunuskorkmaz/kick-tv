# 0004 — TV akıcılığı için yapılan ayarlar ve geri alınan iki tercih

Status: Accepted
Date: 2026-08-18

## Bağlam

Televizyonda yapılan canlı testlerde uygulama, aynı işi yapan eski Flutter
sürümü kadar akıcı hissettirmedi (bkz. issue #25).

Ölçüm yapılmadan önce şunu ayırmak gerekiyor: karşılaştırmanın büyük kısmı
muhtemelen framework farkı değil, **debug build ile release build farkı**.
Flutter'da debug build'de yalnızca Dart kodu JIT ile çalışır, render motoru
(Skia/Impeller) her hâlükârda AOT derlenmiş native koddur. Compose'da ise
layout, measure, draw, metin ve focus dahil tüm UI katmanı JVM bytecode'udur;
R8 ve baseline profile yokken ART bunları önce yorumlar, sonra JIT'ler. Bu
yüzden Compose debug build'i, Flutter debug build'ine kıyasla orantısız
yavaştır. Repo'da bugüne kadar belgelenen tek build komutu `assembleDebug`.

Bu karar, build tarafına dokunmadan yapılabilen kod düzeyi ayarları kapsıyor.

## Karar

**Yeni ayarlar**

- **Sohbet sabit pencere + ritimli yayın.** Mesaj başına iki liste kopyası
  (`(list + msg).takeLast(150)`) yerine `ArrayDeque` penceresi ve 250ms'de bir
  yayın. Hareketli bir kanalda saniyede ~40 tahsis, ~4 kopyaya indi. Mesaj
  düşmüyor, yalnızca toplu yayınlanıyor.
- **`splitIntoParts` mesaj id'sine bağlandı.** Emote regex'i artık her
  recomposition'da değil, mesaj başına bir kez çalışıyor.
- **`material-icons-extended` çıkarıldı.** Rail'in beş ikonundan dördü zaten
  `material-icons-core`'da; eksik olan `Grid4x4` yerine `NavRail.kt` içinde
  dört kareli küçük bir `ImageVector` tanımlandı. Görünüm değişmedi.
- **HTTP logging debug'a alındı.** `BuildConfig.DEBUG` ile koşullu
  (`buildFeatures { buildConfig = true }` bunun için açıldı).

**Geri alınan iki tercih** — ikisi de bilinçliydi, gerekçeleri artık geçerli
değil:

- **`setMinVideoSize(1280, 720)` kaldırıldı** (`LivePlayerScreen`). Emülatörün
  decoder'ının küçük rendition'ları yanlış ölçekte çizmesine karşı konmuştu.
  Gerçek TV kutusunda bedeli ağır: ağ ya da decoder zorlandığında ABR'nin
  aşağı inme imkânı kalmıyor, oynatıcı rebuffer edip kare düşürüyor. Bir
  emülatör çizim hatası için gerçek donanım cezalandırılmayacak.
- **Coil bellek önbelleği %10 → %20.** "Düşük RAM'li kutu" gerekçesiyle
  kısılmıştı, ama 5 sütunluk grid bunu bir ekran dolusu thumbnail ile
  dolduruyordu; yukarı geri kaydırınca az önce attığı her şeyi yeniden decode
  ediyordu. Decode, tasarruf edilen bellekten pahalıya geliyordu. Hâlâ Coil'in
  varsayılanının altında, yani kısıtlı kalma niyeti korunuyor.

## Gerekçe

Elenen alternatifler:

- **Thumbnail'ları `RGB_565` ile decode etmek:** Bitmap belleğini yarıya
  indirirdi, ama emote'lar saydamlığa ihtiyaç duyuyor (global ayar onları
  bozar) ve büyük bir TV ekranında bant oluşumu gerçek bir kalite riski.
  Görsel doğrulama yapılmadan uygulanmadı; ölçülerek denenebilir.
- **`LoadControl` buffer ayarlarını elle kısmak:** Spekülatif; Media3'ün canlı
  HLS varsayılanları makul ve elde ölçüm yok.
- **`setMinVideoSize`'ı 720p yerine 360p'ye çekmek:** Yarım önlem. Emülatör
  hatasının hangi çözünürlükte başladığı bilinmiyor, tahmine dayalı bir eşik
  her iki tarafı da çözmez.

## Ek ölçüm (2026-08-19): kalite değiştirme decoder'ı yeniden kuruyor

#62 ile oynatıcıya kalite seçimi geldiğinde ortaya çıktı: oynatma sürerken
tavanı düşürüp küçük bir rendition'a geçmek, görüntüyü **iki kez ve kaydırmalı**
çizdiriyor. Ayrım şöyle ölçüldü:

- Aynı yayını 480p tavanıyla **sıfırdan** açmak: kusursuz.
- Oynarken 480p/360p/160p'ye geçmek: bozuk.
- Aynı oynatıcıyı `prepare()` ile yeniden hazırlamak: yine bozuk.

Yani sorun rendition'da değil, oynayan bir akışın decoder'ının yeniden
yapılandırılmasında. Bu yüzden kullanıcı kaliteyi değiştirdiğinde oynatıcı
baştan kuruluyor — yayını yeni açmakla aynı yol. Bedeli, her oynatıcının
kalite değişiminde gösterdiği kısa tamponlama; o da maskeleniyor.

Bu bir emülatör baypası değil: maliyet yalnızca kullanıcının bilerek yaptığı
bir değişiklikte doğuyor, ABR'nin kendi kararlarına dokunulmuyor.

## Kalan iş — build tarafı

Bu dosyadaki hiçbir madde, asıl farkı kapatmaz. Sıradaki iki adım build
hattında ve ölçümü onlar belirler:

1. Kurulabilir imzalı release build (bkz. #26'nın yayın hattı bölümü).
2. Baseline Profile + `androidx.profileinstaller`. Installer bağımlılığı
   eklendi; gerçek `baseline-prof.txt` makrobenchmark ile, ilk imzalı
   release bir TV'ye kurulduktan sonra üretilir (bkz. `0006`).

Bu iki adım atılmadan "Compose yeterince hızlı değil" sonucuna varılamaz.
