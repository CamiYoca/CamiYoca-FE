# CamiYoca

Permainan kejar-kejaran berbasis GPS untuk 2–6 pemain. Setiap pemain masuk dengan akun Firebase di perangkat masing-masing. [Backend CamiYoca](https://github.com/CamiYoca/CamiYoca-BE) mengatur lobi, peran, zona, voting, hasil ronde, dan statistik.

## Menjalankan

1. Pasang konfigurasi Android proyek Firebase camiyoca di `app/google-services.json` dan isi `MAPS_API_KEY=...` di `local.properties` (untuk Google Maps SDK for Android) sebelum membuka proyek di Android Studio. Kedua berkas ini diabaikan Git. Tunggu Gradle sync selesai.
2. Pilih emulator atau HP dengan Android 11 (API 30) ke atas, lalu tekan **Run**.

Lewat terminal:

| Perintah | Kegunaan |
| --- | --- |
| `.\gradlew assembleDebug` | Membuat APK di `app/build/outputs/apk/debug` |
| `.\gradlew testDebugUnitTest` | Uji aturan main |
| `.\gradlew connectedDebugAndroidTest` | Uji semua layout di emulator atau HP |

`compileSdk` dan `targetSdk` 37, `minSdk` 30, Java 11, Android Gradle Plugin 9.4.1.

## Build dan rilis Android

[Workflow Android APK](.github/workflows/android.yml) memakai JDK 25 untuk Gradle, menjalankan unit test, lalu membuat dan memeriksa APK bertanda tangan. Paket Android memakai ID `com.camiyoca.app`.

- **Uji tanpa rilis** lewat **Actions → Android APK → Run workflow** di `main`. Unduh APK dan `SHA256SUMS.txt` dari Artifacts. Build ini memakai `versionCode` 1 dan nama `ci-<nomor run>`.
- **Rilis** dengan menulis catatan perubahan untuk pemain di `releases/vX.Y.Z.md`, lalu mengirim tag yang cocok dari commit yang sudah diuji. Gunakan judul CamiYoca diikuti versi. Jelaskan kebutuhan perangkat, cara bermain, dan batasan yang relevan. Contoh perintah pertama `git tag v1.0.0` lalu `git push origin v1.0.0`. Workflow mengunggah APK beserta checksum ke Artifacts selama 30 hari dan ke GitHub Releases. Push biasa ke branch tidak membuat rilis.
- Gunakan tag yang terus meningkat dalam format `vX.Y.Z` tanpa nol di depan. Batas X adalah 2099, Y dan Z masing-masing 999. Nomor versi Android dihitung dengan `X × 1000000 + Y × 1000 + Z + 1`. Contoh `v1.0.0` menghasilkan `versionName` 1.0.0 dan `versionCode` 1000001.

### Penandatanganan dan Firebase

Repository Secrets di **Settings → Secrets and variables → Actions** menyimpan `ANDROID_KEYSTORE_BASE64` (PKCS12 alias `camiyoca`), `ANDROID_KEYSTORE_PASSWORD` (sandi yang sama untuk penyimpanan dan kunci), `GOOGLE_SERVICES_JSON_BASE64`, dan `MAPS_API_KEY` (kunci Google Maps SDK for Android terbatas ke paket `com.camiyoca.app` dan SHA-1 aplikasi). Pertahankan kunci penandatanganan ini agar pemasangan versi baru bisa memperbarui versi sebelumnya. APK debug lokal memakai kunci berbeda sehingga instalasi di perangkat yang sama bisa perlu mencopot aplikasi lama dan menghapus data lokalnya.

Untuk [Firebase Authentication](https://firebase.google.com/docs/auth/android/google-signin), daftarkan paket Android beserta sidik jari sertifikat di bawah. Aktifkan penyedia **Google** dan **Email/Password**, lalu unduh konfigurasi Android terbaru yang memuat klien OAuth web. Gunakan `app/google-services.json` secara lokal dan isi `GOOGLE_SERVICES_JSON_BASE64` di GitHub dengan Base64 dari berkas yang sama. Jangan masukkan kredensial akun layanan backend ke aplikasi.

Gradle menolak konfigurasi yang tidak sesuai dengan proyek, paket, klien OAuth web, atau sertifikat rilis. Pemilih akun memakai Android Credential Manager. Firebase menangani pendaftaran, login, dan tautan pemulihan sandi. Setelah masuk atau saat aplikasi dimulai ulang, aplikasi mengirim token ID Firebase melalui HTTPS ke `POST https://camiyoca-be.yanzz.dev/api/v1/auth/firebase`. Server harus memakai ID proyek Firebase yang sama. Profil harus berhasil dimuat sebelum pemain bisa masuk. Perubahan nama disimpan melalui `PATCH /api/v1/me`. Statistik pada profil berasal dari server.

| Sertifikat | SHA-1 | SHA-256 |
| --- | --- | --- |
| Rilis GitHub | `D0:C5:F1:91:F5:C1:42:FD:40:D5:CE:18:CA:B4:F3:E9:C0:91:FC:54` | `01:F2:65:A4:C8:F9:8E:18:1C:76:E6:16:BD:D2:AA:46:C9:58:69:66:AF:FE:10:95:78:25:64:C7:79:89:9F:7A` |
| Debug lokal Andrian | `46:B4:65:5F:0A:EF:AD:17:B0:19:B1:53:C0:FA:02:54:90:EB:6F:43` | `DA:1A:29:71:1C:40:EE:2A:82:06:18:88:01:B0:F1:90:C1:B3:AB:F1:79:91:AF:06:65:41:7C:44:DB:E6:71:EC` |

Pengembang lain bisa melihat sidik jari debug masing-masing dengan `.\gradlew.bat :app:signingReport`.

## Bermain bersama

1. Masuk dengan Google atau email dan kata sandi. Izinkan lokasi presisi saat akan bermain.
2. Host memilih mode dan radius di tempat terbuka. Posisi host saat membuka lobi menjadi pusat zona.
3. Teman memasukkan kode empat huruf atau memindai QR dari host. Pemindai memerlukan layanan Google Play. Pemain yang sudah siap mengetuk **Saya siap**.
4. Host memulai ronde setelah semua siap. Impostor memerlukan enam pemain. Untuk mode lain, dua orang sudah cukup.
5. Biarkan layar permainan terbuka. Saat ronde berlangsung, aplikasi mengirim lokasi ke server untuk menghitung jarak, zona, dan interaksi. Setelah 30 detik tanpa pembaruan, pemain dapat dianggap keluar. Jarak pendek dipengaruhi akurasi GPS perangkat.
6. Pilih **Main lagi** dari hasil ronde untuk masuk ke lobi berikutnya.

## Integrasi Android

- **account** menangani Firebase Authentication dan cache profil yang sudah diverifikasi lewat REST API.
- **room** menampilkan beranda, pengaturan, dan pemindai QR. **live** terhubung secara real-time melalui WebSocket (`Socket.IO` ke `wss://camiyoca-be.yanzz.dev/socket.io`) dengan pemulihan sesi (`room:current` / `room:get`), pengiriman lokasi GPS, serta push instan untuk lobi, radar, tag, misi, voting, hasil ronde, dan **Main lagi**.
- **mission** berisi sepuluh permainan singkat. **game** dan **ui** berisi pilihan permainan, pemetaan avatar, dan komponen tampilan.

## Pemeriksaan sebelum distribusi luas

Uji dua perangkat fisik dengan akun berbeda, termasuk masuk Google, pindai QR, perubahan akurasi GPS, kehilangan jaringan, pemulihan sesi, dan hasil yang konsisten. Untuk Impostor, uji enam pemain termasuk misi dan voting. Lobi dan posisi disimpan dalam memori server sehingga restart layanan mengakhiri sesi aktif.
