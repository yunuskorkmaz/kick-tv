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

## İş takibi: Backlog.md

Bu reponun işleri `backlog/` klasöründeki Backlog.md görevleridir (kimlik öneki `KIK-`).
Yapılacak işin kaynağı budur. GitHub Project panosu kullanılmaz; eski issue'lar arşiv olarak
kalır. Görev dosyaları elle değil `backlog` CLI ile değiştirilir. Ayrıntı için
`backlog instructions task-creation|task-execution|task-finalization`.

Akış:
- **İş verildiğinde:** `backlog task list` ve `backlog search` ile bak. Karşılığı yoksa ve iş
  tek adımlık değilse görev aç: açıklama ve doğrulanabilir kabul ölçütleri (`--ac`, her ölçüt
  için ayrı bayrak). Bir görev = bir bağlam penceresi = bir PR.
- **3+ adım ya da bağımlı adımlar:** küçük görevlere böl, `--dep` ile bağla, `backlog task list
  --ready` ile bağımlılığı çözülmüş olanlardan ilerle.
- **Başlarken:** durum `In Progress`, assignee kendin. Plan istenmişse planı göreve yaz
  (`--plan`) ve onay bekle.
- **Önemli adımda ve oturum sonunda:** `--notes` ile kısa not: ne yapıldı, ne kaldı, engel var mı.
  Kullanıcıya soru gerekiyorsa `backlog task ask <id> "<soru>"`.
- **Bitince:** kabul ölçütlerini işaretle (`--check-ac`), `--final-summary` yaz, durum `Done`.
- **Branch ve PR:** branch adında görev kimliği olsun (`feat/kik-12-short-name`), PR gövdesine
  görev kimliği yazılır. Görev dosyası değişiklikleri kodla aynı PR'a girer.
- **Worktree:** worktree'de çalışan ajan görev durumunu kendi branch'inde günceller. `autoCommit`
  açık olduğu için her `backlog task ...` işlemi görev dosyasını kendiliğinden commit eder
  (yalnız `backlog/` dosyaları, push yok; "commit yalnız istendiğinde" kuralının tek istisnası).
  Ana dizindeki `backlog task list` bunu merge'e kadar göstermez, `backlog browser` commit
  edilmiş durumu diğer branch'lerden de gösterir.
- **Fark edilen ama istenmeyen işler:** kendiliğinden yapma ve görev açma; kullanıcıya listele,
  isterse `draft` olarak ekle.

<!-- BACKLOG.MD GUIDELINES START -->
<!-- backlog.md-instructions-version: 1.57.4 -->
<CRITICAL_INSTRUCTION>

## Backlog.md Workflow

This project uses Backlog.md for task and project management.

**At the beginning of each conversation in this project, run `backlog instructions overview` before answering or taking action. Re-read it only if you have not read it yet in the current conversation.**

Use the overview to decide whether to search, read, create, or update Backlog tasks.

Before task lifecycle actions, read the matching detailed guide:
- `backlog instructions task-creation` before creating or splitting tasks
- `backlog instructions task-execution` before planning, changing status or assignee, adding a plan or implementation notes, or implementing task work
- `backlog instructions task-finalization` before checking acceptance criteria, writing final summaries, or moving tasks to terminal statuses

Use `backlog <command> --help` before running unfamiliar commands. Help shows options, fields, and examples.

Do not edit Backlog task, draft, document, decision, or milestone markdown files directly. Use the `backlog` CLI so metadata, relationships, and history stay consistent.

</CRITICAL_INSTRUCTION>
<!-- BACKLOG.MD GUIDELINES END -->
