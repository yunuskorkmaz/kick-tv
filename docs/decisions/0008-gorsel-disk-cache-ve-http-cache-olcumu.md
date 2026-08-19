# 0008 — Görsel disk cache'i sınırlandı, HTTP cache'i ölçülüp reddedildi

Status: Accepted
Date: 2026-08-19

## Bağlam

`KickTvApplication` özel bir Coil `ImageLoader` kuruyor ve yalnızca bellek
önbelleğini ayarlıyordu. Buradan iki soru çıktı: (1) görseller uygulama
açılışları arasında diskte kalıyor mu, (2) Kick'in yanıtları HTTP cache'ine
uygun mu — yani OkHttp'ye bir `Cache` vermek bir şey kazandırır mı.

İkisi de tahmin edilmedi, ölçüldü (2026-08-19, Android TV emülatörü API 36).

## Ölçüm

**Görseller diskte kalıyor.** Özel `ImageLoader` disk cache'i hiç
yapılandırmasa da Coil 3 kendiliğinden bir tane açıyor: bir ekran dolusu ana
sayfadan sonra `cache/coil3_disk_cache` altında 24 görsel, ~1.1 MB. Yani
"her açılışta thumbnail'lar yeniden iniyor" şüphesi doğru değildi.

**Feed yanıtları cache'lenebilir.** Cihazın kendi isteğinden okundu
(`stream/featured-livestreams/tr`):

```
<-- 200 https://kick.com/stream/featured-livestreams/tr?page=1
cache-control: public, max-age=60
```

Aynı başlık 2. ve 3. sayfada da geldi. Dışarıdan `curl` ile ölçmek mümkün
olmadı — Cloudflare tarayıcı olmayan istemciye 403 dönüyor ve onun
`no-store` başlığı gerçek yanıtı temsil etmiyor.

## Karar

**Görsel disk cache'i açıkça 64 MB'a sabitlendi.** Coil'in varsayılan tavanı
bu uygulamanın ihtiyacından çok yüksek ve hedef cihazın toplam depolaması 8
GB olabiliyor. Bellek önbeceğindeki tutum neyse (kütüphanenin varsayılanına
bırakma), disk için de aynısı geçerli.

**OkHttp'ye `Cache` verilmedi.** Yanıtlar cache'lenebilir olduğu hâlde:
feed'in `max-age`'i 60 saniye ve repository zaten aynı 60 saniyelik pencereyi
bellekte tutuyor (bkz. `0009`/#35). Aynı pencereyi ikinci kez, bu kez diskte
kurmak yalnızca tekrar olmazdı — **yenilemeyi de bozardı**: rail'de Ana
Sayfa'ya basmak bellekteki sayfaları düşürüyor, ama HTTP cache'i tazeliği
dolmamış yanıtı yine de sunar ve tuş çalışmıyormuş gibi görünürdü.

Kazanç yalnızca süreç yeniden başladığında ve 60 saniye içinde uygulamanın
yeniden açıldığı durumda olurdu; bunun için yenileme davranışını riske atmaya
değmez.

## Yeniden değerlendirme koşulu

Feed dışındaki uçlar (kanal detayı, kategoriler, arama) için daha uzun
`max-age` ölçülürse HTTP cache'i yeniden gündeme gelebilir. O zaman
yenilemenin `CacheControl.FORCE_NETWORK` ile ayrılması şart.
