# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

@docs/constraints.md

## What this project is

An unofficial Android TV client for [Kick](https://kick.com) (live-streaming platform), written in native Kotlin. It talks to Kick's public web endpoints — there is no backend of our own, and no Kick account login.

The Gradle project is at the repo root; the Android module is `app/`. Design docs are in `docs/`.

This replaces an earlier Flutter app, which now lives in its own repository (`yunuskorkmaz/kick_codeoxy`) and is no longer part of this one.

## Build and test

Windows note: Git Bash trips over `gradlew` (cygpath errors) — use PowerShell.

```
.\gradlew.bat assembleDebug testDebugUnitTest
```

Test yazmadan önce `docs/testing-notes.md`'yi oku. ViewModel test kalıbı ve iki
tekrar eden tuzak orada: `StateFlow` ara `Loading` emisyonunu konfleyip yutuyor,
`asSnapshot()` boş `PagingData` üzerinde timeout'a kadar asılıyor.

## Architecture (decided, see the design spec for full detail)

`docs/specs/2026-08-12-android-tv-native-rewrite-design.md` is the primary source for screen-by-screen behavior, color tokens, and what's deliberately out of scope. Read it before making architectural or UI decisions — don't re-derive choices already made there.

- **Target:** Android TV only (no mobile/tablet), landscape, Leanback launcher
- **UI:** Jetpack Compose for TV — chosen over classic View/Leanback despite targeting low-RAM TV boxes; a deliberate tradeoff, don't revisit without discussion
- **Architecture:** MVVM + Repository, `StateFlow` for UI state, Paging 3 for the infinite grids
- **Networking:** Retrofit + OkHttp. The official OAuth Kick API (`/public/v2/*`) is explicitly out of scope — no developer app registration. Everything goes through undocumented web endpoints (`/api/v1,v2/*`, `/stream/*`)
- **Video:** Media3 (ExoPlayer) — HLS, quality variants resolved automatically from the master playlist
- **Chat:** Read-only, via Pusher WebSocket (public app key, no auth) — connected only while the live player screen is open
- **Local storage:** DataStore for favorites and settings. Favorites and VOD positions sync across the user's own TVs via an opt-in, end-to-end encrypted "space" on our own Cloudflare Worker — no account, no key in the APK (see `docs/decisions/0010-cihazlar-arasi-senkron.md`). Settings stay per-device.
- **Images:** Coil, with a capped memory cache for low-RAM devices

Binding rules live in `docs/constraints.md` (imported above). The design spec covers screen-by-screen behavior, color tokens, and what's deliberately out of scope.

<!-- work:policy:start -->
## İşler ve dokümanlar

İşler **GitHub Issues**'ta, bilgi **`docs/`** altında. Kart adres taşır, bilgi taşımaz.

**Oturum başında**
- `gh issue list --state open --json number,title,labels --limit 50` ile açık işleri gör, hangisine başladığını söyle.
- İşi `gh issue view <N>` ile aç ve `## Kaynaklar` bölümündeki adresleri oku.

**Çalışırken**
- Önce `Kaynaklar`'daki dosyaları oku. **Adres varken arama yapma** — grep/glob ile repo'da dolaşma.
- Adres yoksa ya da yetmiyorsa `docs/INDEX.md`'ye bak; konu→dosya haritası orada.
- `docs/constraints.md` bağlayıcıdır. Not değil, kural.

**Bilgi yazarken — karta değil, `docs/` altına**
- Yeni karar → `docs/decisions/NNNN-baslik.md`, `Status: Accepted`.
- Geçersizleşen karar → eski dosyanın `Status`'ü `Superseded by NNNN` olur. **Silme.**
- Yeni doküman → `docs/INDEX.md`'ye bir satır ekle.
- Kalıcı kural → `docs/constraints.md`.

**Bitirirken**
- Commit mesajına `Fixes #<N>` yaz; issue kapanır ve iş↔dosya bağı kurulur.
- İş bitmediyse kapatma — ne kaldığını issue'ya yorum olarak yaz.

**Yeni iş açarken**
- `## Kabul kriteri` ve `## Kaynaklar` bölümleri dolu olsun. Adressiz iş açma.
- Adreste **satır numarası kullanma**, başlık çapası kullan: `docs/specs/2026-08-12-android-tv-native-rewrite-design.md#navigasyon`.
<!-- work:policy:end -->

## İş takibi: GitHub Project panosu

Bu reponun işleri tek panoda tutulur: https://github.com/users/yunuskorkmaz/projects/5
Yapılacak işin kaynağı panodur; doküman ve plan dosyalarındaki checkbox'lar değil.
Gereken: `gh` girişi ve `project` yetkisi (`gh auth refresh -s project`).

Sabitler (değişmez):
- Project: `5`, owner `yunuskorkmaz`, project ID `PVT_kwHOAE0cAs4Bp0x8`
- Status alanı `PVTSSF_lAHOAE0cAs4Bp0x8zhoOlh8`: Backlog `56177274`, Planlandı `87026363`,
  Yapılıyor `2c324072`, Review `a80ffcc5`, Bitti `1af6467d`
- Öncelik alanı `PVTSSF_lAHOAE0cAs4Bp0x8zhoOlpE`: Yüksek `39db99ea`, Orta `ad7122a3`, Düşük `131a13ad`

Komutlar:
```sh
# Bu reponun panodaki işleri
gh project item-list 5 --owner yunuskorkmaz --format json -L 500 \
  --jq ".items[] | select(.repository | endswith(\"/$(gh repo view --json name -q .name)\")) | \"\(.status)\t#\(.content.number)\t\(.title)\""

# Durum değiştir (item-add, kart zaten varsa mevcut item ID'sini döndürür)
ITEM=$(gh project item-add 5 --owner yunuskorkmaz --url <issue-url> --format json --jq .id)
gh project item-edit --id "$ITEM" --project-id PVT_kwHOAE0cAs4Bp0x8 \
  --field-id PVTSSF_lAHOAE0cAs4Bp0x8zhoOlh8 --single-select-option-id <durum-id>

# Yeni iş: issue aç, sonra yukarıdaki iki komutla panoya ekleyip durumunu ver
gh issue create -t "<başlık>" -b "<gövde>"
```

Akış:
- **İş verildiğinde:** bu reponun işlerine bak. İş bir issue'ya karşılık geliyorsa onu
  kullan. Karşılığı yoksa ve iş tek adımlık değilse issue aç, panoya ekle.
- **Başlarken:** durum `Yapılıyor`. Branch adında issue numarası olsun (`feat/12-short-name`).
- **Yalnız plan yazıldıysa:** durum `Planlandı`, planın yolunu issue'ya yorum olarak yaz.
- **Önemli adımda ve oturum sonunda:** `gh issue comment <no> -b "..."` ile kısa not:
  ne yapıldı, ne kaldı, engel var mı.
- **PR açınca:** gövdeye `Closes #<no>` yaz, durum `Review`. İş bittiğinde `Bitti`.
- **Fark edilen ama istenmeyen işler:** kendiliğinden yapma ve issue açma;
  kullanıcıya listele, isterse `Backlog` olarak ekle.
