<p align="center"><img src="docs/images/preview.png" alt="utiefile, file manager dan pemutar musik untuk Android" width="100%"></p>

# utiefile

File manager dan pemutar musik untuk Android dalam satu aplikasi. Ditulis dengan Kotlin dan Jetpack Compose, APK rilisnya 3,7 MB, dan berjalan di Android 8 ke atas.

**[Unduh APK 0.0.1 beta](https://github.com/azlan07/utiefile/raw/main/release/utiefile-0.0.1-beta.apk)** · [Cara pasang](#pasang) · [Perubahan](CHANGELOG.md)

## Tampilan
| Beranda | File | Pemutar |
|:---:|:---:|:---:|
| <img src="docs/images/beranda.png" alt="Beranda dengan rak pemakaian penyimpanan" width="240"> | <img src="docs/images/file.png" alt="Isi folder Download dengan tombol Putar folder ini" width="240"> | <img src="docs/images/pemutar.png" alt="Pemutar musik dengan gelombang suara" width="240"> |

| Equalizer | Kirim lewat Wi-Fi | Folder terkunci |
|:---:|:---:|:---:|
| <img src="docs/images/suara.png" alt="Equalizer lima nada" width="240"> | <img src="docs/images/kirim.png" alt="Kode QR untuk mengirim file" width="240"> | <img src="docs/images/terkunci.png" alt="Daftar file di folder terkunci" width="240"> |

Ada juga [tema gelap](docs/images/gelap.png) dan hitam pekat. Isi di gambar adalah data contoh.

## Fitur
| Bagian | Isinya |
|---|---|
| File | Jelajah, cari, pilih banyak, salin dan pindah dengan bentrok yang ditanyakan, ZIP, Sampah 30 hari, file besar dan duplikat |
| Musik | Pustaka, album, artis, playlist, antrean, lirik `.lrc`, pengatur waktu tidur, equalizer dan volume rata, kontrol di notifikasi dan layar kunci |
| Keduanya | "Putar folder ini", dan "Buka lokasi file" dari lagu yang sedang diputar |
| Pribadi | Folder terkunci dengan kata sandi, sidik jari, atau PIN HP, lengkap dengan cadangan |
| Berbagi | Kirim ke HP atau komputer mana pun di Wi-Fi yang sama lewat kode QR |
| Layanan | Google Drive milikmu, dan server Immich milikmu lewat alamat rumah atau Tailscale |

utiefile tidak punya server, akun, iklan, atau pelacak. Internet hanya dipakai untuk Drive dan Immich yang kamu hubungkan sendiri. "Kirim lewat Wi-Fi" berjalan langsung antar perangkat.

> **Kata sandi folder terkunci tidak bisa dipulihkan.** Simpan di tempat aman, dan buat cadangannya sesekali dari menu di folder itu.

## Status
Versi beta. APK-nya sudah dicoba di emulator Android 11. Yang belum diuji di HP asli ada di [docs/TESTING.md](docs/TESTING.md#3-daftar-cek-di-hp).

## Pasang
1. Unduh [`release/utiefile-0.0.1-beta.apk`](release/utiefile-0.0.1-beta.apk) ke HP, lalu ketuk filenya.
2. Android meminta izin "Pasang aplikasi tidak dikenal" untuk aplikasi yang membuka file itu. Izinkan, lalu kembali dan pasang.
3. Play Protect bisa menampilkan peringatan karena utiefile tidak berasal dari Play Store. Pilih detail lainnya, lalu tetap pasang.
4. Buka utiefile dan ketuk **Beri izin file**. Android membuka layar "Akses semua file"; nyalakan untuk utiefile.

Versi berikutnya dipasang dengan cara yang sama dan menimpa yang lama. Data tetap ada selama tanda tangannya sama.

### Kalau Android menolak karena pengembang belum terverifikasi
Menurut [tanya jawab Google](https://developer.android.com/developer-verification/guides/faq) (dicek 25 Desember 2026), aturan yang mulai 30 September 2026 di Indonesia baru berlaku untuk toko aplikasi yang ikut serta. APK yang dipasang langsung belum kena. Kalau nanti kena, ada dua jalan:

- **Lewat komputer:** `adb install -r utiefile-0.0.1-beta.apk`. Tidak ada masa tunggu.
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
