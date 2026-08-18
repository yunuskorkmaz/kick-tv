# Test yazarken bilinmesi gerekenler

ViewModel testlerinin ortak kalıbı: MockK + Turbine + `UnconfinedTestDispatcher`,
`Dispatchers.setMain` / `resetMain` ile. Örnek: `FavoritesViewModelTest`.

Aşağıdaki ikisi, testi ilk yazarken yanlış varsayıma götürüp yeşil suite'i
kırmış durumlar. İkisinde de hatalı olan test, üretim kodu değil.

## Ara `Loading` emisyonu iddia edilemez

`UiState` bir `MutableStateFlow` üzerinden yayınlanıyor. `UnconfinedTestDispatcher`
altında `load()` gövdesi baştan sona senkron koşuyor: `_state.value = Loading` ile
`_state.value = Success(...)` aynı anda oluyor, `StateFlow` konfleyip yalnızca
sonuncuyu tutuyor. Abone `Loading`'i hiç görmüyor.

Yani `load()` çağrıldıktan sonra `Loading → Success` sırası test edilemez.
Ölçülebilir olan: son durum ne, ve ikinci bir `load()` eskisini yerinde bırakıyor mu.

`load()` çağrılmadan önceki başlangıç `Loading`'i normal şekilde gözlenir —
o zaten `StateFlow`'un o anki değeri.

Geçerli: `VodPlayerViewModel`, `ClipPlayerViewModel` ve aynı yapıdaki her ViewModel.

## `asSnapshot()` boş `PagingData` üzerinde asılıyor

`androidx.paging.testing.asSnapshot()` toplama bitti diyebilmek için load state
bekliyor. `PagingData.empty()` hiç load state üretmediği için `asSnapshot()`
sonsuza kadar bekliyor; test 60 saniyede `UncompletedCoroutinesError` ile düşüyor.

Bu durum `CategoryDetailViewModel`'de gerçek: `load()` çağrılmadan önce slug `null`
olduğu için akış `flowOf(PagingData.empty())` veriyor. Orada emisyonu `first()` ile
al, `asSnapshot()` ile değil.

`asSnapshot()`, repository'nin gerçekten sayfa döndürdüğü durumlarda doğru araç —
`scrollTo(index)` ile append davranışı da böyle test ediliyor.

## Paging source'larda test edilmesi gereken davranış

Kick'in feed'leri istekler arasında yeniden sıralanıyor, dolayısıyla aynı slug iki
sayfada gelebiliyor ve tekrarlanan item key `LazyVerticalGrid`'i doğrudan çökertiyor.
Her paging source bunu `seenSlugs` ile eliyor. Elemenin yan etkisi: sayfa tamamen
tekrardan ibaretse boş kalıyor, boş sayfa da Paging'e bir sonraki append'i
tetikleyecek hiçbir şey vermiyor — grid sessizce büyümeyi bırakıyor. Bu yüzden
source taze içerik bulana kadar ilerliyor, `MAX_PAGES_PER_LOAD` ile sınırlı.

Test edilmesi gerekenler: dedupe, all-duplicate sayfayı atlama, feed sonunda
döngüye girmeme, sayfa üst sınırı, ve repository throw ettiğinde `LoadResult.Error`.
Örnek: `LiveChannelsPagingSourceTest`, `CategoriesPagingSourceTest`.

Boş kategori ile hata farklı şeyler: kimsenin yayında olmadığı kategori normal bir
durum, boş grid gösterilir — retry butonu değil.
