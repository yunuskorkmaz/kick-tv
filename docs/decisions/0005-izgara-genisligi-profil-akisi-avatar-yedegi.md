# 0005 — Izgara genişliği, profilin tek akış olması, avatar yedeği

Status: Accepted
Date: 2026-08-18

Issue #25'teki dört yerleşim maddesi. Üçü düz düzeltme; dördüncüsü kök nedeni
doğrulanamadığı için ayrıca not edilmeye değer.

## Karar

**Sütun sayısı sabit değil, genişlikten türüyor.** `GridCells.Fixed(5)` yerine
`GridCells.Adaptive(minSize = 200.dp)` — `LiveChannelCard.kt` içinde
`LiveChannelGridCells` olarak tanımlı, ana sayfa ve kategori detayı aynı
değeri kullanıyor. 1080p bir TV kendini çoğunlukla 960dp genişlikte bildirir;
rail ve padding düşünce grid'e ~856dp kalıyor, beş sütun kart başına ~170dp
demekti. Kanal adı ve başlık koltuk mesafesinden okunmuyordu. 200dp eşiği
standart bir TV'de dört sütun veriyor, gerçekten geniş bir panelde daha fazla.
Sütun sayısını ekran boyutundan okumanın Compose'daki karşılığı budur; ayrı
bir `BoxWithConstraints` ölçümüne gerek yok.

**Profil tek bir kayan grid.** Banner ve kanal başlığı grid'in dışında,
`Column` içinde sabit duruyordu; medya grid'ine ekrandan artan yükseklik
kalıyordu ve bu 1080p'de bir satırdan biraz fazlaydı. İkisi de artık
`GridItemSpan(maxLineSpan)` ile tam genişlik birer grid öğesi: kullanıcı aşağı
indikçe kayıp gidiyorlar, liste tüm ekranı alıyor.

Yan etki: grid'in `contentPadding`'i banner'a da uygulanıyor, yani banner
kenara dayanmak yerine 32dp içeriden başlıyor. Kabul edildi — TV'de overscan
payı zaten isteniyor, ve tersi (banner'ı taşırmak) için lazy grid'de temiz bir
yol yok.

**Süre bir saati geçince `h:mm:ss`.** (Geçmiş yayınlar için bu biçim #60 ile
`hh:mm`'e çevrildi: saniye, saatlerce süren bir kayıtta gürültü ve dolgusuz
"45:23" dakika mı saat mi belli değil. Clip'ler `m:ss`'te kaldı.) `formatDuration` yalnızca `m:ss`
üretiyordu; üç saatlik bir yayın "185:23" olarak çıkıyordu. Clip'ler `m:ss`'te
kaldı, orada saat alanı her zaman sıfır olurdu. Fonksiyon test edilebilsin
diye `feature/profile/DurationFormat.kt`'ye taşındı.

**Kart yerleşimi: başlık kendi satırında.** Başlık avatarın sağına, kanal
adının altına asılıydı; avatarın altındaki genişlik boşa gidiyor ve başlık
erken sarıyordu. Artık avatar + kanal adı bir satır, başlık altında tam kart
genişliğinde. Avatar 32dp.

Aynı düzeltmede tipografi hiyerarşisi spec'e uyduruldu, sonra emülatörde
fazla büyük bulunduğu için başlık 14sp Medium'a çekildi. Spec kartı "başlık
16sp+ > kanal adı > kategori 13sp+" diye tanımlıyor; 17sp SemiBold iki satır
bir 200dp kartta küçük resmi eziyordu. Kanal adı `bodySmall` (13sp) +
`TextSecondary`, başlık 14sp + `TextPrimary` — hiyerarşi duruyor, blok
şişmiyor.

**Avatar yokken baş harf.** Kart üzerindeki yayıncı avatarı boş görünüyordu.
Coil, `model = null` için hiçbir şey çizmiyor; geriye `SurfaceElevated` rengi
bir daire kalıyor ve bu "bozuk görsel" gibi okunuyor. `BroadcasterAvatar`
(`core/ui/`) baş harfi altta tutuyor, görsel gelirse üstünü örtüyor.

Kök neden (2026-08-19 canlı doğrulandı): Kick aynı URL'yi üç isimle gönderiyor.
Kanal detayı (`/api/v1/channels/{slug}`) `user.profile_pic`; arama
`user.profilePic`; featured-livestreams `user.profilepic` (tek kelime, küçük
harf). `ChannelUserDto` her ismi ayrı alan olarak okuyor, `avatarUrl` ilk
dolu olanı veriyor.

İkinci kırılma: `files.kick.com` Referer olmadan 403 dönüyor. Coil varsayılan
OkHttp istemcisi Referer göndermiyor, görsel yüklenmeyince baş harf yedeği
kalıyordu. ImageLoader Kick Referer + tarayıcı User-Agent ile istek atıyor.

Üçüncü: Kick CDN OCSP zımbası, saati kaymış kutuda (ve emülatörde) "validity
interval is out-of-date" ile zinciri reddediyor. ImageLoader yalnızca bu
hatada zinciri sistem CA'larına revocation kapalı yeniden doğruluyor;
hostname kontrolü duruyor.
