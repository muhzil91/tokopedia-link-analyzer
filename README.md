# Tokopedia Link Analyzer

APK Android Kotlin untuk menerima URL melalui Share Intent dan mengekstrak:
- `enter_from` dari JSON di `ec_search_share_params`
- `traffic_source` dari JSON di `trackParams`
- `ug_btm` dari query URL

## Build dari HP lewat GitHub Actions
1. Buat repository baru bernama `tokopedia-link-analyzer`.
2. Upload seluruh isi folder proyek ini ke root repository, termasuk folder `.github`.
3. Pastikan branch utama bernama `main`.
4. Buka tab Actions, izinkan workflow bila diminta.
5. Jalankan workflow **Build Tokopedia Link Analyzer APK**.
6. Setelah selesai, unduh artifact `Tokopedia-Link-Analyzer-debug`.
7. Ekstrak ZIP artifact dan instal `app-debug.apk`.

## Batasan
Resolver mengikuti redirect HTTP standar dan memeriksa URL perantara serta URL tertanam pada query. Sebagian tautan mungkin membutuhkan JavaScript, cookies, login, atau mekanisme aplikasi; tautan seperti itu dapat gagal. Canvas preview tidak dapat menguji Android Share Intent. Uji fitur Share setelah APK terpasang.
