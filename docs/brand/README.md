# Marka varlıkları — Kick Codeoxy

Uygulama ikonu, adaptive icon katmanları ve Leanback banner. Kaynak geometri
`svg/` altında, projeye kopyalanacak dosyalar `res/` altında aynı ağaç yapısıyla
duruyor.

Karar ve gerekçe: `docs/decisions/0007-uygulama-ikonu-ve-banner.md`.

## İşaret

İki tonlu K. Dikey gövde `KickColors.TextPrimary` (#F5F5F5), chevron kol
`KickColors.Accent` (#53FC18), sağ altta ayrık imza pikseli. Chevron aynı anda
play / ileri sar okunuyor. Gövdenin sol üst ve sol alt köşesindeki 6x6 ısırıklar
Kick'in blok/piksel harf estetiğine gönderme — harfin kendisi özgün, Kick'in
wordmark'ı kopyalanmadı.

**Bağlayıcı kısıt:** üç `path`'in de merkeze (54,54) uzaklığı 36'yı geçmez.
Dairesel ve squircle adaptive icon maskesi 72dp'lik iç daireyi kırpar; geometriye
dokunursan bu koşulu koru, yoksa gövde ve imza pikseli kesilir.

## Kurulum

`res/` altındaki her şey doğrudan `app/src/main/res/` üstüne kopyalanır:

```
res/values/colors.xml                        → app/src/main/res/values/colors.xml
res/drawable-nodpi/ic_launcher_foreground.xml
res/drawable-nodpi/ic_launcher_monochrome.xml
res/mipmap-anydpi-v26/ic_launcher.xml
res/mipmap-anydpi-v33/ic_launcher.xml
res/mipmap-{m,h,x,xx,xxx}hdpi/ic_launcher.png
res/mipmap-{m,h,x,xx,xxx}hdpi/ic_launcher_round.png
res/drawable-xhdpi/tv_banner.png
res/drawable-xxhdpi/tv_banner.png
```

Sonra iki iş kalıyor:

**1. Eski banner'ı sil.** `app/src/main/res/drawable/tv_banner.xml` durduğu
sürece nitelikçi çakışması olur: xhdpi cihaz PNG'yi, diğerleri XML'i alır.

```
git rm app/src/main/res/drawable/tv_banner.xml
```

**2. (İsteğe bağlı) Yuvarlak ikon.** `ic_launcher_round.png`'leri kullanacaksan
`AndroidManifest.xml`'de `<application>` etiketine ekle:

```xml
android:roundIcon="@mipmap/ic_launcher_round"
```

TV launcher'ları yuvarlak ikon istemiyor; ikon esas olarak sideload
yöneticilerinde ve ayarlar ekranında görünüyor. İstemiyorsan bu PNG'leri hiç
kopyalama.

### Neden legacy PNG'ler gerekli

`minSdk 23`, `mipmap-anydpi-v26` ise adından belli olduğu gibi API 26'dan
itibaren okunuyor. API 23-25'te başka yoğunluk yoksa launcher ikonu boş düşüyor.
PNG seti bu boşluğu kapatıyor.

## Doğrulama

```powershell
.\gradlew.bat assembleDebug
```

Sonra gerçek cihazda: Leanback ana ekranında banner'a bak (isim okunuyor mu),
Ayarlar > Uygulamalar listesinde küçük ikona bak (48 px'te gövde ile kol
ayrışıyor mu).

## Dosyalar

| Yol | Ne |
|---|---|
| `svg/mark.svg` | Şeffaf zeminli işaret, 108 ızgara — düzenlemek için kaynak |
| `svg/mark-mono.svg` | Tek renk varyant, `currentColor` |
| `svg/icon.svg` | Zeminli tam ikon, legacy PNG'lerin kaynağı |
| `gen.py` | PNG üretici. Geometri değişirse buradaki `STEM`/`CHEVRON`/`PIXEL` ile XML'i birlikte güncelle |
| `export/ic_launcher_512.png` | 512x512, README/release için |
| `export/mark_1024_transparent.png` | Şeffaf zeminli büyük işaret |
| `export/tv_banner_1280x720.png` | Banner'ın büyük hâli, release sayfası için |
| `preview.html` | Tüm boyutları ve maskeleri bir arada gösteren önizleme |

`gen.py` tek başına çalışır, bağımlılığı Pillow. Yazı için
`Poppins-Bold` / `Poppins-Medium` bekliyor; yoksa yol sabitlerini değiştir.
