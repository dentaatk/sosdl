# SOSDL

Aplikasi Android downloader video/audio berbasis yt-dlp (library
[youtubedl-android](https://github.com/yausername/youtubedl-android) 0.18.1,
termasuk ffmpeg dan aria2c).

Fitur:
- Tempel link (YouTube, TikTok, Instagram, Facebook, dll) atau terima dari menu Share
- Pilihan kualitas: video terbaik, 1080p, 720p, 480p, audio MP3, audio M4A
- Progress download (persen, kecepatan, sisa waktu) dan tombol batal
- Hasil tersimpan di folder `Download/SOSDL`
- Update yt-dlp dari dalam aplikasi
- UI Bahasa Indonesia, tema gelap

Batasan: video yang butuh login/cookies tidak bisa diunduh. Gunakan hanya
untuk konten yang berhak kamu unduh.

Build APK: GitHub Actions (`.github/workflows/build-apk.yml`). Release APK
ditandatangani keystore persisten terenkripsi di `ci/keystore.enc.b64`;
password-nya ada di GitHub secrets (`KEYSTORE_PASSWORD`, `KEY_ALIAS`,
`KEY_PASSWORD`).
