<p align="center"><img src="play/graphics/icon-512.png" width="112" alt="Ikon Awqat"></p>

<h1 align="center">Awqat</h1>

<p align="center">
Aplikasi waktu sholat untuk Android 10 ke atas, dengan gaya Material 3 Expressive.<br>
Tanpa iklan, akun, atau server.
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.ar.md">العربية</a> · <a href="https://nashrulmalik.github.io/awqat/privacy/">Kebijakan privasi</a></p>

<p align="center">
<img src="play/graphics/screenshots/id/2-today.png" width="24%" alt="Layar Hari ini: waktu sholat dan hitung mundur">
<img src="play/graphics/screenshots/id/1-year.png" width="24%" alt="Layar Setahun: grafik pergeseran waktu Dzuhur dengan pin pukul 12.00">
<img src="play/graphics/screenshots/id/4-qibla.png" width="24%" alt="Layar Kiblat: kompas ke arah Ka'bah">
<img src="play/graphics/screenshots/id/5-settings.png" width="24%" alt="Layar Setelan: senyap otomatis, lokasi, dan metode perhitungan">
</p>

<p align="center"><img src="play/graphics/readme-widget.png" width="60%" alt="Widget 4×1 dengan lima waktu sholat dan bar hitung mundur"></p>

> **Status:** sedang dalam pengujian tertutup di Google Play. Cocokkan waktunya dengan jadwal resmi atau masjid setempat.

## Fitur

- **Hari ini**: lima waktu sholat, hitung mundur, dan tanggal Hijriah. Selama Subuh, hitung mundurnya sampai terbit. Selama Ramadan ada juga imsak.
- **Setahun**: grafik pergeseran waktu sholat selama satu tahun. Sematkan satu jam (misalnya Dzuhur pukul 12.00)
  dan lihat apakah jam itu selalu masuk waktu.
  Di kota dengan daylight saving, tiap musim jam punya pin sendiri.
- **Notifikasi** saat masuk waktu sholat, bisa dipilih per sholat. Kalimatnya berganti-ganti dan bisa menyebut nama panggilan Anda.
- **Alarm** yang mengikuti waktu sholat, imsak, terbit, Dhuha, pertengahan malam, atau sepertiga malam terakhir, misalnya 30 menit sebelum Subuh, dengan hari dan suara pilihan. Bisa dilewati sekali saja sebelum berbunyi.
- **Kiblat**: kompas ke arah Ka'bah dari lokasi yang dipilih, terhadap utara sejati.
- **Widget 4×1**: lokasi dan tanggal, kotak lima waktu, dan bar hitung mundur yang menyusut sampai sholat berikutnya. Terbit dan Dhuha bisa ditambahkan dari setelan.
- **Widget hitung mundur**: kapsul berisi satu waktu sholat berikutnya, lokasi, dan tanggal, di samping lingkaran yang menyusut selama satu jam terakhir.
- **Widget jalur matahari** (4×3): matahari bergerak di lengkungan dari Subuh sampai Isya, di atas lima waktu sholat.
- **Widget hitung mundur besar** (4×2): lingkaran besar yang menyusut selama satu jam terakhir, di samping daftar ringkas lima waktu.
- **Widget kartu waktu sholat** (4×1): lima waktu, lokasi, tanggal, dan hitung mundur dalam satu kotak, dengan lingkaran menit selama satu jam terakhir. Tetap terbaca di wallpaper apa pun.
- **Edit tiap widget**: tahan widgetnya, lalu ketuk ikon pensil, untuk memilih latar (bisa juga mengikuti warna aplikasi, yang berganti tiap waktu sholat), tema terang atau gelap, garis tepi, waktu tambahan, serta tampil tidaknya lokasi, tanggal, dan hitung mundur.
- **Tablet dan foldable**: menu di samping, dan dua kolom kalau layarnya cukup lebar.
- **Latar langit**: langit dengan siluet masjid yang berubah dari fajar sampai malam, dan warna seluruh aplikasi ikut berganti. Bisa dimatikan dari setelan.
- **Senyap otomatis** saat masuk waktu, atau pada jam yang disematkan, lalu suara dikembalikan.
- **21 bahasa**, termasuk tata letak kanan ke kiri.

## Membangun

Butuh JDK 21 dan Android SDK 37.

```bash
./gradlew :app:assembleDebug
```

Tes, yang juga menulis tangkapan layar ke `app/build/screenshots`:

```bash
./gradlew :app:testDebugUnitTest
```

## Struktur

| Folder | Isi |
|---|---|
| `core` | Perhitungan waktu, analisis pin, dan jadwal senyap (Kotlin murni) |
| `data` | Setelan, daftar kota, dan lokasi perangkat |
| `silence` | Senyap otomatis |
| `alarm` | Alarm yang mengikuti waktu sholat |
| `notice` | Notifikasi masuk waktu sholat |
| `widget` | Widget 4×1 |
| `ui` | Layar Compose |

## Senyap otomatis dan Android 17

Android 17 mengabaikan `AudioManager.setRingerMode()` dari latar belakang tanpa pesan kesalahan. Karena itu:

- **Senyap** memakai aturan Jangan Ganggu milik aplikasi (`AutomaticZenRule`). Alarm dan media tetap berbunyi.
- **Getar** mengubah mode dering lewat foreground service singkat. Ini mengharuskan `targetSdk` tetap 36.

## Bahasa

Teks ada di `app/src/main/res/values-*`. Untuk menambah bahasa, tambahkan juga ke `res/xml/locales_config.xml` dan
`LANGUAGES` di `SettingsScreen.kt`. Terjemahan belum diperiksa penutur asli.

## Lisensi pihak ketiga

Ikon dari [Material Symbols](https://github.com/google/material-design-icons) (Apache 2.0).
Teks memakai [Google Sans](https://github.com/googlefonts/googlesans) (SIL Open Font License 1.1).

## Google Play

Berkas dan langkah untuk pengujian tertutup ada di [play/PANDUAN.md](play/PANDUAN.md).
