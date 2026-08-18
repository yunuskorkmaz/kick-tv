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

**Süre bir saati geçince `h:mm:ss`.** `formatDuration` yalnızca `m:ss`
üretiyordu; üç saatlik bir yayın "185:23" olarak çıkıyordu. Clip'ler `m:ss`'te
kaldı, orada saat alanı her zaman sıfır olurdu. Fonksiyon test edilebilsin
diye `feature/profile/DurationFormat.kt`'ye taşındı.

**Kart yerleşimi: başlık kendi satırında.** Başlık avatarın sağına, kanal
adının altına asılıydı; avatarın altındaki genişlik boşa gidiyor ve başlık
erken sarıyordu. Artık avatar + kanal adı bir satır, başlık altında tam kart
genişliğinde. Avatar 28dp'den 40dp'ye çıktı.

Aynı düzeltmede tipografi hiyerarşisi spec'e uyduruldu. Spec kartı "başlık
16sp+ > kanal adı > kategori 13sp+" diye tanımlıyor ama kod tersini yapıyordu:
kanal adı `titleMedium` (17sp), başlık `bodySmall` (13sp). Başlık artık
`titleMedium` + `TextPrimary`, kanal adı `bodyMedium` + `TextSecondary`.
Ekrandaki asıl bilgi hangi yayın olduğu, kimin yayınladığı değil.

**Avatar yokken baş harf.** Kart üzerindeki yayıncı avatarı boş görünüyordu.
Coil, `model = null` için hiçbir şey çizmiyor; geriye `SurfaceElevated` rengi
bir daire kalıyor ve bu "bozuk görsel" gibi okunuyor. `BroadcasterAvatar`
(`core/ui/`) baş harfi altta tutuyor, görsel gelirse üstünü örtüyor.

## Doğrulanamayan nokta — avatarın kök nedeni

`browserAvatarUrl`, `channel.user.profile_pic` alanından geliyor. Bu alanın
`stream/featured-livestreams` yanıtında gerçekten bulunup bulunmadığı
doğrulanamadı: endpoint bu makineden Cloudflare tarafından 403 ile
engelleniyor (tarayıcı başlıklarıyla da), ve tasarım spec'i alan şemasını
belgelemiyor.

Yani iki ihtimal açık: (a) alan yanıtta hiç yok, (b) var ama başka bir adla.
Baş harf yedeği her iki durumda da doğru davranıyor, ama (b) ise gerçek resim
hâlâ gelmiyor demektir. Ayırt etmek için tek yol elde gerçek gövde: debug
build'de `HttpLoggingInterceptor` seviyesini geçici olarak `BODY` yapıp
`LivestreamDto`'nun bir örneğine bakmak. O yapılana kadar `ChannelSummaryDto`
şemasına güvenilmemeli.
