# 0010 — Cihazlar arası senkron: hesapsız alan, uçtan uca şifreli, kendi Worker'ımız

Status: Accepted
Date: 2026-08-21

## Bağlam

Aynı evde birden fazla TV'ye kurulan uygulama, her cihazda ayrı bir dünya
kuruyor: salonda eklenen favori mutfakta yok, salonda yarım bırakılan üç
saatlik yayın mutfakta baştan başlıyor. `0002` Kick hesabını, `0009` izleme
konumunu bilinçli olarak cihazda tutmuştu; ikisi de senkron ihtiyacını
kapsam dışı bırakmıştı, artık bırakmıyor.

Kısıt: Kick hesabı yok ve olmayacak (`0002`), kendi kullanıcı hesap
sistemimiz de istenmiyor. Ayrıca **APK'ya gömülü anahtar istenmiyor** —
uygulama sideload dağıtılıyor, APK'dan çıkarılan her anahtar herkesindir.

## Karar

### Kimlik yerine "alan"

Kullanıcı hesabı yok. İlk cihazda 256-bit rastgele bir **alan sırrı**
üretilir ve cihazdan hiç çıkmaz. Ondan üç şey türetilir:

    Ed25519 çifti = HKDF(sır, "sign")
    syncId        = base32(public key)      // sunucunun gördüğü tek kimlik
    encKey        = HKDF(sır, "enc")        // AES-GCM, sunucuya asla gitmez

Sunucudaki kayıt: `syncId -> (version, ciphertext)`. E-posta, parola, cihaz
kimliği, kullanıcı tablosu yok. Aynı sırra sahip cihazlar aynı satırı
paylaşır; başka bir kurulum kendi rastgele sırrını üretir ve başka bir satıra
düşer.

**Sahiplik imzayla kanıtlanır.** `syncId` sunucuya gidiyor, yani sunucu onu
biliyor; bilmek yetki vermemeli. Her yazma isteği private key ile imzalanır,
sunucu satırın public key'iyle doğrular. Sunucu ne okuyabilir (içerik
şifreli) ne yazabilir (imzalayamaz), sadece saklar ve doğrular. Sunucuda
parola/token saklanmaz, ağa hiçbir sır gitmez.

### Eşleştirme: kısa, tek kullanımlık kod

TV'de 256 bit elle girilmez. Magic Wormhole kalıbı:

1. Kaynak cihaz "Cihaz ekle" der; 8 karakter Crockford base32 kod üretilir
   (`K7M2-9XQF`), ekranda gösterilir, D-pad harf tekerleğiyle girilir —
   klavye yok.
2. Kaynak cihaz alan sırrını **kodun kendisinden** türetilen anahtarla
   (Argon2id) şifreler ve `H(kod)` altına bırakır. TTL 5 dakika, tek
   okumalık.
3. Yeni cihaz kodu girer, paketi çeker (sunucu anında siler), çözer, alan
   sırrına sahip olur.

Sunucu bu adımda da sırrı göremez. 40 bit + 5 dk TTL + tek okuma + rate-limit,
"favori yayıncı listesi ve izleme konumu" tehdit modeli için yeterli.

**Kimlik doğrulaması kodu taşımaktan ibarettir.** Kodu bir ekrandan okuyup
öbürüne girebiliyorsan iki TV de senindir; bir daha "kimsin" sorulmaz.

Üçüncü cihaz: eşleşmiş **herhangi** bir cihaz yeni kod üretebilir. Tüm
cihazlar kaybedilirse alan kaybedilir — hesap yok, kurtarma yok.

### Senkronlanan ve senkronlanmayan

| Katman | İçerik | Senkron |
|---|---|---|
| Alan | favoriler, VOD konumları | evet |
| Cihaz | kalite tercihi, oynatıcı/chat ayarları, güncelleme kanalı | hayır |

Kalite tercihi paylaşılmaz: salondaki panel ve ağ ile yatak odasındaki aynı
değil.

### Veri modeli senkrona hazırlanıyor

Taşımadan bağımsız olarak, bugünkü model birleştirilemez. Üç değişiklik
önkoşul:

- **Zaman damgası.** Hem favori hem konum kayıt başına `updatedAt` taşır.
  Çakışma kuralı: kayıt başına son yazan kazanır. Pozisyonda `max(ms)`
  alınmaz — geri sarmayı geri alır.
- **Tombstone.** Silinen favori, silinme zamanıyla saklanır ve 90 gün sonra
  düşer. Olmazsa bir cihazda silinen favori diğerinden geri gelir.
- **Kesme kuralı değişir.** `MAX_REMEMBERED = 50` bugün eklenme sırasına
  bakıyor; birleşimde "son güncellenen 50" olur.

Her cihazın kalıcı bir `deviceId`'si olur; kendi yazdığını geri okuyup
döngüye girmemek için.

### Senkron ne zaman olur

- Uygulama ön plana geldiğinde **pull** (ETag; değişmemişse 304).
- Favori değişince ve oynatıcı kapanınca **push**, birkaç saniye debounce ile
  ve yalnızca veri gerçekten değiştiyse (hash karşılaştırması). Oynatıcının
  beş saniyelik periyodik yazmalarının her biri gönderilmez.

**Gerçek zamanlı yansıma yok.** Salon açıkken mutfakta eklenen favori salonda
o anda görünmez, bir sonraki açılışta görünür. Poll ya da SSE eklenmiyor:
senkronun çözdüğü sorun zaten asenkron ("salonda yarım bıraktım, mutfakta
devam ediyorum"). Kabul edilen tek uç durum: aynı VOD iki TV'de aynı anda
izlenirse son kapatanın konumu kazanır.

### Sunucu

**Cloudflare Workers + D1.** Tek dosyalık Worker, iki tablo, dört uç:

    GET  /v1/space/{syncId}   -> 200 blob + ETag | 304 (If-None-Match) | 404
    PUT  /v1/space/{syncId}   If-Match + X-Signature (+ X-Pow ilk yazmada)
                              -> 201 | 200 | 409 | 401 | 403 | 413
    POST /v1/pair             {codeHash, package} -> 201 | 409
    GET  /v1/pair/{codeHash}  -> paket, aynı sorguda silinir | 404

`syncId`, Ed25519 public key'in 52 karakterlik RFC 4648 base32 hâli. Her
`PUT`, şu mesajın üzerine atılmış Ed25519 imzasını `X-Signature` ile taşır:

    {syncId}\n{If-Match}\n{gövde baytları}

Sürüm imzalanan mesajın içinde: yakalanan bir yazma, alan ilerledikten sonra
tekrar oynatılamıyor. `syncId` de içinde: bir imza başka bir alana
taşınamıyor.

**Eşleştirme kodunu cihaz üretir, sunucu değil.** Paket kodun kendisinden
türetilen anahtarla şifrelendiği için kodu sunucunun üretmesi şifrelemeyi
anlamsız kılardı; sunucuya yalnızca `sha256(kod)` gidiyor. Kod uçuştayken
ikinci bir istek 409 alır, böylece ikinci bir "cihaz ekle" birincinin kodunu
sessizce çalamaz.

`If-Match` ile iyimser kilitleme. Sunucu içeriği okuyamadığı için çakışmayı
**tespit eder, çözmez**; 409 alan istemci çeker, birleştirir, tekrar yazar.

Kötüye kullanım freni — paylaşılan sır gerektirmeyenler: yeni alan açarken
hafif proof-of-work (var olan alana yazmada yok), IP başına rate-limit, alan
başına 32 KB tavan, 180 gün dokunulmayan alan cron ile silinir.

Adres `kick-tv-sync.codeoxy.workers.dev`. `workers.dev` alt alanı hesaba ait
ve değiştirilebiliyor, ama **her değişim eski adresi öldürür** — o adrese
bakan kurulu bir APK bir daha ne senkron olur ne güncellenir. Yayınlanmış
sürüm yokken bedeli sıfır, sonrasında değil.

Adres `kick-tv-sync.codeoxy.workers.dev`. `workers.dev` alt alanı hesaba ait
ve değiştirilebiliyor, ama **her değişim eski adresi öldürür** — o adrese
bakan kurulu bir APK bir daha ne senkron olur ne güncellenir. Yayınlanmış
sürüm yokken bedeli sıfır, sonrasında değil.

**Temel URL ayarlardan değiştirilebilir.** Worker repoda durur; sunucuyu
işletene güvenmeyen kendi hesabına deploy edip URL'i girer. Senkron URL'i ile
güncelleme URL'i (`0011`) ayrı ayarlardır.

### Uygulama davranışı

- Senkron **opt-in, varsayılan kapalı**. Kapalıyken uygulama bugünkünün
  aynısı, tek bayt ağ trafiği yok.
- **Fail-soft, ikinci kademe** (`docs/constraints.md`): senkron hatası
  yakalanır, loglanır, yerelde devam edilir. Favori ekranı asla hataya
  düşmez — #54 tam olarak bu hataydı.
- Katılan cihazda zaten veri varsa iki seçenek sunulur: **birleştir**
  (varsayılan) ya da **bu cihazdakini at, alandakini indir**. Sessizce
  birine karar verilmez; 40 favorinin üstüne 2 tanesinin yazıldığını fark
  etmek zordur.
- Bir cihaz aynı anda tek alana bağlıdır. Çoklu alan/profil kapsam dışı.

## Gerekçe

Elenen alternatifler:

- **Manuel dışa/içe aktarma (QR, kod, dosya).** TV'de kamera yok, D-pad ile
  uzun metin girilmez, ve izleme konumu sürekli değişen bir veri. Manuel
  senkron bu veriyi taşıyamaz.
- **Yerel ağ, TV↔TV (NSD/mDNS).** En temizi gibi görünüyor — sunucu yok, veri
  evden çıkmıyor — ama **iki TV'nin aynı anda açık olmasını** gerektiriyor.
  Gerçek senaryo tam tersi: salonda kapatıp mutfakta açıyorsun. Ev
  router'larında multicast'in kapalı olması ve TV kutularının standby'da
  ağdan düşmesi bunun üstüne biniyor.
- **Firebase / Supabase / Upstash'e doğrudan erişim.** Hepsinde istemciye bir
  anon key gömersin; APK'dan çıkar. "Gömülü anahtar yok" kuralıyla
  bağdaşmıyor. Ayrıca Supabase'in atıl projeleri duraklatması var.
- **Kullanıcının kendi deposu (Gist / Drive / WebDAV).** Tek ev için
  çalışırdı ama uygulamayı kuran herkese "önce bir token üret" demek kabul
  edilebilir bir kurulum adımı değil.
- **Deno Deploy + Deno KV.** Ciddi tek rakip; ücretsiz katman biraz daha dar.
  Cloudflare, cron trigger ve rate-limit'i hazır getirdiği için seçildi. Kod
  dört uçtan ibaret; taşınması bir öğleden sonra sürer.
- **Oracle Always Free VM / VPS.** Süresiz ücretsiz (ya da ayda birkaç euro)
  ve limitsiz, ama TLS, yama ve uptime senin işin olur. Ücretsiz katman bir
  gün daralırsa plan B budur.
- **Gerçek zamanlı senkron (SSE / Durable Objects).** Karmaşıklık ve maliyet
  artıyor, çözdüğü senaryo (iki TV aynı anda açık) nadir.

## Kabul edilen bedeller

- Şifrelemeye rağmen sunucu şunları görür: blob boyutu, yazma zamanları, IP.
  "Bu alan akşam 9'da aktif" çıkarılabilir, "ne izlediği" çıkarılamaz.
  Uygulamada ve repoda iki cümlelik gizlilik notu gerekir.
- Kamuya açık bir servis işletmek, işletenin üzerine kalıcı bir sorumluluk
  bindirir. Servis kapanırsa veri kaybolmaz (alan sırrı cihazlarda), yeni URL
  girilir.

## Açık uçlar

- Eşleştirme kodu 8 mi 10 karakter mi? 8 + Argon2id ile başlanıyor; TV'de her
  karakter acı.
- "Kurtarma kodu" (sırrın 48 karakterlik hali) gösterilecek mi? Şimdilik
  hayır: "cihazların varsa veri var" modeli daha anlaşılır.
- Saat sapması: LWW cihaz saatine güveniyor. TV'ler NTP'li, kaba LWW yeterli
  kabul edildi; yanılırsa kayıt başına mantıksal sayaç gerekir.

## İlgili

- `0002` — Kick hesabı yok; bu karar onu değiştirmiyor, favoriler hâlâ Kick'in
  takip listesiyle senkronize edilmiyor.
- `0009` — VOD konumlarının eşikleri geçerli; "yalnızca cihazda kalır" kısmı
  bu kararla değişti.
- `0011` — Aynı Worker güncelleme denetimini de taşıyor.
