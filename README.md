# CamiYoca

Aplikasi Android native (Java) untuk game kejar-kejaran CamiYoca. Tampilan, aturan, dan alurnya mengikuti folder referensi CamiYoca: `Context.pdf`, `CamiYoca.pdf`, `Alur main.md`, dan prototipe `index.html`.

## Menjalankan

1. Buka folder ini di Android Studio, tunggu Gradle sync selesai.
2. Pilih emulator atau HP dengan Android 11 (API 30) ke atas, lalu tekan **Run**.

Lewat terminal:

| Perintah | Kegunaan |
| --- | --- |
| `.\gradlew assembleDebug` | Membuat APK di `app/build/outputs/apk/debug` |
| `.\gradlew testDebugUnitTest` | Uji aturan main |
| `.\gradlew connectedDebugAndroidTest` | Uji semua layout di emulator atau HP |

`compileSdk` dan `targetSdk` 37, `minSdk` 30, Java 11, Android Gradle Plugin 9.4.1.

## Build dan rilis Android

[Workflow Android APK](.github/workflows/android.yml) memakai JDK 17 untuk Gradle, menjalankan unit test, lalu membuat dan memeriksa APK bertanda tangan. Paket Android memakai ID `com.camiyoca.app`.

- **Uji tanpa rilis** lewat **Actions → Android APK → Run workflow** di `main`. Unduh APK dan `SHA256SUMS.txt` dari Artifacts. Build ini memakai `versionCode` 1 dan nama `ci-<nomor run>`.
- **Rilis** dengan mengirim tag baru dari commit yang sudah diuji. Contoh perintah pertama `git tag v1.0.0` lalu `git push origin v1.0.0`. Workflow mengunggah APK beserta checksum ke Artifacts selama 30 hari dan ke GitHub Releases. Push biasa ke branch tidak membuat rilis.
- Gunakan tag yang terus meningkat dalam format `vX.Y.Z` tanpa nol di depan. Batas X adalah 2099, Y dan Z masing-masing 999. Nomor versi Android dihitung dengan `X × 1000000 + Y × 1000 + Z + 1`. Contoh `v1.0.0` menghasilkan `versionName` 1.0.0 dan `versionCode` 1000001.

### Penandatanganan dan Firebase

Repository Secrets di **Settings → Secrets and variables → Actions** menyimpan `ANDROID_KEYSTORE_BASE64` (PKCS12 alias `camiyoca`) dan `ANDROID_KEYSTORE_PASSWORD` (sandi yang sama untuk penyimpanan dan kunci). Pertahankan kunci ini agar pemasangan versi baru bisa memperbarui versi sebelumnya. APK debug lokal memakai kunci berbeda sehingga instalasi di perangkat yang sama bisa perlu mencopot aplikasi lama dan menghapus data lokalnya.

Untuk Firebase, daftarkan paket Android beserta sidik jari sertifikat di bawah. Setelah penyedia Google diaktifkan, unduh konfigurasi Android terbaru. Gunakan `app/google-services.json` secara lokal dan isi `GOOGLE_SERVICES_JSON_BASE64` di GitHub dengan Base64 dari berkas yang sama. Gradle menjalankan plugin Google Services hanya jika berkas ada. Konfigurasi ini sendiri belum menghubungkan simulasi akun ke Firebase. Jangan masukkan kredensial akun layanan backend ke aplikasi.

| Sertifikat | SHA-1 | SHA-256 |
| --- | --- | --- |
| Rilis GitHub | `D0:C5:F1:91:F5:C1:42:FD:40:D5:CE:18:CA:B4:F3:E9:C0:91:FC:54` | `01:F2:65:A4:C8:F9:8E:18:1C:76:E6:16:BD:D2:AA:46:C9:58:69:66:AF:FE:10:95:78:25:64:C7:79:89:9F:7A` |
| Debug lokal Andrian | `46:B4:65:5F:0A:EF:AD:17:B0:19:B1:53:C0:FA:02:54:90:EB:6F:43` | `DA:1A:29:71:1C:40:EE:2A:82:06:18:88:01:B0:F1:90:C1:B3:AB:F1:79:91:AF:06:65:41:7C:44:DB:E6:71:EC` |

Pengembang lain bisa melihat sidik jari debug masing-masing dengan `.\gradlew.bat :app:signingReport`.

## Mencoba

- Saat pertama dibuka, aplikasi membuat dua akun contoh. Data masuknya ada di `res/values/strings_app.xml` pada bagian "Akun contoh". Kamu juga bisa membuat akun baru.
- Kode room `KITA` bisa dimasuki. Kode `IKAN` menampilkan pesan room penuh. Kode lain tidak ditemukan.
- Host memulai ronde pertama sebagai Hunter, lalu perannya bergantian tiap **Main lagi**.
- Sepuluh misi bisa dicoba sendiri lewat Buat room → Impostor → Latihan misi.

## Struktur kode

| Paket | Isi |
| --- | --- |
| `account` | Masuk, daftar, pemulihan sandi, sesi, dan database SQLite |
| `room` | Beranda, profil, pilihan mode, aturan, zona, dan lobi |
| `match` | Ronde kejar-kejaran: urutan layar, zona yang mengecil, Radar, dan hasil |
| `impostor` | Peran, misi Kru, Arwah, rapat, dan voting |
| `mission` | Sepuluh misi |
| `game` | Aturan tanpa tampilan: mode, zona, Radar, kursi pemain, kode room |
| `ui` | Dasar layar: skala desain 390 × 844, transisi, animasi, dan sheet |

Ada empat activity: `AccountActivity`, `RoomActivity`, `MatchActivity`, dan `ImpostorActivity`. Tiap activity memegang beberapa layar dari `ui/Screen.java`. Satu layar sama dengan satu berkas `res/layout/screen_*.xml`.

Atribut di layout:

- `layout_x` dan `layout_y` adalah posisi pada kanvas desain 390 × 844.
- `bindText` dan `bindVisible` diisi oleh `RoomData`.
- `person` memasang avatar pemain sesuai kursinya di room.
- `showWhen` dipakai kartu voting untuk menandai pilihan.

## Yang sungguhan dan yang masih simulasi

| Sudah berfungsi | Masih simulasi |
| --- | --- |
| Akun lokal di SQLite dengan sandi yang di-hash | Login Google hanya menampilkan dua akun contoh |
| Ubah nama, sesi masuk, dan statistik per akun | Tautan pemulihan sandi tidak dikirim lewat email |
| Titik GPS dan Bluetooth di beranda mengikuti keadaan perangkat | Lokasi pemain, jarak tag, dan pergerakan di peta |
| Waktu ronde, waktu kabur 60 detik, Radar 5 detik dengan jeda 30 detik | Lima pemain lain mengikuti skenario, belum ada server |
| Zona: titik tengah, radius, dan penyusutan | Peta berupa ilustrasi Taman Mentari |
| Pembagian peran dan misi acak, sepuluh misi, voting | Suara pemain lain sudah ditentukan |
| Layar koneksi terputus saat jaringan perangkat hilang | Pindai QR langsung masuk ke room contoh |

Karena lokasi masih simulasi, aplikasi tidak meminta izin lokasi, kamera, atau Bluetooth.

## Catatan

- Ukuran teks memakai `dp`, jadi tidak ikut membesar saat ukuran font HP diubah. Tata letaknya berupa kanvas tetap yang diskalakan ke lebar layar.
- Aplikasi dirancang untuk HP dalam posisi tegak.
