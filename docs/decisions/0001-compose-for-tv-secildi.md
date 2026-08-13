# 0001 — UI için Compose for TV, klasik View/Leanback değil

Status: Accepted
Date: 2026-08-12

## Bağlam

Hedef cihazlar düşük RAM'li Android TV kutuları. Klasik View tabanlı Leanback
(`androidx.leanback`) bu sınıf donanımda daha az bellek tüketiyor ve olgun bir
focus modeli sunuyor. Compose for TV (`androidx.tv:tv-material`,
`tv-foundation`) daha yeni ve runtime maliyeti daha yüksek.

## Karar

UI Jetpack Compose for TV ile yazılıyor. `minSdk 23` (tv-material/tv-foundation
API 23 istiyor).

## Gerekçe

Geliştirme hızı ve tek bir declarative UI modeli, Leanback'in bellek
avantajına tercih edildi. Bu bilinçli bir takas — **tartışmadan geri
dönülmez.** Performans kaybı, focus'ta scale animasyonunu tamamen yasaklayarak
ve Coil bellek cache'ini %10'a sınırlayarak telafi ediliyor
(bkz. `docs/constraints.md`).
