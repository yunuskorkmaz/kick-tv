# 0002 — Resmi OAuth API kapsam dışı, sadece belgelenmemiş web endpoint'leri

Status: Accepted
Date: 2026-08-12

## Bağlam

Kick'in iki veri yolu var: resmi OAuth API (`/public/v2/*`, developer app
kaydı + credential yönetimi gerektirir) ve sitenin kendi kullandığı
belgelenmemiş web endpoint'leri (`/api/v1,v2/*`, `/stream/*`, auth yok).

## Karar

Sadece belgelenmemiş web endpoint'leri kullanılıyor. Uygulamada hiçbir yerde
credential, token veya Kick hesabı girişi yok. Favoriler yerel DataStore'da
kalıyor — Kick'in takip listesiyle senkronize edilmiyor.

## Gerekçe

Developer app kaydı ve credential yönetimi istenmedi. Bunun bedeli: Kick bu
yolları habersiz değiştirebilir, dolayısıyla **tüm** veri kaynağı kırılgan.
Bu risk, repository katmanındaki iki kademeli fail-soft kuralıyla
karşılanıyor (bkz. `docs/constraints.md`).

Elenen alternatifler:
- `sarperavci/kick-unofficial-api` — kendi Cloudflare-bypass proxy sunucusunu
  gerektiriyor, istemciden doğrudan kullanılamaz.
- Resmi webhook event'leri (`livestream.status.updated` vb.) — Kick sizin
  backend'inize POST atıyor, tek başına native istemci dinleyemez.
