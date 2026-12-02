# 0011 — Güncelleme denetimi ve indirme kendi Worker'ımız üzerinden, APK'da token yok

Status: Accepted
Date: 2026-08-21

## Bağlam

`0003` güncelleme zincirini GitHub Releases üzerine kurdu. Repo private
olduğu için istekler bir fine-grained PAT taşıyor ve token build sırasında
`BuildConfig.GITHUB_UPDATE_TOKEN`'a enjekte ediliyor — yani **kurulu her
APK'nın içinde**. `0003` bunu "kilit değil, dar kapı" diye kabul etmişti.

İki şey bu kabulü geçersizleştirdi:

1. **Ölü token, hiç token olmamasından kötü (2026-08-19'da yaşandı).** Token'ın
   süresi dolunca GitHub 401 dönüyor ve anonim erişime düşmüyor. Kurulu APK
   token göndermeyi bırakamadığı için güncelleme zinciri koptu, TV'ye elle
   kurulum gerekti. `0003` buna 401'de token'sız tekrar deneme yamasıyla
   karşılık verdi — yama, sorunun kendisini değil belirtisini çözüyor.
2. **`0010` ile zaten bir Worker işletiyoruz.** Token'ın duracağı, APK'nın
   içinde olmayan bir yer artık var.

## Karar

Güncelleme denetimi ve APK indirme, `0010`'daki Worker'a taşınıyor. Aynı
Worker, aynı alan adı, ayrı yol öneki:

    GET /v1/update/latest          -> {version, notes, sizeBytes, downloadUrl}
    GET /v1/update/download/{tag}  -> 302, GitHub'ın imzalı adresine

**Token GitHub'a değil Worker secret'ına gider. Uygulamada hiçbir credential
kalmaz.** `BuildConfig.GITHUB_UPDATE_TOKEN`, `GitHubAuthInterceptor` ve
`local.properties`/CI secret zinciri kalkar; `GitHubApi` yerini Worker
uçlarına bırakır.

Asıl kazanç gizlilik değil, **kırılganlığın kalkması**: token'ın süresi
dolunca kurulu APK'lar değil, tek bir Worker secret'ı yenilenir. Televizyona
gitmek gerekmez, 401-fallback hilesine gerek kalmaz.

**Sürüm karşılaştırması sunucuda değil, uygulamada.** Worker en yeni
release'i olduğu gibi döner; "daha yeni mi" sorusunu `AppVersion` yanıtlar.
Sunucu da karşılaştırabilirdi ama o zaman iki ayrı dilin `1.10.0 > 1.9.0`
konusunda anlaşması gerekirdi ve bir gün biri yanılırdı. `0003` zaten tag'i
tek doğruluk kaynağı yapmıştı; karşılaştırma da tek yerde kalıyor.

**İndirme 302 ile, baytlar Worker'dan geçmiyor — ölçüldü (2026-08-21).**
Worker asset'i `Accept: application/octet-stream` + `redirect: manual` ile
ister; GitHub `release-assets.githubusercontent.com` üzerinde auth istemeyen
bir adrese yönlendiriyor. Worker o adresi 302 olarak döner. Canlı ölçüm:
`/v1/update/download/v1.2.0` → 302 → 2.876.749 bayt, asset boyutuyla birebir,
hiçbir kimlik bilgisi olmadan. Yedek yol (Worker'ın asset'i stream etmesi)
kodda duruyor ama kullanılmıyor.

**Uygulama tarafında Retrofit değil, düz OkHttp.** Sunucu adresi artık
çalışma zamanında değişebilen bir ayar; Retrofit base URL'ini kurulduğu anda
sabitliyor. `GitHubApi`, `GitHubReleaseDto` ve `GitHubAuthInterceptor`
tamamen kalktı.

**`latest release` yanıtı Worker'da 5 dakika cache'leniyor** (`caches.default`
+ `Cache-Control: public, max-age=300`; canlıda `cf-cache-status: HIT` ile
doğrulandı). Tek paylaşılan token'la binlerce TV denetim yaparsa GitHub'ın
saatlik limitine çarpılırdı.

`0003`'ün geri kalanı aynen geçerli: imza zinciri ve sabit keystore,
`major.minor.patch` sayısal karşılaştırma, `versionName`'den türetilen
`versionCode`, `PackageInstaller` oturumuna doğrudan stream, süreç başına bir
otomatik denetim + Ayarlar'dan elle, ve denetimin opsiyonel içerik olarak
fail-soft davranması.

**Güncelleme URL'i, senkron URL'inden ayrı bir ayardır.** `0010` senkron için
kendi sunucusunu kurabilmeyi şart koşuyor; gizlilik için senkronu kendine
çeviren biri güncelleme ucunu kaybetmemeli. Güncelleme varsayılanı projenin
Worker'ı olarak kalır.

## Gerekçe

Elenen alternatifler:

- **Mevcut hal (token APK'da).** Ölü token vakasıyla bir kez kırıldı; aynı
  kırılma her token yenilemesinde tekrar mümkün.
- **Repo'yu public yapmak.** Token sorununu çözerdi ama `0003`'ün gerekçesini
  — kaynak ve APK internette listelenmesin — bozar. Worker yolu kaynağı
  kapalı tutuyor.
- **Ayrı bir public APK reposu.** İki repoyu senkron tutmak, tek bir secret'ı
  yenilemekten daha fazla iş.
- **İndirmeyi Worker üzerinden stream etmek (varsayılan olarak).** Çalışır ama
  302 mümkünken gereksiz CPU ve trafik. Yedek yol olarak duruyor.

## Doğrulama

Worker `https://kick-tv-sync.codeoxy.workers.dev` üzerinde canlı.
Uygulama APK'sında hiçbir kimlik bilgisi kalmadı: derlenen `classes*.dex`
içinde `github_pat`, `ghp_` ve `api.github.com` sıfır kez geçiyor.

## Kabul edilen bedeller

Üçü de gerçek, üçü de bilerek kabul edildi:

1. **Tek arıza noktası.** Worker düşerse hem senkron hem güncelleme durur.
   Denetim fail-soft olduğu için ekranda hata çıkmaz. Ama daha ağırı:
   **Worker bir gün kapatılırsa kurulu APK'lar bir daha güncellenemez** — ölü
   token senaryosunun aynısı. Karşılığı, `0010`'da zaten zorunlu tutulan
   madde: **temel URL ayarlardan değiştirilebilir.** Bu bir kaçış kapısı
   değil, bu kararın önkoşuludur.
2. **APK pratikte serbestçe indirilebilir hale gelir.** Repo private kalır,
   kaynak kapalı kalır; ama indirme ucu herkese açıktır. `0003`'ün "APK
   internette listelenmesin" hedefi, "listelenmiyor ama adresini bilen
   indirebiliyor"a dönüşür. Ucu paylaşılan bir sırla korumak, APK'ya yeniden
   anahtar gömmek demek olurdu — bu yüzden korunmuyor.
3. **Elde olmayan bir telemetri oluşur.** Worker artık kaç kurulum olduğunu,
   hangi sürümlerin dolaştığını ve hangi IP'den gelindiğini görür. Faydalı
   olabilir, ama "hiçbir şey toplamıyoruz" denemez. **Karar: istek logu
   tutulmaz**, Cloudflare'in kendi varsayılanları dışında hiçbir şey
   saklanmaz.

## İlgili

- `0003` — Güncelleme zincirinin geri kalanı (imza, kurulum, sürüm
  karşılaştırma) hâlâ oradan okunur; yalnızca token'ın yeri ve indirme yolu
  bu kararla değişti.
- `0010` — Worker, alan modeli, URL'in değiştirilebilir olması.

## Otomatik deploy (2026-12-02, #69)

`.github/workflows/worker-deploy.yml`: master'a push'ta ve yalnız `worker/**`
değiştiğinde migrate → deploy → `verify.mjs` (düşerse 60 sn sonra bir kez
daha). Repo secret'ı `CLOUDFLARE_API_TOKEN`; token'da hesap düzeyinde
**D1 Edit** ve Workers Scripts Write gerekir — yalnız `Workers > kick-tv-sync`
kaynağına bağlı D1 izni migration'da `7403` verir. Deploy'dan sonra
`GITHUB_TOKEN` Worker secret'ının yerinde durduğu `/v1/update/latest`
çağrısıyla doğrulandı (özel repodaki son release dönüyor).
