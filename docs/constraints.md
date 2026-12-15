# Kısıtlar

Bu dosyadaki her madde bağlayıcıdır. Not değil, kuraldır.

- **Sadece Android TV.** Telefon/tablet layout'u, dokunmatiğe özel UI yok. Landscape, Leanback launcher.
- **Focus'ta scale animasyonu yok.** Focus göstergesi 2dp `#53FC18` kenarlık + hafif `drawBehind` glow, ~110ms alpha. tv-material bileşenleri focus'ta varsayılan olarak büyür — her `Surface`/`Button` üzerinde `scale`, `focusedScale` vb. `1f`'e sabitlenir. Düşük RAM'li TV kutuları için performans kısıtı.
- **Her ekranın bir D-pad focus başlangıç noktası olmalı.** Hiçbir şey focus'lu değilken compose olan ekran kumandayı öldürür. Özellikle hata durumu temizlenip retry butonu composition'dan çıktığında dikkat.
- **Fail-soft, iki kademe.** Birincil içerik (featured feed, kategori listesi) repository'de throw eder ki Paging/ViewModel `UiState.Error` + retry gösterebilsin. Opsiyonel içerik (clip sekmesi, tekil kanal sorgusu) catch eder, log'lar, `null` döner — özellik kendini gizler. Sessiz `catch {}` her iki durumda da yasak.
- **Credential yok, gömülü anahtar da yok.** Kick OAuth API'si (`/public/v2/*`) kapsam dışı. Her şey belgelenmemiş web endpoint'lerinden (`/api/v1,v2/*`, `/stream/*`) geliyor. Git'e token/anahtar girmez, **APK'ya da girmez** — istisna yok. GitHub Release okuma token'ı artık uygulamada değil, Worker secret'ında durur (bkz. `0011`); senkron alan sırrı cihazda üretilir ve cihazdan çıkmaz (bkz. `0010`). İstemciye anon key gömdüren her BaaS (Firebase, Supabase, Upstash) bu kuralla elenir.
- **Renk token'ları sabit.** `KickColors` dışında hard-coded renk yazma. Zemin `#0B0E0F`, yüzey `#14171A`, yükseltilmiş `#1E2225`, vurgu `#53FC18`, vurgu-metin `#0B0E0F`, metin `#F5F5F5` / `#9BA1A6`, canlı `#FF3B30`.
- **Windows'ta build PowerShell ile.** Git Bash `gradlew`'da cygpath hatası veriyor. `.\gradlew.bat assembleDebug testDebugUnitTest`.
- **Kategori bazlı canlı yayın ucu yok.** Kategori detayı, `featured-livestreams`
  feed'ini `categories[].slug` ile filtreleyerek kuruluyor. Denenip elenenler
  (2026-08-14 ölçümü): `featured-livestreams?subcategory=` filtreyi sessizce yok
  sayıyor; `/stream/livestreams?subcategory=` filtreliyor ama yalnızca 0 izleyicili
  boş kanallardan oluşan başka bir havuz veriyor (üç kaynakla çapraz doğrulandı);
  `sort=viewers` boş liste, `order=viewers`/`sort_by=viewers` yok sayılıyor;
  `/api/v1/subcategories/{slug}` 403, `/api/v2/categories/{slug}` 404. Bunları
  tekrar deneme. Kabul edilen sınır: kategori detayı yalnızca featured havuzuna
  giren yayıncıları gösterir, o kategorinin tamamını değil.
- **Spec'teki endpoint envanteri kısmen yanlış.** Bazı belgelenmiş yollar 404 veriyor veya auth istiyor; çalışanlar canlı API'yi yoklayarak bulundu. Bir yolu spec'ten alıp güvenmeden önce koddaki mevcut kullanıma bak.
- **Spekülatif soyutlama yok.** Feature flag, bu fazın kapsamında olmayan ekran/endpoint için hazırlık kodu yazma.
- **Izgara ekranlarında odak `rememberGridFocus` ile kurulur.** Doğrudan
  `FocusRequester`'ı ilk karta bağlayıp her kompozisyonda `requestFocus`
  çağırma: ekrana dönüşte kullanıcıyı listenin başına atar, kaydırma konumu
  geri yüklendiyse hedef kart kompoze olmadığı için istek sessizce düşer ve
  hiçbir şey odaklı kalmaz. `core/ui/GridFocus.kt` konumu hatırlıyor ve ilk
  karta düşüyor.
- **Rail içeriğin üstüne çizilir, yanına değil.** İçerik alanının genişliği
  rail'in açık/kapalı olmasına göre değişmemeli: genişlik değişimi
  `GridCells.Adaptive` sütun sayısını düşürüyor, tüm kartları yeniden
  ölçtürüyor ve thumbnail'ları yeni boyutta yeniden indirtiyor. Yerleşim her
  zaman `NavRailCollapsedWidth` kadar yer ayırır.
- **Kick uçlarına OkHttp `Cache` verilmez.** Feed `max-age=60` gönderiyor ama
  repository aynı pencereyi zaten bellekte tutuyor; disk cache'i yenilemeyi
  bozar (bkz. `docs/decisions/0008-gorsel-disk-cache-ve-http-cache-olcumu.md`).
- **`api/v1/channels/{channel}/livestream` kullanılamaz.** Bu uygulamaya her
  kanal için `401` dönüyor — canlı, çevrimdışı ve var olmayan slug dahil
  (ölçüm 2026-08-19, üç kanalla). Uç `KickWebApi`'de tanımlıydı ama hiç
  çağrılmamıştı; favorileri ve izleyici sayacını oraya taşımak favori
  listesini komple hataya çevirdi (#54). Canlı durum tek çalışan yerden,
  `api/v1/channels/{slug}` payload'ından okunur. Uçları tanımlı diye doğru
  sayma; canlı API'de doğrulanmamış bir uca geçme.
- **Accent'in anlam taşıdığı yerde odak accent'le gösterilmez.** Oynatıcı
  overlay'inde yeşil zaten canlı rozeti, kategori ve "açık olan seçenek"
  demek; oraya bir de odak eklenince hangi öğenin odaklı olduğu okunmuyordu.
  Kural: **odak = dolu beyaz zemin + koyu içerik**, accent yalnızca "açık"
  anlamına gelir. Izgara kartlarında accent kenarlık kalır (orada accent
  başka bir şey demiyor).
- **Senkron ve güncelleme sunucusunun adresi ayarlardan değiştirilebilir.**
  İkisi ayrı ayar. Sabit bir URL'e gömülü kalmak, servis kapandığı gün kurulu
  APK'ları hem senkronsuz hem güncellenemez bırakır — ölü token vakasının
  aynısı (bkz. `0011`). Bu bir kolaylık değil, kararın önkoşulu.
- **Senkron opsiyonel içerik, ikinci kademe fail-soft.** Hata yakalanır,
  loglanır, yerelde devam edilir. Senkron yüzünden hiçbir ekran `UiState.Error`
  göstermez; favori listesini komple hataya çeviren #54 tam olarak buydu.
- **Host/raid için REST'te veri yok (ölçüm 2026-08-21).** Bir yayıncının şu
  anda kimi host ettiğini söyleyen bir alan bulunamadı: `api/v1/channels/{slug}`
  ve `api/v2/channels/{slug}` payload'larında yalnızca `can_host` var, o da
  "bu kanal host edebilir" yetkisi, "şu an host ediyor" değil.
  `api/v1,v2/channels/{slug}/host` 404. Geriye tek ihtimal Pusher olayı
  kalıyor; `chatrooms.{id}.v2`, `chatrooms.{id}`, `channel.{id}`,
  `channel_{id}` ve `predictions-channel-{id}` kanallarının **beşi de auth'suz
  abone kabul ediyor** (ölçüldü), yani olay yayınlanıyorsa yakalanabilir —
  ama gerçek bir host anı yakalanmadan olayın adı ve şekli bilinmiyor.
  Doğrulanmadan host özelliği yazma.
- **VOD kaynağı `api/v1/video/{uuid}`'den gelmez (ölçüm 2026-12-14/15).** O uç
  her uuid için 404 veriyor; `kick.com/api/v2/channels/{slug}/videos` listesi de
  eski kayıtlar için oynatılamayan uuid'ler taşıyor (19'un 16'sı 404). Çalışan
  yol web oynatıcının yolu: oynatma
  `POST web.kick.com/api/v1/stream/{uuid}/playback` (yanıttaki
  `playback_url.vod` HLS master, `video_session.video_title` başlık), liste
  `GET web.kick.com/api/v1/channels/{channel_id}/videos` (slug 400 veriyor,
  sayısal id gerekir). Master adresi kısa ömürlü token taşır: oynatmadan hemen
  önce alınır, saklanmaz; 403 gelirse bir kez yeniden alınır. `vod` boşsa kayıt
  abonelere özeldir. Thumbnail ya da IVS parçalarından segment yolu tahmin
  edilmez: abonelik kontrolünü atlatır. İstek gövdesi `non_personalised_ads`
  dahil sabit; uygulamanın `Json`'u varsayılan alanları yazmadığı için alanlar
  varsayılana bırakılmaz.
