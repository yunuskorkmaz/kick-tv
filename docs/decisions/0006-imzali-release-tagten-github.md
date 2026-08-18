# 0006 — Release imzası ve tag'ten GitHub Release

Status: Accepted
Date: 2026-08-18

## Bağlam

İstemci tarafı (`0003`) GitHub Releases'teki son APK'yı indirip kuruyor. Karşılaştıracağı
bir Release ve imzalı bir APK yoksa özellik boşuna çalışır. Geliştirme bu makinede;
akış: derle, commit, tag at, Release çıksın, televizyondaki kurulum "yeni güncelleme"
desin.

## Karar

**Tek keystore, sonsuza kadar.** `keystore/kick-tv-release.jks` yerelde durur,
repoya girmez. Parolalar `keystore.properties` içinde (gitignored). CI aynı
dosyayı GitHub secrets'tan üretir (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
`KEY_PASSWORD`). Anahtar kaybolursa güncelleme zinciri kopar; yedek bu yüzden
reponun dışında durmalı — JKS ve `keystore.properties` bir kopyası şifreli
olarak ayrı bir yerde kalsın.

CI secrets bir kerelik:

```
base64 < keystore/kick-tv-release.jks | tr -d '\n' | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PASSWORD   # storePassword, stdin
gh secret set KEY_PASSWORD        # keyPassword, stdin
gh secret set RELEASE_READ_TOKEN  # fine-grained PAT, Contents: Read, bu repo
```

**Sürüm tag'dir.** `v1.2.0` push edilince workflow `-PappVersionName=1.2.0`
ile `assembleRelease` çalıştırır; `RELEASE_READ_TOKEN` APK'ya gömülür.
`versionCode` hâlâ `versionName`'den türüyor. Yerel debug `1.0.0` kalır;
televizyona giden her APK bir tag'den gelir.

**Asset adı `.apk` ile biter.** `kick-tv-1.2.0.apk` — `UpdateRepository` uzantıya
göre seçer. Draft/prerelease basılmaz.

**Debug üzerine inmez.** İlk imzalı kurulum bir kereliğine `adb uninstall
com.codeoxy.kicktv` ister. Favoriler ve ayarlar gider. Ondan sonra aynı
keystore ile imzalanmış her yeni tag, uygulama içinden onayla iner.

## Yerel yayın (CI secrets yokken)

```
./gradlew assembleRelease -PappVersionName=1.0.1
cp app/build/outputs/apk/release/app-release.apk kick-tv-1.0.1.apk
gh release create v1.0.1 kick-tv-1.0.1.apk --title v1.0.1
```

Windows'ta `.\gradlew.bat`, PowerShell. İlk imzalı kurulum `1.0.0` debug'ın üzerine inmez;
televizyonda bir kere `adb uninstall com.codeoxy.kicktv` gerekir. İlk yayınlanan tag
`v1.0.1` olsun — kurulu sürümle aynı numarayı basmak updater'a "yeni bir şey yok" dedirtir.

## Baseline profile

`androidx.profileinstaller` APK'da. Gerçek `baseline-prof.txt` bir makrobenchmark
koşusu ister; o ölçüm ilk imzalı release televizyona kurulduktan sonra yapılır.
Installer şu an no-op — ilk açılış jank'i henüz kapanmaz.
