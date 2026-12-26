# PROGRESS

> Agen memperbarui file ini di akhir setiap tugas. Format: `- [x] ID: judul, catatan (tanggal)`

**Fase sekarang:** kode semua fase selesai, menunggu daftar cek di HP pemilik (`docs/TESTING.md` §3) · **Diperbarui:** 2026-12-25

## Fase 1: Fondasi
- [x] P1-T01 Proyek dan toolchain, `compileSdk` naik ke 37.2 (2026-12-24)
- [x] P1-T02 Token dan tema (2026-12-24)
- [x] P1-T03 Komponen dasar (2026-12-24)
- [x] P1-T04 Izin dan kerangka, termasuk layar Pengaturan bagian Tema (2026-12-25)

Bukti fase 1: 131 uji lolos, lint tanpa error. APK `preview` dicoba di emulator Android 11 (2026-12-25): dialog izin musik (tolak, tolak lagi, lalu izinkan), tab, Beranda, tema yang tetap setelah aplikasi dibuka ulang, tombol putar, dan lembar bawah. Belum dicoba di HP; layar "Akses semua file" juga belum, karena emulator itu tidak punya aplikasi Setelan.

## Fase 2: File inti
- [x] P2-T01 FileRepository (2026-12-25)
- [x] P2-T02 Layar jelajah (2026-12-25)
- [x] P2-T03 FileOperator (2026-12-25)
- [x] P2-T04 Layanan dan lembar operasi (2026-12-25)
- [x] P2-T05 Sampah (2026-12-25)
- [x] P2-T06 Buka, info, bagikan, buat (2026-12-25)

Bukti fase 2: 231 uji lolos, lint tanpa error. APK `preview` dicoba di emulator Android 11 (2026-12-25): jelajah, pilih banyak, salin dengan bentrok ("Simpan keduanya"), hapus ke Sampah. Tombol "Urungkan" lolos di uji otomatis, tetapi di emulator pesannya sudah hilang sebelum sempat diketuk. Belum diuji di HP asli, termasuk kartu SD dan salinan file besar.

## Fase 3: Musik inti
- [x] P3-T01 Pustaka (2026-12-25)
- [x] P3-T02 PlaybackService (2026-12-25)
- [x] P3-T03 Layar musik (2026-12-25)
- [x] P3-T04 Dok dan pemutar (2026-12-25)
- [x] P3-T05 Gelombang dan warna (2026-12-25)
- [x] P3-T06 Antrean dan jembatan (2026-12-25)

Bukti fase 3: 318 uji lolos, lint tanpa error. APK `preview` dicoba di emulator Android 11 (2026-12-25): pustaka terisi sendiri, sampul di dalam file tampil, MP3, M4A, AAC, FLAC, OGG, OPUS, dan WAV berbunyi, musik lanjut dengan Rak di latar, notifikasi berisi sebelumnya, jeda, dan berikutnya, tombol media (jalur yang sama dengan headset) berfungsi, dan antrean kembali setelah Rak dimatikan. Di emulator lagu tersendat karena dekode berjalan tanpa akselerasi. Belum diuji di HP asli: AC-11-3 (headset dicabut), AC-11-4 (telepon masuk), layar kunci, dan kelancaran gerak.

## Fase 4: Kelengkapan
- [x] P4-T01 Beranda; kotak Google Drive dan Immich (AC-02-4) masuk di fase 5 (2026-12-25)
- [x] P4-T02 Pencarian (2026-12-25)
- [x] P4-T03 Bersihkan (2026-12-25)
- [x] P4-T04 ZIP (2026-12-25)
- [x] P4-T05 Playlist dan Disukai (2026-12-25)
- [x] P4-T06 Lirik dan pengatur waktu (2026-12-25)
- [x] P4-T07 Pengaturan (2026-12-25)

Bukti fase 4: 452 uji lolos, lint tanpa error. APK `preview` dicoba di emulator Android 11 (2026-12-25): rak berisi ukuran asli, Bersihkan menemukan duplikat, pencarian, isi ZIP dan "Ekstrak semua", "Terakhir dibuka", lirik `.lrc` yang mengikuti waktu, dan pengatur waktu tidur. Playlist dan sakelar Pengaturan lolos di uji otomatis dan belum dicoba di emulator. Belum diuji di HP asli: "Installer lama" dengan aplikasi sungguhan, HP dengan puluhan ribu file, dan musik yang mengecil dengan layar mati.

## Fase 5: Drive dan Immich
- [x] P5-T01 Lapisan jaringan (2026-12-25)
- [ ] P5-T02 Masuk Google Drive `ASK`: kode, uji, dan `docs/SETUP-DRIVE.md` selesai (2026-12-25). Menunggu pemilik mendaftarkan proyek Google Cloud dan mencoba masuk di HP
- [x] P5-T03 Jelajah dan transfer Drive, terhadap server palsu (2026-12-25)
- [x] P5-T04 Sambungan Immich dan Tailscale, terhadap server palsu (2026-12-25)
- [x] P5-T05 Pustaka Immich, terhadap server palsu versi 2.7 dan 4.0 (2026-12-25)

Bukti fase 5: 633 uji lolos, lint tanpa error. APK `preview` dicoba di emulator Android 11 dengan server Immich tiruan (2026-12-25): kunci salah ditolak dengan pesannya, kunci benar tersambung, garis waktu, foto satu layar penuh, video diputar langsung, unduh ke `Pictures/Immich`, album, dan unggahan yang menunggu Wi-Fi lalu lanjut sendiri. Belum diuji di HP asli: masuk Google (emulator itu tanpa layanan Google Play, dan Rak menjelaskannya), server Immich dan Tailscale sungguhan, dan transfer besar yang terputus.

## Fase 6: Poles dan rilis
- [x] P6-T01 Gerak dan aksesibilitas (2026-12-25)
- [ ] P6-T02 Kinerja. Kode selesai (2026-12-25), waktu buka dan kelancaran gulir belum diuji di perangkat
- [ ] P6-T03 Rilis `ASK`. APK rilis 1.0.0 selesai dan bertanda tangan (2026-12-25), daftar cek `docs/TESTING.md` §3 belum diuji di perangkat

Bukti fase 6: 645 uji lolos, lint tanpa error. APK rilis 3,6 MB, tanda tangan dan izinnya dicek `scripts/check-apk.sh`. APK rilis itu dicoba di emulator Android 11 (2026-12-25): layar izin, Beranda, pilih dan hapus file, musik, pemutar, pengaturan dengan animasi HP dimatikan, dan Immich dengan server tiruan yang sengaja lambat (foto, video, album, unduh, unggah).

Yang ditemukan dan dibetulkan di fase ini:
- Rak tertutup sendiri saat server Immich menjawab lambat (ADR-041). APK fase 5 masih punya masalah ini.
- Ketukan pada baris lirik melompat ke waktu yang salah kalau panjang lagu belum terbaca.
- Setelah Rak dibuka ulang, lagu yang dipulihkan tidak bisa digeser sebelum diputar.
- Tombol dan gelombang pemutar dibangun ulang setiap detik.

| Ukuran | Sebelum | Sesudah | Diukur di |
|---|---|---|---|
| Waktu CPU sampai Beranda tenang | 14,2 detik | 11,2 detik | Emulator, tanpa dan dengan profil awal |
| Layar pertama sejak dibuka | 3,1 sampai 4,6 detik | 2,9 sampai 4,6 detik | Emulator tanpa akselerasi, jadi bukan ukuran HP |
| Baris yang dibangun ulang saat satu file dipilih | 7 | 1 | Uji `composedDuring` |
| Baca dan urutkan folder berisi 5.000 file | - | 83 milidetik | Komputer, bukan HP |

Target PRD §2 untuk waktu buka dan gulir belum diuji di perangkat.

## Pertanyaan untuk pemilik
Lihat asumsi di `docs/DECISIONS.md`.
1. P5-T02: buat proyek Google Cloud mengikuti `docs/SETUP-DRIVE.md`, lalu coba masuk di HP.
2. A-9: boleh menambah izin `ACCESS_LOCAL_NETWORK`? Tanpa itu alamat rumah Immich tidak jalan di Android 17. Alamat Tailscale tetap jalan.
