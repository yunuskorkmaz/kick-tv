# 0007 — Uygulama ikonu ve Leanback banner

Status: Accepted
Date: 2026-08-19

## Bağlam

`ic_launcher_foreground.xml` yer tutucuydu: yeşil rozet üstünde "KC" harfleri.
İki eksiği vardı. Birincisi `minSdk 23` olmasına rağmen `mipmap-anydpi-v26`
dışında hiçbir yoğunluk için PNG yoktu — API 23-25'te launcher ikonu boş
düşüyordu. İkincisi `monochrome` katmanı yoktu, yani Android 13+ temalı
ikonlarda sistem ikonu kendi kendine türetiyordu.

Banner tarafında `drawable/tv_banner.xml` sadece koyu zemine ortalanmış
launcher ikonuydu. Leanback ana ekranı banner'ın yanında uygulama adını ayrıca
yazmıyor, dolayısıyla yazısız banner kutuda isimsiz duruyordu.

## Karar

İşaret: **iki tonlu K**. Dikey gövde `KickColors.TextPrimary`, chevron kol
`KickColors.Accent`, sağ altta ayrık bir "imza pikseli". Chevron aynı anda
play / ileri sar okunuyor.

Geometri tek kaynaktan geliyor: 108x108 ızgara, üç `path`. **Boyalı alanların
merkeze (54,54) uzaklığı 36'yı geçmiyor** — dairesel ve squircle adaptive icon
maskesinde hiçbir parça kırpılmıyor. Geometriye dokunulursa bu koşul korunur.

Üretilen katmanlar:

- `drawable-nodpi/ic_launcher_foreground.xml` — iki tonlu
- `drawable-nodpi/ic_launcher_monochrome.xml` — tek renk, aynı geometri
- `mipmap-anydpi-v26/ic_launcher.xml` ve `mipmap-anydpi-v33/ic_launcher.xml`
- `mipmap-{m,h,x,xx,xxx}hdpi/ic_launcher.png` — API 23-25 için
- `drawable-{x,xx}hdpi/tv_banner.png` — 320x180 lockup, işaret + wordmark +
  "UNOFFICIAL CLIENT" satırı

`values/colors.xml`'e `kick_text_primary` (#F5F5F5) eklendi; `KickColors` ile
aynı değer, XML launcher Compose okuyamadığı için ikizlenmesi gerekiyor.

## Gerekçe

Kick'in kendi kimliği ayrı bir sembol içermiyor — neon yeşil, harf köşelerine
kare eklenmiş piksel/blok bir wordmark. **O wordmark kopyalanmadı.** Sadece
görsel dil ödünç alındı: aynı neon yeşil, blok geometri, gövdenin sol
köşelerindeki 6x6 piksel ısırıkları. Harfin kendisi sıfırdan çizildi, böylece
"Kick uygulaması" okunurken marka taklidi olmuyor.

İki ton bilinçli: açık gövde bu uygulamayı, yeşil kol platformu anlatıyor.
Bu ayrım `monochrome` katmanında kayboluyor — sistem o katmanı tek renge
indirdiği için normal, telafi edilmeye çalışılmadı.

Banner'daki "UNOFFICIAL CLIENT" satırı süs değil: uygulama Kick ile bağlantısız
(bkz. `README.md`) ve kutuda bunu gören tek yer banner.

Elenen alternatifler: halka + play (fazla jenerik), piksel rozet (kontrast en
yüksekti ama uygulamanın "benim yapımım" tarafını anlatmıyordu), oksijen
halkası içinde K (32 px'te halka kalabalıklaşıyordu).
