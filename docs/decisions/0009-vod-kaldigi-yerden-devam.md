# 0009 — Geçmiş yayınlar kaldığı yerden devam ediyor, clip'ler etmiyor

Status: Accepted
Date: 2026-08-19

> **Not (2026-08-21):** "Konum yalnızca cihazda kalır" kısmı `0010` ile
> değişti; konumlar opt-in senkronla cihazlar arasında paylaşılıyor. Neyin
> saklanmaya değer olduğuna dair eşikler ve clip'lerin kapsam dışı kalması
> aynen geçerlidir. `MAX_REMEMBERED` kesme kuralı senkronda "son güncellenen
> 50" olur (bkz. `0010`).

> **Not (2026-08-28):** Periyodik yazma tek başına yetmiyordu — son tick ile
> çıkış arasındaki konum ve pause'dan sonra bırakılan konum hiç yazılmıyor,
> diğer TV yanlış yerden (ya da baştan) devam ediyordu. Yerel periyodik yazma
> 5 sn'de kaldı (pause/çıkış artık kritik anları kapattığı için kısaltmaya
> gerek yok). Üç yeni "yaz + **debounce'suz** push" noktası eklendi
> (`VodPlayerViewModel.syncPositionNow`, `syncSoon(0)`):
> - **pause anında** — tick pause'da yazmayı bıraktığı için,
> - **ekran kapanırken** `onDispose`'da,
> - **oynarken 5 dk'da bir** — uygulamayı sistem oynatma sırasında öldürürse
>   (`onDispose` çalışmaz) o ana kadarki konumun da gitmesi için.
>
> Bu yazmalar `viewModelScope`'ta değil, uygulama ömürlü `@SyncScope`'ta
> yapılıyor; ekran yıkılırken bile tamamlanıyor. `0009`'un "ekran kapanırken
> yazma, scope ölür" gerekçesi bu yüzden çürümüyor. `0010`'un "her 5 sn'lik
> yazmayı gönderme" kuralına da aykırı değil: push insan frekansında (pause/
> çıkış) ya da 5 dk'lık kaba checkpoint'te; oynarken her tick push edilmiyor.
> Cloudflare free tier'a etkisi TV başına günde ~onlarca istek — ihmal
> edilebilir.

## Bağlam

Üç saatlik bir geçmiş yayını yarıda bırakıp geri dönen kullanıcı, her
seferinde baştan başlıyordu. Spec bu davranışı ne kapsam içine alıyordu ne
kapsam dışına; #49 ile karara bağlandı.

## Karar

**Konum yerel olarak saklanıyor.** DataStore'da tek bir JSON haritası
(`playback_positions`), favoriler gibi yalnızca cihazda. Kick'in senkronize
edilecek bir izleme geçmişi yok ve uygulamanın hesabı yok.

**Ne saklanacağı dar tutuldu.** Yanlış bir "devam", hiç devam etmemekten daha
rahatsız edici:

- Süresi 5 dakikadan kısa kayıtlar hiç saklanmaz.
- İlk 30 saniye saklanmaz — orada "kaldığın yer" diye bir şey yok.
- Sona 1 dakikadan az kalmışsa kayıt bitmiş sayılır, konum silinir.
- `STATE_ENDED` de konumu siler.
- En fazla 50 kayıt tutulur; en eskisi düşer, tekrar izlenen kayıt en yeniye
  taşınır.

**Clip'ler kapsam dışı.** Clip'ler saniyeler sürüyor ve oynatıcı onları
`REPEAT_MODE_ONE` ile döngüye alıyor; döngüdeki bir clip'in "kaldığı yer"i
yok. Süre eşiği zaten hepsini eliyor, dolayısıyla clip oynatıcısına hiç kod
eklenmedi.

**Yazma oynatma sırasında yapılıyor**, ekran kapanırken değil: ekranın
ViewModel scope'u kapanışta iptal ediliyor ve o sırada başlatılan bir yazma
bitmeyebilir. Beş saniyede bir yazmak, kullanıcının bıraktığı yere yeterince
yakın.

## Gerekçe

Elenen alternatif: konumu uygulama ömrü boyunca yaşayan bir coroutine
scope'una yazmak. Bir singleton scope'u yalnızca bunun için eklemek, beş
saniyelik periyodik yazmanın zaten çözdüğü bir sorun için fazlaydı.
