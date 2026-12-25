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
