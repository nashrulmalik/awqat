# Panduan pengujian tertutup di Google Play

Nama menu di Play Console bisa sedikit berbeda. Bagian bertanda **[cek]** adalah penilaian, bukan kutipan aturan: baca pertanyaannya di formulir sebelum menjawab.

## 1. Tayangkan kebijakan privasi

Di GitHub: **Settings → Pages → Deploy from a branch**, pilih branch `main` dan folder `/docs`, lalu simpan. Alamatnya menjadi:

    https://nashrulmalik.github.io/awqat/privacy/

Buka alamat itu di jendela penyamaran sebelum lanjut. Kalau nama branch diganti, atur ulang Pages.

## 2. Buat kunci upload

Butuh Java (JDK) di komputer Anda. Simpan berkas dan kata sandinya di tempat aman, dan jangan masukkan ke GitHub.

```bash
keytool -genkeypair -v -keystore awqat-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Tanda tangani AAB yang belum ditandatangani:

```bash
jarsigner -keystore awqat-upload.jks -signedjar awqat-2.46.aab awqat-2.46-unsigned.aab upload
```

Kalau membangun sendiri, buat `keystore.properties` di folder utama proyek (sudah diabaikan git), lalu jalankan `./gradlew :app:bundleRelease`:

```properties
storeFile=awqat-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

## 3. Buat aplikasi di Play Console

- Nama: isi `listing/en-US/title.txt`. Bahasa default: English (United States), karena halaman ini yang tampil bagi pengguna yang bahasanya tidak punya terjemahan toko. Jenis: Aplikasi, Gratis.
- Pakai **Play App Signing** (kunci dibuat Google).
- Nama paket `com.nashrulmalik.awqat` tidak bisa diganti setelah unggahan pertama.

## 4. Halaman toko

- Teks: `listing/en-US` sebagai halaman utama, lalu `listing/id` dan `listing/ms` sebagai terjemahan (judul, deskripsi singkat, deskripsi lengkap).
- Ikon: `graphics/icon-512.png`. Gambar fitur: `graphics/feature-1024x500.png`.
- Screenshot ponsel: `graphics/screenshots/<bahasa>`, 6 gambar per bahasa.
- Screenshot tablet: `graphics/screenshots/<bahasa>/tablet-*.png`, 3 gambar per bahasa, untuk kolom tablet 7 inci dan 10 inci.
- Kategori: Gaya Hidup. **[cek]**
- Email kontak: tampil untuk umum, jadi pertimbangkan alamat khusus.

## 5. Konten aplikasi

| Formulir | Jawaban |
| --- | --- |
| Kebijakan privasi | alamat dari langkah 1 |
| Iklan | Tidak ada |
| Akses aplikasi | Semua fitur tersedia tanpa akses khusus |
| Rating konten | Kategori utilitas; tidak ada kekerasan, konten buatan pengguna, atau pembelian |
| Target usia | 13 tahun ke atas. Memilih usia anak memicu aturan Keluarga **[cek]** |
| ID iklan | Tidak dipakai |
| Aplikasi berita, kesehatan, keuangan, pemerintah | Bukan |

### Data safety

| Pertanyaan | Jawaban |
| --- | --- |
| Mengumpulkan atau membagikan data? | Ya |
| Jenis | Lokasi → **Perkiraan lokasi** saja |
| Dikumpulkan / dibagikan | Dikumpulkan **[cek]** |
| Diproses sementara (ephemeral)? | Tidak |
| Wajib atau opsional? | Opsional: pengguna bisa memilih kota dari daftar |
| Tujuan | Fungsi aplikasi |
| Dienkripsi saat dikirim? | **[cek]** |
| Bisa meminta penghapusan? | Pengembang tidak menyimpan data; jawab sesuai pilihan yang tersedia |

Alasannya: saat tombol "Gunakan lokasi saya" ditekan, koordinat diteruskan ke `Geocoder` milik Android untuk mencari nama daerah. Di sebagian besar ponsel layanan itu milik Google dan bisa mengirim koordinat ke servernya. Karena data bisa keluar dari ponsel, jawaban "Ya" lebih aman. "Ephemeral" dijawab Tidak karena penyimpanan di pihak layanan itu tidak bisa kita pastikan, dan enkripsinya pun diatur layanan itu, bukan aplikasi ini.

### Foreground service (`specialUse`)

Deskripsi untuk ditempel:

> Awqat can switch the ringer to vibrate when a prayer time chosen by the user starts, and restore it when it ends. The user turns this on in Settings and picks the prayers and duration. An exact alarm starts the service, which changes the ringer mode and stops itself at once; it never keeps running. It must run at the exact minute the prayer starts, because a delay would let the phone ring during prayer. WorkManager can be deferred and does not suit this. No other foreground service type describes a ringer change, and Android 15 and later restrict audio changes from the background.

Dampak kalau ditunda atau dihentikan:

> If deferred, the phone can ring aloud during prayer. If interrupted before the end, the phone could stay on vibrate and the user could miss calls.

Video (tautan YouTube tidak terdaftar, sekitar 30–60 detik):
1. Buka **Setelan**, nyalakan **Senyap otomatis**, pilih **Getar**, beri izin yang diminta.
2. Agar tidak menunggu, buka **Koreksi waktu** dan geser satu waktu sholat supaya jatuh beberapa menit lagi (batasnya 30 menit). Sesudahnya kembalikan.
3. Rekam saat waktu masuk: ponsel berganti ke getar dan notifikasi muncul.
4. Ketuk **Kembalikan suara** di notifikasi, dan tunjukkan suara kembali.

Kalau ditolak: hapus mode Getar beserta `SilenceService` dan kedua izin foreground service. Mode Senyap tidak memakai layanan ini.

### Foreground service (`systemExempted`) untuk alarm

> Awqat rings alarms that the user sets relative to a prayer time, for example 30 minutes before Fajr. The app holds the exact alarm permission. When the alarm is due, the service plays the alarm sound and vibrates until the user stops or snoozes it, for at most five minutes. If nobody answers it rings once more ten minutes later. If deferred or interrupted, the user would miss the alarm.

Video: buat alarm yang jatuh beberapa menit lagi, kunci layar, lalu rekam saat berbunyi dan dimatikan.

### Notifikasi layar penuh (`USE_FULL_SCREEN_INTENT`)

Pilih kegunaan **alarm**: layar alarm tampil di layar kunci saat berbunyi. Kalau Google tidak memberi izin otomatis, alarm tetap berbunyi dan bisa dimatikan dari notifikasi, dan aplikasi menawarkan izin itu di tab Alarm. **[cek]**

## 6. Rilis pengujian tertutup

1. **Testing → Closed testing**: pilih negara, unggah AAB yang sudah ditandatangani, isi catatan rilis di bawah.
2. Tambahkan penguji lewat daftar email atau Google Group. Ajak lebih dari 12 orang untuk cadangan.
3. Kirim ke peninjauan. Tautan ikut serta baru muncul setelah aplikasi berstatus Published.
4. Akun pribadi yang dibuat setelah 13 November 2023 perlu minimal 12 penguji yang ikut terus selama 14 hari sebelum bisa mengajukan akses produksi.

Yang sudah memasang APK kiriman langsung harus mencopotnya dulu, karena tanda tangannya berbeda. Setelannya hilang.

Catatan rilis:

```
<id>
Versi uji pertama: waktu sholat, grafik setahun, widget, notifikasi, alarm, senyap otomatis, dan kiblat.
</id>
<en-US>
First test version: prayer times, year chart, widget, notifications, alarms, auto silent and qibla.
</en-US>
<ms>
Versi ujian pertama: waktu solat, carta setahun, widget, pemberitahuan, penggera, senyap automatik dan kiblat.
</ms>
```

## 7. Pesan untuk penguji

> Terima kasih sudah mencoba Awqat! Tolong nyalakan **Senyap otomatis** dan pasang widget-nya, lalu biarkan terpasang minimal 14 hari. Yang paling ingin saya tahu:
> 1. Apakah ponsel senyap tepat waktu, dan suaranya kembali setelahnya? Kalau tidak, jam berapa dan sholat apa?
> 2. Apakah jamnya cocok dengan jadwal masjid di tempat Anda?
> 3. Apakah kiblatnya cocok dengan masjid terdekat?
> 4. Apakah widget tetap diperbarui setelah semalaman dan setelah ponsel dinyalakan ulang?
> 5. Merek ponsel dan versi Android Anda?

## Rilis berikutnya

- Naikkan `versionCode` di `app/build.gradle.kts` untuk setiap unggahan.
- Screenshot dibuat ulang ke `app/build/store` oleh `StoreListingTest`; salin ke `graphics/screenshots`.
- `targetSdk` sekarang 36. Batas berikutnya belum diumumkan di sumber yang saya temukan, tetapi aturannya tahunan. Di target 37, mode Getar perlu cara lain di Android 17.
