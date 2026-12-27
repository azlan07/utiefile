# Menyiapkan Google Drive untuk utiefile

Google hanya memberi akses Drive ke aplikasi yang terdaftar. Karena utiefile aplikasi milikmu sendiri, pendaftarannya memakai proyek Google Cloud milikmu juga. Cukup sekali, gratis, sekitar 10 menit, dan paling enak dari komputer.

> Nama menu di Google Cloud kadang berubah. Langkah di bawah ditulis dari dokumentasi Google (Desember 2026) dan **belum dicoba di konsol sungguhan**. Kalau ada menu yang beda, cari yang artinya sama.

## 1. Buat proyek
1. Buka <https://console.cloud.google.com> dan masuk dengan akun Google yang Drive-nya mau dibuka di utiefile.
2. Klik pemilih proyek di kiri atas, lalu **New project**. Nama bebas, misalnya `utiefile`.
3. Pastikan proyek itu yang sedang terpilih.

## 2. Nyalakan Drive API
1. Menu **APIs & Services**, lalu **Library**.
2. Cari **Google Drive API**, buka, klik **Enable**.

Tanpa langkah ini Google mengenali akunmu, tetapi utiefile tidak bisa masuk.

## 3. Kenalkan aplikasinya
1. Buka **Google Auth Platform** (dulu bernama "OAuth consent screen"), klik **Get started**.
2. Nama aplikasi: `utiefile`. Email dukungan: emailmu.
3. Jenis pengguna (**Audience**):
   - **Personal**, kalau pilihannya ada. Ini untuk aplikasi yang hanya kamu pakai sendiri: tidak perlu diverifikasi Google.
   - Kalau tidak ada, pilih **External**, lalu tambahkan emailmu di **Test users**.
4. Simpan.

Dengan External berstatus *Testing*, izinnya habis setiap 7 hari dan utiefile akan menampilkan "Masuk lagi". Supaya tidak begitu, ubah status ke **In production** lewat **Publish app**. Google lalu menampilkan peringatan "belum diverifikasi" saat masuk; lanjutkan lewat **Advanced**, karena aplikasinya memang milikmu.

## 4. Daftarkan APK utiefile
1. Masih di Google Auth Platform, buka **Clients**, klik **Create client**.
2. Jenis aplikasi: **Android**.
3. Isi persis seperti ini, lalu simpan:

| Kolom | Isi untuk `utiefile-0.0.4-beta.apk` |
|---|---|
| Package name | `id.rak.app` |
| SHA-1 | `A0:D1:DD:5B:CD:08:A7:79:F0:65:A4:96:D8:71:46:58:F2:03:A1:6B` |

APK uji dari fase 1 sampai 5 bernama paket lain. Kalau kamu juga mau masuk Drive di sana, buat satu client lagi di proyek yang sama:

| Kolom | Isi untuk APK uji (`utiefile-fase-N.apk`) |
|---|---|
| Package name | `id.rak.app.debug` |
| SHA-1 | `9A:80:40:4C:B5:8F:CD:A9:DF:77:BF:41:04:3A:99:8C:30:D8:C2:E8` |

Tidak ada berkas yang perlu diunduh atau dikirim balik. Google mengenali utiefile dari nama paket dan tanda tangan APK-nya.

## 5. Masuk dari utiefile
1. Di Beranda ketuk kotak **Google Drive**, lalu **Masuk dengan Google**.
2. Pilih akunmu dan izinkan akses Drive.
3. Kotaknya berubah jadi "Terhubung".

Client yang baru dibuat bisa butuh beberapa menit sampai beberapa jam sebelum dikenali.

## Kalau gagal
| utiefile menampilkan | Artinya |
|---|---|
| Google belum mengenal utiefile | Nama paket atau SHA-1 di langkah 4 tidak cocok, atau client-nya baru saja dibuat |
| Google Drive API belum dinyalakan | Langkah 2 terlewat, atau dinyalakan di proyek yang lain |
| Google menolak dengan kode ... | Cek langkah 4 lebih dulu. Kalau sudah cocok, sertakan kodenya saat melapor |
| Belum jadi masuk | Layar Google ditutup sebelum selesai. Kalau di sana tertulis "Akses diblokir" (Error 403: access_denied), emailmu belum ada di **Test users** (langkah 3) |
| HP ini tidak punya layanan Google Play | Masuk Google memang butuh layanan itu |
| Google minta kamu masuk lagi | Izin dicabut atau habis. Lihat catatan 7 hari di langkah 3 |
| Google menolak tanpa menyebut sebabnya (0.0.3 dan sebelumnya) | Salah satu dari semua yang di atas. Pasang versi terbaru supaya sebabnya terlihat |

## Mencabut akses
Di utiefile: Pengaturan, Google Drive, **Putuskan Google Drive**. Izin dicabut di Google dan daftar Drive di HP dihapus. Bisa juga lewat <https://myaccount.google.com/connections>.
