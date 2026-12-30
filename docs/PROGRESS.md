# PROGRESS

> Agen memperbarui file ini di akhir setiap tugas. Format: `- [x] ID: judul, catatan (tanggal)`

**Fase sekarang:** 11, kode selesai, menunggu daftar cek di HP pemilik (`docs/TESTING.md` §3) · **Diperbarui:** 2026-12-30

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

## Fase 7: Suara, kirim lewat Wi-Fi, folder terkunci
- [x] P7-T01 Nama utiefile, credit utiedev, versi 0.0.1 beta (2026-12-27)
- [x] P7-T02 Equalizer dan volume rata (2026-12-27)
- [x] P7-T03 Kirim lewat Wi-Fi (2026-12-27)
- [x] P7-T04 Folder terkunci (2026-12-27)
- [ ] P7-T05 Rilis beta. APK selesai dan bertanda tangan (2026-12-27), daftar cek "Fase 7" di `docs/TESTING.md` §3 belum diuji di perangkat

Bukti fase 7: 749 uji lolos, `verifyRoborazziDebug` lolos, lint tanpa error, APK rilis 3,7 MB dicek `scripts/check-apk.sh`. APK rilis dicoba di emulator Android 11 (2026-12-27):
- Dipasang di atas 1.0.0: data dan sambungan Immich tetap ada.
- Kirim: diunduh dari luar emulator dengan `curl`, isinya sama persis (md5), kode salah dijawab 404, unduhan sebagian dilayani, dan port tertutup begitu layar ditinggalkan.
- Suara: preset diganti-ganti selagi lagu berjalan, posisi lagu maju sesuai waktu nyata.
- Folder terkunci: kata sandi salah ditolak, file dikembalikan sama persis (md5), tetap terbuka dengan kata sandinya setelah utiefile dihapus dan dipasang ulang, dan cadangan pulih setelah foldernya dibuang.

Belum diuji di perangkat: sidik jari dan PIN (emulator itu tanpa layar kunci), pindai QR dengan kamera, kirim antar HP sungguhan, Android 17, bunyi equalizer di telinga, dan lama membuka dengan kata sandi (di emulator tanpa akselerasi lebih dari 20 detik).

Yang ditemukan dan dibetulkan di fase ini:
- Mengunci folder memakai fungsi yang baru ada di Android 14 dan akan menutup utiefile di versi lama. Ditemukan lint.
- Cadangan ditolak dengan alasan "ruang kurang" kalau folder Download belum ada.
- Pembaca layar tidak membaca pesan "kosong" di Sampah, ZIP, dan folder terkunci.

## Fase 8: Gerak, pratinjau gambar, pembaca PDF
- [x] P8-T01 Logo dan versi 0.0.2 beta (2026-12-27)
- [x] P8-T02 Gerak (2026-12-27)
- [x] P8-T03 Pratinjau gambar (2026-12-27)
- [x] P8-T04 Pembaca PDF (2026-12-27)

Bukti fase 8: 793 uji lolos, lint tanpa error. APK rilis dicoba di emulator Android 11 (2026-12-27), dipasang di atas 0.0.1 beta tanpa kehilangan data:
- PDF 150 halaman: terbuka, digulir, lompat ke halaman 140. `openPdf` dijalankan langsung di emulator itu dan gambar halaman 150 dilihat satu per satu: benar.
- PDF berkata sandi, rusak, dan hilang masing-masing menampilkan pesannya.
- Tekan lama foto menampilkannya, dan "Pilih" memulai pilihan.
- Gerak folder dilihat bingkai demi bingkai dari uji. Dua daftar sempat bertumpuk di tengah gerakan; kini yang lama hilang lebih dulu.

Belum diuji di perangkat: logo saat aplikasi dibuka (baru ada di Android 12), PDF berkata sandi di Android 15, foto dan PDF yang sangat besar, dan kelancaran semua gerak (emulatornya tanpa akselerasi).

## Fase 9: Beranda sebagai rangkuman
- [x] P9-T01 Isi Beranda (2026-12-27)
- [x] P9-T02 Gerak kecil (2026-12-27)

Bukti fase 9: 805 uji lolos, lint tanpa error. APK rilis dicoba di emulator Android 11 (2026-12-27), dipasang di atas 0.0.2 beta tanpa kehilangan data:
- Kartu PDF menyebut 7 file dan daftarnya berisi 7. Memilih "Bass" di pengaturan langsung terlihat di kartu Equalizer.
- "Acak semua" memutar musik, lalu kartunya menyebut lagu terakhir.
- Tab Musik, daftar ke kisi, pilih file, dan membuka PDF berjalan tanpa crash.
- Gerak Beranda dan tab Musik dilihat bingkai demi bingkai dari uji. Uji gambar menemukan kartu masalah Immich yang melar memenuhi layar; sudah diperbaiki.
- Uji "membatalkan di tengah jalan" di Folder terkunci kadang gagal karena pekerjaannya mulai sebelum ujinya siap. Urutannya kini pasti, yang diperiksa tetap sama.

Belum diuji di perangkat: kelancaran geraknya, karena emulatornya tanpa akselerasi.

## Fase 10: Kecilkan file dan tampilan baru
- [x] P10-T01 Kecilkan (2026-12-27)
- [x] P10-T02 Hapus ZIP, pembaca PDF, dan PDF ke Word (2026-12-27)
- [x] P10-T03 Beranda (2026-12-27)
- [x] P10-T04 Daftar, judul, dan getar (2026-12-27)

Bukti fase 10: 809 uji lolos, lint tanpa error. APK rilis dicoba di emulator Android 11 (2026-12-27), dipasang di atas versi sebelumnya tanpa kehilangan data:
- PowerPoint 8,2 MB, Excel 8,1 MB, PDF 3,3 MB, dan foto 3,3 MB dikecilkan sekaligus dari kartu Beranda menjadi 2,1 MB. Keempat hasilnya dibuka di komputer: isi dan gambarnya utuh, dan file aslinya tetap ada.
- "Kirim file" dari Beranda: PDF 3,3 MB yang diunduh lewat alamatnya sama persis byte demi byte. Diukur dari dalam emulator, karena pengalihan port dari komputer ke emulator putus di file sebesar itu.
- Folder baru yang urutannya di atas langsung terlihat, dan yang dihapus masuk Sampah. Judul mengecil saat digulir.
- Kartu musik menyebut lagu yang sama dengan pemutar mini. Sebelumnya bisa berbeda setelah aplikasi dibuka ulang; ditemukan di emulator, sudah diperbaiki.
- Halaman Google Drive tanpa Layanan Google Play menyebut sebabnya.

Pemilik gagal masuk Drive di HP (2026-12-28) dengan pesan tanpa sebab. Pesannya kini menyebut sebab atau kode dari Google. Penyebab di HP itu sendiri belum dipastikan.

Belum diuji di perangkat: masuk Google Drive, getar, dan kelancaran gerak. Emulatornya tanpa Layanan Google Play, tanpa motor getar, dan tanpa akselerasi.

## Fase 11: Biru, ikon file, dan file terbaru
- [x] P11-T01 Palet (2026-12-30)
- [x] P11-T02 Ikon file (2026-12-30)
- [x] P11-T03 File terbaru (2026-12-30)

Bukti fase 11: 829 uji lolos, lint tanpa error. APK rilis dicoba di emulator Android 11 (2026-12-30), dipasang di atas 0.0.4 beta tanpa kehilangan data:
- File bertanggal 2015 dan 2019 yang baru disalin tampil paling depan di "File terbaru", sebelum dan sesudah Android memindainya. File tersembunyi dan unduhan yang belum selesai tidak ikut.
- Mengetuk foto baru membuka folder DCIM, dan menekannya lama membuka pratinjau.
- Ditemukan di emulator dan sudah diperbaiki: file yang belum dipindai Android tidak dianggap baru, dan tab Beranda membuka lagi folder yang dibuka dari Beranda.
- Tema gelap tetap setelah aplikasi dibuka ulang. Warnanya dinilai dari gambar uji, karena emulatornya tidak bisa mengambil gambar layar.

Batasnya: file yang ditulis aplikasi lain tanpa memberi tahu Android baru muncul setelah utiefile dibuka ulang, atau (menurut kodenya, belum dicoba) setelah ditinggalkan sekitar 30 detik.

Selama fase ini uji folder terkunci dan kirim sempat gagal di uji penuh. Sebabnya alat uji: Robolectric tidak melepas `FileObserver`, dan batas Linux 128 terlewati. `ReleasingFileObserver` melepasnya; ujinya sendiri tidak diubah.

Belum diuji di perangkat: warna dan logo di layar HP, dan thumbnail di "File terbaru".

## Pertanyaan untuk pemilik
Lihat asumsi di `docs/DECISIONS.md`.
1. P5-T02: buat proyek Google Cloud mengikuti `docs/SETUP-DRIVE.md`, lalu coba masuk di HP. Kalau masih ditolak, kirim kode yang tampil.
2. Jalankan daftar cek `docs/TESTING.md` §3 di HP, terutama bagian fase 7 sampai 11.
