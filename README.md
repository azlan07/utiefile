<p align="center"><img src="docs/images/preview.png" alt="utiefile, file manager dan pemutar musik untuk Android" width="100%"></p>

# utiefile

File manager dan pemutar musik untuk Android dalam satu aplikasi. Ditulis dengan Kotlin dan Jetpack Compose, APK rilisnya 3,8 MB, dan berjalan di Android 8 ke atas.

**[Unduh APK 0.0.5 beta](https://github.com/azlan07/utiefile/raw/main/release/utiefile-0.0.5-beta.apk)** · [Cara pasang](#pasang) · [Perubahan](CHANGELOG.md)

## Tampilan
| Beranda | File | Pemutar |
|:---:|:---:|:---:|
| <img src="docs/images/beranda.png" alt="Beranda dengan rak pemakaian penyimpanan" width="240"> | <img src="docs/images/file.png" alt="Isi folder Download dengan tombol Putar folder ini" width="240"> | <img src="docs/images/pemutar.png" alt="Pemutar musik dengan gelombang suara" width="240"> |

| Pratinjau gambar | Kecilkan file | Equalizer |
|:---:|:---:|:---:|
| <img src="docs/images/pratinjau.png" alt="Gambar tampil besar setelah ditekan lama" width="240"> | <img src="docs/images/kecilkan.png" alt="Tiga tingkat untuk mengecilkan file" width="240"> | <img src="docs/images/suara.png" alt="Equalizer lima nada" width="240"> |

| Kirim lewat Wi-Fi | Folder terkunci | Tema gelap |
|:---:|:---:|:---:|
| <img src="docs/images/kirim.png" alt="Kode QR untuk mengirim file" width="240"> | <img src="docs/images/terkunci.png" alt="Daftar file di folder terkunci" width="240"> | <img src="docs/images/gelap.png" alt="Beranda dengan tema gelap" width="240"> |

Isi di gambar adalah data contoh.

## Fitur

### Beranda
- Rangkuman HP dalam satu layar: sisa ruang, dan rak yang menunjukkan apa yang mengisinya.
- **Musik** dalam warna sampul lagu terakhir: lanjutkan, jeda, atau acak semua dari sini.
- **File terbaru:** empat file yang terakhir masuk ke HP. Ketuk untuk membuka foldernya.
- **Equalizer** dengan kelima nada yang sedang dipakai, **Kecilkan file**, **Kirim file**, dan **Terkunci**, masing-masing sekali ketuk.
- Memori, kartu SD, Drive, Immich, Sampah, dan file yang terakhir dibuka.

### File
- Jelajahi memori internal dan kartu SD sebagai daftar atau kisi. Setiap jenis file punya ikonnya, dan foto serta video tampil sebagai gambar kecil. Urutan diingat per folder.
- Salin, pindah, ganti nama, bagikan, buat folder dan file teks. Nama yang bentrok selalu ditanyakan, dan pekerjaan lanjut di latar belakang.
- Pilih banyak file dengan mengetuk ikonnya, atau tekan lama lalu seret.
- Yang dihapus masuk Sampah 30 hari dan bisa diurungkan.
- Cari file dan lagu dalam satu kolom.
- **Bersihkan** menemukan file besar, duplikat, dan installer lama.

### Gambar
- **Tekan lama sebuah gambar** (JPG, PNG, WebP, HEIC, dan lainnya) untuk melihatnya besar tanpa membuka aplikasi lain. Cubit untuk memperbesar.

### Kecilkan file
- Gambar, PDF, Word, Excel, dan PowerPoint, dalam tiga tingkat, langsung di HP tanpa internet.
- Tulisan di dokumen tetap tajam, dan tanggal foto tetap.
- Hasilnya file baru di folder yang sama. Aslinya baru pindah ke Sampah kalau kamu memintanya.
- Dokumen berkata sandi, dokumen bertanda tangan digital, video, dan musik belum bisa.

### Musik
- Lagu, album, artis, folder, dan playlist, termasuk Disukai dan Paling sering diputar.
- Pemutar dengan gelombang suara, warna dari sampul, antrean yang bisa diatur, lirik `.lrc`, dan pengatur waktu tidur.
- Equalizer lima nada dan volume rata antar lagu.
- Kontrol dari notifikasi, layar kunci, dan headset.
- **Putar folder ini** dari folder mana pun, dan **Buka lokasi file** dari lagu yang sedang diputar.

### Pribadi dan berbagi
- **Folder terkunci:** file dienkripsi dan dibuka dengan kata sandi, sidik jari, atau PIN HP. Bisa dicadangkan ke satu file.
- **Kirim lewat Wi-Fi:** penerima memindai kode QR dan mengunduh lewat browser, tanpa memasang aplikasi.

### Layanan milikmu
- **Google Drive:** jelajahi, unggah, unduh, dan putar lagunya langsung.
- **Immich:** lihat, unduh, dan unggah foto lewat alamat rumah atau Tailscale.

### Tampilan
- Tema terang dan gelap. Latar gelapnya hitam pekat, hemat baterai di layar OLED.
- Folder terbuka dari tempat kamu mengetuk, judul mengecil saat daftar digulir, dan tombol menyusut saat ditekan. Semua gerak berhenti kalau animasi Android dimatikan.
- Bisa dipakai dengan pembaca layar dan ukuran huruf 200%.

utiefile tidak punya server, akun, iklan, atau pelacak. Internet hanya dipakai untuk Drive dan Immich yang kamu hubungkan sendiri. "Kirim lewat Wi-Fi" berjalan langsung antar perangkat.

> **Kata sandi folder terkunci tidak bisa dipulihkan.** Simpan di tempat aman, dan buat cadangannya sesekali dari menu di folder itu.

## Status
Versi beta. APK-nya sudah dicoba di emulator Android 11. Yang belum diuji di HP asli ada di [docs/TESTING.md](docs/TESTING.md#3-daftar-cek-di-hp).

## Pasang
1. Unduh [`release/utiefile-0.0.5-beta.apk`](release/utiefile-0.0.5-beta.apk) ke HP, lalu ketuk filenya.
2. Android meminta izin "Pasang aplikasi tidak dikenal" untuk aplikasi yang membuka file itu. Izinkan, lalu kembali dan pasang.
3. Play Protect bisa menampilkan peringatan karena utiefile tidak berasal dari Play Store. Pilih detail lainnya, lalu tetap pasang.
4. Buka utiefile dan ketuk **Beri izin file**. Android membuka layar "Akses semua file"; nyalakan untuk utiefile.

Versi berikutnya dipasang dengan cara yang sama dan menimpa yang lama. Data tetap ada selama tanda tangannya sama.

### Kalau Android menolak karena pengembang belum terverifikasi
Menurut [tanya jawab Google](https://developer.android.com/developer-verification/guides/faq) (dicek 25 Desember 2026), aturan yang mulai 30 September 2026 di Indonesia baru berlaku untuk toko aplikasi yang ikut serta. APK yang dipasang langsung belum kena. Kalau nanti kena, ada dua jalan:

- **Lewat komputer:** `adb install -r utiefile-0.0.5-beta.apk`. Tidak ada masa tunggu.
- **Lewat HP:** aktifkan mode pengembang, izinkan aplikasi dari pengembang yang belum terverifikasi, mulai ulang HP, tunggu 24 jam, lalu konfirmasi dengan sidik jari atau PIN. Biarkan tetap aktif, karena pembaruan utiefile juga membutuhkannya.

## Hubungkan layanan
- **Immich:** Beranda, kotak Immich. Isi alamat server dan kunci API. Untuk akses dari luar rumah, isi alamat Tailscale-nya; petunjuknya ada di halaman yang sama.
- **Google Drive:** butuh pendaftaran sekali di Google Cloud, sekitar 10 menit. Ikuti [docs/SETUP-DRIVE.md](docs/SETUP-DRIVE.md).

## Bangun sendiri
Butuh JDK 21 dan Android SDK 37.2.

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug   # wajib lolos sebelum commit
./gradlew :app:assembleRelease                                       # butuh keystore.properties
scripts/check-apk.sh app/build/outputs/apk/release/app-release.apk   # ukuran, tanda tangan, izin
```

`keystore.properties` di akar proyek berisi `storeFile`, `storePassword`, `keyAlias`, dan `keyPassword`. File itu dan `*.jks` tidak pernah masuk git. **Simpan keduanya di dua tempat:** tanpa kunci yang sama, versi baru tidak bisa menimpa yang terpasang.

## Dokumen
Mulai dari [AGENTS.md](AGENTS.md). Kemajuan ada di [docs/PROGRESS.md](docs/PROGRESS.md), keputusan di [docs/DECISIONS.md](docs/DECISIONS.md), dan perubahan tiap versi di [CHANGELOG.md](CHANGELOG.md).

Dibuat oleh **utiedev**.
