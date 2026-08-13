# Kick Codeoxy — Android TV Native Yeniden Yazım Tasarımı

**Tarih:** 2026-08-12
**Durum:** Onaylandı

## Bağlam

Mevcut `kick_codeoxy` uygulaması Flutter ile yazılmış, Android TV (Leanback) hedefli, Kick.com'un genel/gizli web endpoint'lerini kullanan bir istemci. 3 sekmeli yapı (Canlı / Takip Edilenler / Arama), yerel favoriler (Kick hesabına giriş yok), basit bir video oynatıcı içeriyor.

Bu doküman, uygulamanın **sadece Android TV** hedefli, **native Kotlin** ile, performans ve düşük RAM cihazlar önceliğiyle sıfırdan yeniden yazımının tasarımını kapsar. Görsel tasarım tamamen yenileniyor; mevcut Flutter tasarımı referans/kısıt değildir.

## Mimari ve Teknoloji Yığını

- **Platform:** Sadece Android TV, native Kotlin
- **UI:** Jetpack Compose for TV
- **Mimari desen:** MVVM + Repository — `ViewModel` + `StateFlow`, ekran/domain başına repository (Channels, Categories, Clips, Favorites)
- **Ağ:** Retrofit + OkHttp
  - Sadece gizli/genel web endpoint'leri (`/api/v1,v2/*`, `/stream/*`) kullanılıyor — resmi OAuth API (`/public/v2/*`) kapsam dışı bırakıldı (developer app kaydı/credential yönetimi istenmiyor)
  - Tüm istekler credential'sız, doğrudan HTTP, hata toleranslı (Kick tarafından habersiz değiştirilebilir; bu risk artık tüm veri kaynağı için geçerli)
- **Görsel yükleme:** Coil, düşük RAM cihazlar için bellek cache limiti ayarlı
- **Video oynatıcı:** Media3 (ExoPlayer), HLS (m3u8)
- **Yerel depolama:** DataStore (Favoriler, Ayarlar)
- **Sayfalama:** Paging 3, gizli endpoint'in kendi sayfa numarasıyla (Laravel-tarzı `current_page`/`next_page_url`) — ayrı bir cursor şeması gerekmiyor
- **Chat:** OkHttp WebSocket ile Pusher protokolüne bağlanma (public app key: `32cbd69e4b950bf97679`, salt-okunur, login gerekmiyor)

## API Kaynakları (doğrulandı)

| Kaynak | Endpoint | Auth | Kullanım |
|---|---|---|---|
| Gizli | `GET kick.com/stream/featured-livestreams/{lang}` | Yok | Ana sayfa canlı yayın listesi (Laravel-tarzı sayfalama: `current_page`/`next_page_url`) |
| Gizli | `GET /api/v1/categories` | Yok | Kategori listesi |
| Gizli | `GET /api/v1/categories/{category}` | Yok | Kategori detayı + o kategoride canlı olan kanallar |
| Gizli | `GET /api/v2/channels/{channel}/videos/latest` | Yok | VOD/geçmiş yayın listesi |
| Gizli | `GET /api/v2/channels/{channel}/clips`, `/api/v2/clips/{clip}` | Yok | Clip listesi + oynatma |
| Gizli | `GET /api/v1/channels/{slug}` | Yok | Kanal detayı, banner, playbackUrl, takipçi sayısı |
| Gizli | `GET /api/v1/video/{uuid}` | Yok | VOD kaynak (source) URL'si |
| Gizli | `GET /api/search?searched_word=` | Yok | Arama |
| Gizli | `GET emotes/{channel}` | Yok | Kanala özel + global emote listesi (chat overlay) |
| Gizli | `GET api/v1/channels/{channel}/livestream`, `current-viewers` | Yok | Anlık izleyici sayısı (polling) |
| Gizli | `GET api/v1/{channel}/chatroom` / `api/v2/channels/{channel}/chatroom` | Yok | Chatroom ID (Pusher kanalına bağlanmak için gerekli) |
| Pusher WS | `wss://ws-us2.pusher.com` | Public key (login yok) | Canlı chat mesajları (salt-okunur) |

Not: Resmi OAuth API (`/public/v2/*`) kapsam dışı — kullanıcı developer app kaydı/credential yönetimi istemiyor. Tüm veri gizli/genel web endpoint'lerinden geliyor; bu, tüm veri kaynağı için "Kick habersiz değiştirebilir" riskini taşıdığı anlamına gelir — repository katmanı bunu hata-toleranslı ele almalı. Kalite/bitrate seçimi ayrı bir API gerektirmiyor; `playback_url`/`source` standart HLS master playlist olduğundan Media3 varyantları otomatik çözer.

**Kaynak doğrulama (2026-08-12):** `fb-sean/kick-website-endpoints`, `Bukk94/KickLib` (C#, aynı endpoint'leri modelliyor — emote/poll/leaderboard/chatroom event desteği çapraz doğrulandı), `cibere/kick.py` (global+per-streamer emote desteğini doğruluyor). Resmi `KickEngineering/KickDevDocs`'ta webhook event'leri (`livestream.status.updated` vb.) mevcut ama bunlar sunucu tarafına push edilir — native TV istemcisi tek başına dinleyemez, kapsam dışı. `sarperavci/kick-unofficial-api` kendi Cloudflare-bypass proxy sunucusu gerektiriyor, istemciden doğrudan kullanılamaz, kapsam dışı. Poll (`api/v2/channels/{channel}/polls`) ve leaderboard/top-gifter (`api/v2/channels/{channel}/leaderboards`) endpoint'leri doğrulandı ama kapsamda değil (kullanıcı tercihi).

## Navigasyon

Sol D-pad rail (daralır/genişler, Android TV Home tarzı), 5 öğe:

1. 🏠 Ana Sayfa
2. 📂 Kategoriler
3. ⭐ Favoriler
4. 🔍 Arama
5. ⚙️ Ayarlar

## Ekranlar

| Ekran | İçerik |
|---|---|
| **Ana Sayfa** | Sonsuz kaydırmalı canlı yayın grid'i (`stream/featured-livestreams/{lang}`, Laravel-tarzı sayfalama). Kart: thumbnail, CANLI rozeti, izleyici sayısı, yayıncı avatarı+adı, başlık, kategori. |
| **Kategoriler** | Grid: kategori kapak görseli + isim + toplam izleyici. Tıklanınca → o kategoride canlı olanların sonsuz kaydırmalı grid'i. |
| **Favoriler** | Yerel DataStore listesi. Açılışta her kanalın canlı durumu taze çekilir; canlı olanlar üstte, offline olanlar altta gruplanır. |
| **Arama** | D-pad ekran klavyesi (A-Z + boşluk/sil/onay) + sonuç grid'i (kanal + canlı rozeti). |
| **Kanal Profili** | Banner, avatar, kullanıcı adı, takipçi sayısı, Favorilere Ekle/Çıkar, canlıysa "Canlı İzle", **Clip'ler** sekmesi, **Geçmiş Yayınlar** sekmesi (VOD grid). |
| **Canlı Oynatıcı** | Media3 tam ekran + chat overlay (aç/kapat, varsayılan Ayarlar'dan gelir). |
| **VOD Oynatıcı** | Media3 + progresif seek. |
| **Clip Oynatıcı** | Kısa video oynatma. |
| **Ayarlar** | Varsayılan chat aç/kapat, favori sıralama tercihi. |

## Görsel Tasarım / Tema

**Renk paleti:**
- Zemin: `#0B0E0F` (ana), `#14171A` (kart/yüzey), `#1E2225` (rail, dialog)
- Vurgu: `#53FC18` (Kick yeşili — focus, CANLI rozeti, aktif sekme)
- Metin: `#F5F5F5` (birincil), `#9BA1A6` (ikincil/meta)

**Derinlik:** Zemin katmanları birbirinden hafif ayrışan gri tonları + kart üstünde thumbnail okunabilirliği için alttan yukarı hafif gradient.

**Focus davranışı (performans önceliği, scale animasyonu yok):**
- Seçili kart: 2dp `#53FC18` kenarlık + hafif `drawBehind` glow (blur/shader değil)
- Geçiş: 100-120ms alpha animasyonu

**Kart tasarımı:** Thumbnail üstünde CANLI + izleyici rozetleri (`#53FC18` zemin, siyah metin), artırılmış köşe yarıçapı, güçlendirilmiş tipografi hiyerarşisi (başlık 16sp+ > kanal adı > kategori 13sp+).

**Tipografi:** Sistem fontu (Roboto), TV mesafeli okuma için taban boyutlar büyütülmüş.

## Yeni Özellikler

**Clip'ler:** Kanal profilinde sekme, `/api/v2/channels/{channel}/clips` ile liste, Media3 ile oynatım. Gizli endpoint olduğundan hata toleranslı — veri gelmezse sekme sessizce gizlenir.

**Canlı chat overlay:** Canlı oynatıcıda sağda kayan salt-okunur mesaj listesi, uzaktan kumanda tuşuyla aç/kapat. WebSocket bağlantısı sadece oynatıcı ekranı açıkken kurulur/kapanır (pil/bant genişliği tasarrufu). Bağlantı koparsa sessizce yeniden dener. Mesajlarda kanal emote'ları (`emotes/{channel}`) metin yerine görsel olarak render edilir (Coil ile küçük boyutta yüklenir); global emote'lar da desteklenir.

**Canlı izleyici sayacı:** Canlı oynatıcıda izleyici sayısı periyodik polling ile (ör. 30sn) güncellenir — ayrı bir websocket açmaya gerek yok, mevcut `current-viewers`/`livestream` endpoint'i yeterli.

**VOD progresif seek:** Tek tık = 10sn, art arda tıklamalarda adım büyür (10→30→60→120sn), 1.5sn duraklamada sayaç sıfırlanır.

## Kapsam Dışı (gelecek fikri)

- **VOD içi kategori zaman damgası (chapter markers):** Kick API'sinde bu veri doğrulanmış şekilde yok (ne resmi ne gizli endpoint'lerde). İleride 3. parti/community bir kaynak bulunursa değerlendirilebilir.
- **Kick hesabıyla gerçek OAuth login / resmi takip listesi:** Kapsam dışı — favoriler yerel kalıyor.
- **Aktif anket (poll) göstergesi:** `api/v2/channels/{channel}/polls` doğrulandı, kullanıcı tercihiyle kapsam dışı bırakıldı.
- **Top Gifters/leaderboard:** `api/v2/channels/{channel}/leaderboards` doğrulandı, kullanıcı tercihiyle kapsam dışı bırakıldı.
- **Push bildirimleri (yeni yayın başladı vb.):** Resmi API webhook destekliyor ama sunucu tarafı gerektiriyor (Kick sizin backend'inize POST atar) — tek başına native istemci ile yapılamaz, kapsam dışı.

## Veri Akışı ve Hata Yönetimi

Repository → ViewModel (`StateFlow<Loading/Success/Error>`) → Compose ekranı `collectAsState` ile dinler.

- Ağ hatası → yeniden dene butonu + kısa mesaj (mevcut Flutter'daki sessiz `catch(e){}` davranışı kaldırılıyor)
- Görsel yüklenemezse → placeholder
- Boş sonuç (favori/arama/clip yok) → boş durum mesajı + yönlendirme aksiyonu
