# HentaiTurk – Tachiyomi/Mihon/Tachimanga uzantısı

## Ne yapar
- Popüler / Son güncellenenler: `/galeriler` listesini **tüm sayfalarıyla** gezer (sayfa sınırı yok).
- Arama: `/search?q=...` (tüm sonuç sayfaları).
- Kategori filtresi: `/kategoriler/<slug>` (tüm sayfalar).
- Detay: başlık, kapak, açıklama, etiketler.
- Okuma: okuyucu sayfasındaki `images` dizisinin tamamı (webp/jpg/png/avif...).

## Derleme (bilgisayarsız yol)
1. Bu klasörü bir GitHub deposuna yükle.
2. Actions sekmesi → "APK derle" → Run workflow.
3. Bitince "HentaiTurk-apk" çıktısındaki APK'yı indir.

## Not
Siteye erişilemediği için seçiciler esnek yazıldı, gerçek HTML ile doğrulanmadı.
Değişirse `HentaiTurk.kt` içindeki seçiciler güncellenmeli.
