# 0003 — Otomatik güncelleme GitHub Releases + PackageInstaller ile

Status: Accepted
Date: 2026-08-18

> **Not (2026-08-21):** Token'ın yeri ve APK'nın indirilme yolu `0011` ile
> değişti — istekler artık kendi Worker'ımıza gidiyor ve APK'da hiçbir
> credential yok. Aşağıdaki `## Token` bölümü ve "401 alınca token'sız tekrar
> dene" davranışı geçersizdir. Kararın geri kalanı (imza zinciri, sürüm
> karşılaştırma, `PackageInstaller` yolu, fail-soft denetim) geçerlidir.

## Bağlam

Uygulama sideload ile dağıtılıyor; Play Store ya da başka bir mağaza yok.
Yeni sürümü kullanıcıya ulaştıracak bir yol olmazsa her güncelleme elle APK
kurmayı gerektirir. Televizyonda bu pratikte hiç yapılmaz.

Bağlayıcı kısıt: Android, aynı `applicationId`'ye sahip bir APK'yı farklı bir
anahtarla imzalanmışsa kurmayı reddeder (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
Yani güncelleme zinciri ancak sabit bir release keystore ile başlar ve o
keystore kaybedilirse zincir kopar.

## Karar

Sürüm denetimi `api.github.com/repos/yunuskorkmaz/kick-tv/releases/latest`
üzerinden yapılıyor. Repo private; istekler fine-grained PAT taşır
(`Contents: Read`, yalnızca bu repo, hesap izni yok). Token git'e girmez:
`local.properties` / `RELEASE_READ_TOKEN` / CI secret, build'de
`BuildConfig.GITHUB_UPDATE_TOKEN`. APK içinden çıkarılabilir — kilit değil,
public Releases yerine dar kapı. Kick isteğine bu header hiç eklenmez.

APK, asset'in API `url` alanından (`Accept: application/octet-stream`)
`PackageInstaller` oturumuna doğrudan stream edilir. `browser_download_url`
private repoda oturum çerezi ister; TV'de 404 olur.

Token yoksa denetim 404'te fail-soft döner; açılıştaki denetimde ekranda hata
yok (elle denetimde "Denetlenemedi" der, bkz. #53).

**Ölü token, hiç token olmamasından kötü (2026-08-19'da yaşandı).** Token'ın
süresi dolunca GitHub isteği tümden reddediyor: repo public olsa bile 401
dönüyor, anonim erişime düşmüyor (ölçüm: repo public iken token'sız 200, ölü
token ile 401). Kurulu APK token'ı göndermeyi bırakamadığı için güncelleme
zinciri koptu ve TV'ye elle kurulum gerekti. Bu yüzden istemci artık **401
alınca isteği token'sız bir kez daha deniyor**: repo geçici olarak public
yapılırsa kurulu sürüm kendini kurtarabiliyor, televizyona gitmek
gerekmiyor.

- **Karşılaştırma:** release tag'i ve kurulu `versionName` `major.minor.patch`
  olarak parse edilip sayısal karşılaştırılıyor (`AppVersion`). String
  karşılaştırma `1.10.0 < 1.9.0` derdi. Parse edilemeyen sürüm "güncelleme
  yok" demek, asla "yine de öner" değil.
- **versionCode:** `versionName`'den türetiliyor (`app/build.gradle.kts`), elle
  yazılmıyor — ikisinin birbirinden kayması mümkün olmasın diye.
- **Kurulum:** Geçici dosya ve FileProvider yok; bayt akışı doğrudan
  `PackageInstaller` oturumuna yazılıyor ve oturum ancak akış eksiksiz
  tamamlanınca commit ediliyor. Yarım inen APK paket yöneticisine hiç ulaşmaz,
  ve düşük depolamalı TV kutusuna APK'nın ikinci bir kopyası yazılmaz.
- **Hata davranışı:** Denetim opsiyonel içerik. Başarısız olursa loglanır ve
  `null` döner; ekranda hata görünmez (`docs/constraints.md` fail-soft kuralı).
- **Denetim sıklığı:** Süreç başına bir kez otomatik, artı Ayarlar'dan elle.

## Gerekçe

Elenen alternatifler:

- **`ACTION_INSTALL_PACKAGE` intent'i + FileProvider:** API 29'dan beri
  deprecated, APK'yı diske ikinci kez yazmayı ve bir FileProvider tanımını
  gerektiriyor. `PackageInstaller` hem güncel hem daha az hareketli parça.
- **`DownloadManager`:** İndirmeyi sisteme devredip bildirim çubuğundan
  ilerleme göstermek TV'de anlamsız; ayrıca yine diske yazıp ayrıca kurmak
  gerekiyor.
- **Sürüm karşılaştırmasını asset adındaki versionCode'dan okumak:** Tag'i tek
  doğruluk kaynağı yapmak daha az koordinasyon istiyor.
- **Kendi güncelleme sunucumuz:** Backend yok ve istenmiyor (bkz. `0002`).
- **Public repo / ayrı public APK reposu:** Ev kullanımı için kaynak ve
  APK internette listelenmesin diye elendi. Private Releases + dar PAT.

## Token

GitHub → Settings → Developer settings → Fine-grained tokens:

- Resource owner: sen, repository: yalnızca `kick-tv`
- Repository permissions: **Contents: Read** (Release asset için GitHub'ın
  verdiği en dar kutu; kaynak da okunur — o yüzden token sızarsa iptal et)
- Account permissions: hiçbiri
- Expiration: bir süre koy, bitince yenile + yeni APK

```
# local.properties (gitignored)
githubUpdateToken=github_pat_...
```

```
gh secret set RELEASE_READ_TOKEN
```

CI `assembleRelease` bu secret olmadan APK basmaz. `v1.0.2` token'sız çıktı;
TV'nin kendini güncellemesi bir sonraki tag'den itibaren.

## Bilinen açık uçlar

- "Bilinmeyen kaynaklar" izin ekranı (`ACTION_MANAGE_UNKNOWN_APP_SOURCES`) her
  TV firmware'inde yok. `ApkInstaller.openUnknownSourcesSettings()` sırayla
  per-app ekranı, güvenlik ayarları ve genel ayarları deniyor; hiçbiri
  açılmazsa kullanıcıya yazıyla anlatılıyor. Gerçek cihazda doğrulanmadı.
- Mevcut debug kurulumların üzerine bu zincir inemez; bir kereliğine elle
  kaldırma gerekiyor (favoriler/ayarlar da silinir).
- İmzalı APK'yı Release'e basan hat: tag push'u GitHub Actions ile
  `assembleRelease` çalıştırıp asset ekler (bkz. `0006`). Yerelde
  `keystore.properties` + `assembleRelease` aynı işi görür.
