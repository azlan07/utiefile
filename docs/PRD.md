# PRD: utiefile

Versi 0.2 · 2026-12-24 · Status: disetujui pemilik, ditambah Google Drive dan Immich

## 1. Ringkasan
**Visi:** satu aplikasi Android ringan untuk mengurus file dan memutar musik, di HP, Google Drive, dan server Immich sendiri.

**Masalah:** file manager dan pemutar musik lokal biasanya dua aplikasi terpisah. File manager yang lengkap cenderung rumit, yang sederhana cenderung terbatas, dan lagu yang ditemukan di folder harus dibuka lagi lewat aplikasi lain.

**Solusi:** utiefile menggabungkan keduanya dalam tiga tab (Beranda, File, Musik) dengan satu dok pemutar yang selalu ada. Folder bisa langsung diputar, dan lagu yang sedang diputar bisa langsung dilacak ke filenya.

**Mockup:** https://claude.ai/artifact/6ase8NGdwzv4NceVwCNhHr · **Riset:** `docs/RESEARCH.md`

Dibuat oleh utiedev. Sampai 1.0.0 (25 Desember 2026) aplikasi ini bernama "Rak"; `applicationId`, paket kode, dan folder `.RakTrash` tetap memakai nama lama (ADR-042).

## 2. Tujuan, bukan-tujuan, ukuran
**Tujuan**
- G1: semua operasi file harian (jelajah, salin, pindah, ganti nama, hapus, cari, bagikan) selesai tanpa aplikasi lain.
- G2: musik lokal diputar di latar belakang dengan kontrol dari notifikasi, layar kunci, dan headset.
- G3: berpindah dari file ke musik, dan sebaliknya, paling banyak satu ketukan.
- G4: ringan dan mulus.
- G5: file di Google Drive dan foto di Immich bisa dilihat, diunduh, dan diunggah dari tempat yang sama, termasuk saat server hanya bisa dicapai lewat Tailscale.

**Bukan-tujuan v1 (jangan dibangun)**
- Internet untuk hal selain Google Drive dan Immich: FTP, SMB, layanan streaming, lirik daring, analitik, iklan.
- Cadangan foto otomatis ke Immich dan sinkron dua arah. Aplikasi resmi Immich sudah melakukannya; utiefile hanya mengunggah yang dipilih pengguna.
- Mesin VPN sendiri. Sambungan tailnet tetap diurus aplikasi Tailscale.
- Akses root, serta isi `Android/data` dan `Android/obb` milik aplikasi lain (dibatasi sistem).
- Pemutar video bawaan dan penyunting foto. File dibuka lewat aplikasi lain.
- Mengubah tag lagu, Android Auto, Wear OS, widget.
- Akun utiefile, sinkronisasi antar perangkat, atau versi iOS.

| Ukuran | Target | Cara ukur |
|---|---|---|
| Ukuran APK rilis | ≤ 12 MB | `ls -l app-release.apk` |
| Buka aplikasi (dingin) | ≤ 800 ms di HP kelas menengah | `adb shell am start -W` |
| Gulir folder 5.000 file | ≤ 1% frame macet | `adb shell dumpsys gfxinfo` |
| Tampilkan folder 5.000 file | ≤ 500 ms | log waktu di build debug |
| Pindai 2.000 lagu pertama kali | ≤ 5 detik | log waktu di build debug |

## 3. Pengguna
Satu peran: pemilik HP. utiefile tidak punya akun maupun server sendiri. Data hanya keluar dari HP ke Google Drive atau server Immich yang dihubungkan pemilik.

## 4. Istilah (pakai persis ini di kode dan UI)
| UI | Kode | Arti |
|---|---|---|
| Rak | `Shelf` | Gambar pemakaian penyimpanan sebagai deretan punggung |
| Punggung | `Spine` | Satu batang di rak, mewakili satu jenis file atau album |
| Dok | `Dock` | Panel bawah berisi pemutar mini dan tiga tab |
| Sampah | `Trash` | Tempat file terhapus sebelum hilang permanen |
| Antrean | `Queue` | Daftar lagu yang akan diputar |
| Bentrok | `Conflict` | File tujuan sudah punya nama yang sama |
| Alamat Tailscale | `tailnetUrl` | Alamat server di jaringan Tailscale (`100.x.y.z` atau `*.ts.net`) |
| Alamat rumah | `homeUrl` | Alamat server di Wi-Fi yang sama |

## 5. Cakupan
| FR | Fitur | Prioritas | Fase |
|---|---|---|---|
| FR-01 | Izin dan layar pertama | Must | 1 |
| FR-02 | Beranda dengan rak penyimpanan | Must | 4 |
| FR-03 | Jelajah folder | Must | 2 |
| FR-04 | Pilih dan operasi file | Must | 2 |
| FR-05 | Sampah | Must | 2 |
| FR-06 | Pencarian gabungan | Must | 4 |
| FR-07 | Buka, info, dan bagikan file | Must | 2 |
| FR-08 | ZIP | Dihapus di 0.0.4 | 4 |
| FR-09 | Bersihkan penyimpanan | Should | 4 |
| FR-10 | Pustaka musik | Must | 3 |
| FR-11 | Pemutaran latar belakang | Must | 3 |
| FR-12 | Layar pemutar dan antrean | Must | 3 |
| FR-13 | Jembatan file dan musik | Must | 3 |
| FR-14 | Playlist dan Disukai | Should | 4 |
| FR-15 | Lirik lokal | Could | 4 |
| FR-16 | Pengatur waktu tidur | Should | 4 |
| FR-17 | Pengaturan dan tema | Must | 4 |
| FR-18 | Google Drive | Must | 5 |
| FR-19 | Immich: lihat, unduh, unggah | Must | 5 |
| FR-20 | Sambungan Immich dan Tailscale | Must | 5 |
| FR-21 | Suara: equalizer dan volume rata | Should | 7 |
| FR-22 | Kirim lewat Wi-Fi | Should | 7 |
| FR-23 | Folder terkunci | Should | 7 |
| FR-24 | Lihat gambar sekilas | Should | 8 |
| FR-25 | Pembaca PDF | Dihapus di 0.0.4 | 8 |
| FR-26 | Gerak | Should | 8, 9, 10 |
| FR-27 | PDF ke Word dan sebaliknya | Dihapus di 0.0.4 | 10 |
| FR-28 | Kecilkan file | Should | 10 |

## 6. Kebutuhan fungsional

### FR-01 Izin dan layar pertama
- **Aturan:**
  - Android 11+ memakai "Akses semua file" (`MANAGE_EXTERNAL_STORAGE`) lewat layar sistem. Android 8 sampai 10 memakai izin baca/tulis penyimpanan.
  - "Pakai untuk musik saja" hanya meminta izin audio. Aplikasi terbuka di tab Musik dan tab File menampilkan ajakan memberi izin.
  - Jika Android tidak mau menampilkan dialog izin lagi, layar menjelaskannya dan tombol membuka setelan aplikasi.
  - Izin notifikasi diminta saat lagu pertama diputar, bukan di awal.
- **Penerimaan:**
  - AC-01-1: setelah izin diberikan di layar sistem lalu kembali, aplikasi langsung masuk Beranda.
  - AC-01-2: jika izin ditolak, layar tetap menampilkan tombol "Beri izin file" dan aplikasi tidak berhenti.
  - AC-01-3: jika izin dicabut saat aplikasi berjalan, tab File menampilkan ajakan izin.

### FR-02 Beranda dengan rak penyimpanan
- **Aturan:** Beranda merangkum seluruh aplikasi. Isi berurutan: sisa ruang, rak, baris "bisa dikosongkan", musik, 4 file terbaru, fitur utama (Equalizer, Kecilkan file, Kirim file, Terkunci), tempat (Internal, Kartu SD, Google Drive, Immich, Sampah), terakhir dibuka (5 file, sisanya sampai 20 lewat "Tampilkan lainnya"). Hitungan jenis ada di §7.1.
- **Penerimaan:**
  - AC-02-1: jumlah semua punggung sama dengan ruang terpakai, selisih maksimal 0,1 GB.
  - AC-02-2: mengetuk punggung Musik membuka tab Musik; Foto, Video, Dokumen, dan Lainnya membuka daftar jenis itu; Aplikasi membuka pengaturan penyimpanan sistem.
  - AC-02-3: tanpa kartu SD, kotak Kartu SD tidak ditampilkan.
  - AC-02-4: Google Drive dan Immich yang belum terhubung tampil dengan keterangan "Hubungkan" dan membuka halaman pengaturannya.
  - AC-02-5: kartu Terkunci membuka folder terkunci.
  - AC-02-6: kartu Equalizer menggambar kelima nada yang sedang dipakai, menyebut "Mati", nama pilihannya, atau "Atur sendiri", dan membuka pengaturannya.
  - AC-02-7: kartu musik memakai sampul dan warna lagu yang ada di pemutar, atau lagu yang terakhir didengar. Tombolnya melanjutkan atau menjeda lagu itu, dan mengacak semua lagu. Mengetuk kartunya membuka tab Musik. Tanpa lagu, kartunya tidak ada.
  - AC-02-8: hanya 5 file terakhir yang tampil sampai pengguna meminta sisanya.
  - AC-02-9: kartu "Kecilkan file" membuka daftar file yang bisa dikecilkan, dan "Kirim file" daftar semua file dari yang terbaru. Di sana satu ketukan memilih, dan dok berisi tombolnya.
  - AC-02-10: "File terbaru" menampilkan 4 file yang paling akhir masuk ke HP, terbaru dulu. Yang dihitung waktu file itu tiba, bukan tanggal filenya, jadi file lama yang baru disalin tetap terhitung baru, juga sebelum Android memindainya. Ganti nama atau pindah lewat utiefile tidak menjadikannya baru. File yang datang dalam 10 menit yang sama diurutkan menurut tanggal filenya. Isinya ikut berubah tanpa membuka ulang aplikasi.
  - AC-02-11: folder, file tersembunyi, file kosong, unduhan yang belum selesai, dan file milik aplikasi (`Android/data`, `Android/obb`, basis data di `Android/media`) tidak ikut.
  - AC-02-12: mengetuk sebuah file terbaru membuka foldernya dan menyorot file itu, bukan membuka filenya. Menekan lama gambar membuka pratinjau.
  - AC-02-13: dari folder yang dibuka lewat Beranda, tab Beranda kembali ke Beranda, dan tab File kembali ke folder yang terakhir dibuka.

### FR-03 Jelajah folder
- **Aturan:** folder selalu di atas file; urut nama, tanggal, ukuran, atau jenis, naik atau turun, diingat per folder; tampilan daftar atau kisi; file berawalan titik tersembunyi secara bawaan; jejak lokasi bisa diketuk; tombol kembali naik satu folder. Urutan nama memakai angka alami.
- **Penerimaan:**
  - AC-03-1: `file2.txt` tampil sebelum `file10.txt`.
  - AC-03-2: kembali ke folder induk memulihkan posisi gulir semula.
  - AC-03-3: folder kosong menampilkan pesan dan cara mengisinya.
  - AC-03-4: file yang ditambah aplikasi lain muncul ≤ 2 detik tanpa memuat ulang manual.
  - AC-03-5: selama daftar berada di atas, file baru yang urutannya paling depan langsung terlihat. Yang sedang membaca lebih jauh ke bawah tidak dipindahkan.
  - AC-03-6: judul besar mengecil ke baris atas saat daftar digulir, dan kembali di atas.
  - AC-03-7: setiap file punya ikon menurut jenisnya, dengan tanda dan ekstensinya; folder berbentuk map. Foto dan video di HP memakai thumbnail.

### FR-04 Pilih dan operasi file
- **Aturan:**
  - Memilih: ketuk ikon file, atau tekan lama barisnya (kecuali gambar, lihat FR-24). Seret setelah tekan lama untuk memilih rentang.
  - Operasi: salin, pindah, ganti nama, hapus, buat folder, buat file teks.
  - Salin dan pindah berjalan di latar belakang dengan progres dan tombol batal. Aturan bentrok ada di §7.2.
- **Penerimaan:**
  - AC-04-1: membatalkan salinan tidak meninggalkan file setengah jadi di tujuan.
  - AC-04-2: jika ruang tidak cukup, operasi ditolak sebelum mulai dan menyebut kekurangannya.
  - AC-04-3: menyalin folder ke dalam dirinya sendiri ditolak dengan pesan.
  - AC-04-4: pindah ke penyimpanan lain hanya menghapus sumber setelah ukuran salinan cocok.
  - AC-04-5: operasi tetap berjalan saat aplikasi ditutup dari layar.

### FR-05 Sampah
- **Aturan:** hapus memindahkan ke Sampah selama 30 hari, lalu dihapus permanen. Ada "Urungkan" selama 6 detik. Hapus permanen selalu minta konfirmasi.
- **Penerimaan:**
  - AC-05-1: memulihkan file mengembalikannya ke folder asal, dan folder asal dibuat ulang jika sudah tidak ada.
  - AC-05-2: file berumur 31 hari di Sampah terhapus saat aplikasi dibuka.
  - AC-05-3: jika nama asal sudah terpakai saat pemulihan, berlaku aturan "Simpan keduanya".

### FR-06 Pencarian gabungan
- **Aturan:** satu kolom untuk lagu dan file; hasil dikelompokkan; tidak peka huruf besar dan tanda aksen; saringan Semua, Musik, Foto, Dokumen.
- **Penerimaan:**
  - AC-06-1: hasil muncul ≤ 300 ms setelah berhenti mengetik pada 50.000 file.
  - AC-06-2: lagu ditemukan lewat judul, artis, album, atau nama file.

### FR-07 Buka, info, dan bagikan file
- **Penerimaan:**
  - AC-07-1: mengetuk file yang tidak dibuka utiefile sendiri, misalnya DOCX, membuka pemilih aplikasi sistem; tanpa aplikasi yang cocok, muncul pesan yang menyebut jenis filenya.
  - AC-07-2: membagikan 3 file mengirim ketiganya dalam satu lembar bagikan sistem.
  - AC-07-3: info file menampilkan ukuran, lokasi, tanggal ubah, dan jenis.

### FR-08 ZIP
Dihapus di 0.0.4 atas permintaan pemilik (ADR-059). File ZIP dibuka di aplikasi lain, seperti file lain (FR-07).

### FR-09 Bersihkan penyimpanan
- **Aturan:** empat kelompok: file besar (> 200 MB), duplikat, installer lama (APK dengan versi sama atau lebih lama dari yang terpasang), Sampah. Tidak ada yang dipilih otomatis.
- **Penerimaan:**
  - AC-09-1: duplikat hanya dilaporkan jika ukuran dan SHA-256 sama.
  - AC-09-2: aplikasi tidak pernah mengizinkan semua salinan dari satu kelompok duplikat dipilih sekaligus.

### FR-10 Pustaka musik
- **Aturan:** tab Lagu, Album, Artis, Folder, Playlist. Sumber: MediaStore. Audio di bawah 30 detik dilewati (bisa dimatikan). Tag kosong ditampilkan sebagai nama file dan "Artis tidak dikenal".
- **Penerimaan:**
  - AC-10-1: lagu baru di folder mana pun muncul di pustaka ≤ 10 detik setelah aplikasi dibuka.
  - AC-10-2: MP3, M4A, AAC, FLAC, OGG, OPUS, dan WAV bisa diputar.

### FR-11 Pemutaran latar belakang
- **Penerimaan:**
  - AC-11-1: musik tetap berjalan saat layar mati dan saat aplikasi dikeluarkan dari daftar terkini selama sedang memutar.
  - AC-11-2: notifikasi dan layar kunci punya putar/jeda, sebelumnya, berikutnya, dan bilah posisi.
  - AC-11-3: headset dicabut atau Bluetooth terputus membuat musik dijeda.
  - AC-11-4: panggilan masuk menjeda, dan musik lanjut setelah panggilan selesai.
  - AC-11-5: membuka ulang aplikasi memulihkan antrean, lagu, dan posisi terakhir dalam keadaan jeda.

### FR-12 Layar pemutar dan antrean
- **Aturan:** kontrol utama di separuh bawah layar; sampul dengan punggung lagu berikutnya di sisi kanan; bilah gelombang bisa digeser; warna layar dari sampul (§7.4); acak dan ulangi (mati, semua, satu).
- **Penerimaan:**
  - AC-12-1: menggeser sampul ke kiri atau kanan berpindah lagu.
  - AC-12-2: urutan antrean bisa diubah dengan seret, dan lagu bisa dikeluarkan dengan geser.
  - AC-12-3: sebelum gelombang selesai dihitung, bilah rata tampil dan tetap bisa digeser.

### FR-13 Jembatan file dan musik
- **Penerimaan:**
  - AC-13-1: folder berisi minimal satu audio menampilkan "Putar folder ini"; antrean mengikuti urutan folder.
  - AC-13-2: mengetuk satu lagu di folder menjadikan semua audio di folder itu antrean, mulai dari lagu tersebut.
  - AC-13-3: "Buka lokasi file" di pemutar membuka foldernya dengan file itu disorot.
  - AC-13-4: mengganti nama atau memindahkan lagu yang sedang diputar tidak menghentikan pemutaran.
  - AC-13-5: menghapus lagu yang sedang diputar melompat ke lagu berikutnya.
  - AC-13-6: utiefile muncul sebagai pilihan saat aplikasi lain membuka file audio.

### FR-14 Playlist dan Disukai
- **Penerimaan:**
  - AC-14-1: playlist bisa dibuat, diganti nama, dihapus, dan diurutkan ulang.
  - AC-14-2: lagu yang filenya dipindah lewat utiefile tetap ada di playlist.

### FR-15 Lirik lokal
- **Penerimaan:**
  - AC-15-1: `Lagu.lrc` di folder yang sama dengan `Lagu.mp3` tampil dan mengikuti waktu.
  - AC-15-2: tanpa lirik, layar menjelaskan cara menaruh file `.lrc`.

### FR-16 Pengatur waktu tidur
- **Penerimaan:**
  - AC-16-1: pilihan 15, 30, 45, 60 menit, dan "akhir lagu ini"; musik mengecil 5 detik lalu dijeda.

### FR-17 Pengaturan dan tema
- **Penerimaan:**
  - AC-17-1: tema Terang, Gelap, dan Ikut sistem berlaku langsung tanpa membuka ulang. Latar tema gelap selalu `#000000`.
  - AC-17-2: semua sakelar pada mockup Pengaturan tersimpan setelah aplikasi ditutup.

### FR-18 Google Drive
- **Aturan:**
  - Masuk memakai akun Google di HP. Satu akun di v1.
  - Drive dibuka di layar File yang sama, dengan jejak lokasi "Google Drive".
  - Bisa: jelajah, cari di Drive, unduh, unggah, buat folder, ganti nama, dan hapus ke Sampah Drive. Salin dari HP ke Drive dan sebaliknya memakai lembar operasi dan aturan bentrok yang sama (§7.2).
  - Dokumen Google (Docs, Sheets, Slides) diunduh sebagai PDF.
  - Audio di Drive bisa diputar langsung tanpa diunduh penuh.
- **Penerimaan:**
  - AC-18-1: setelah masuk, isi folder utama Drive tampil, dan folder berisi lebih dari 100 file termuat seluruhnya saat digulir.
  - AC-18-2: unggahan yang terputus melanjutkan dari bagian terakhir, bukan dari awal.
  - AC-18-3: tanpa internet, folder yang pernah dibuka tetap tampil dengan keterangan "Terakhir diperbarui ...".
  - AC-18-4: "Putuskan" mencabut izin di Google dan menghapus data Drive dari HP.
  - AC-18-5: izin yang kedaluwarsa menampilkan "Masuk lagi" dan tidak menghapus daftar yang sedang tampil.
  - AC-18-7: masuk yang gagal menyebut sebabnya: belum didaftarkan, Drive API belum dinyalakan, tidak ada internet, atau layar Google ditutup. Selain itu kode dari Google ditampilkan. Tombol "Buka panduan" selalu ada.

### FR-19 Immich: lihat, unduh, unggah
- **Aturan:**
  - Dua tab: Foto (dikelompokkan per bulan) dan Album.
  - Bisa: lihat foto dan video, unduh yang asli ke HP, unggah foto dan video terpilih dari layar File, dan pilih album tujuan.
  - Menghapus dari Immich tidak ada di v1.
- **Penerimaan:**
  - AC-19-1: pustaka berisi 20.000 foto bisa digulir tanpa memuat semuanya di awal.
  - AC-19-2: mengunggah foto yang sudah ada di server tidak membuat salinan ganda dan dilaporkan sebagai "Sudah ada".
  - AC-19-3: "Hanya lewat Wi-Fi" menahan unggahan di data seluler sampai Wi-Fi tersedia.
  - AC-19-4: berjalan dengan server Immich 2.7 sampai 4.0.

### FR-20 Sambungan Immich dan Tailscale
- **Aturan:** halaman "Immich" di Pengaturan berisi, berurutan:
  1. Status: alamat yang sedang dipakai dan waktu jawab, atau sebab gagal (§7.5).
  2. Alamat Tailscale, contoh `http://nas.tailnet-kamu.ts.net:2283` atau `http://100.101.102.103:2283`.
  3. Alamat rumah (opsional), contoh `http://192.168.1.10:2283`.
  4. Kunci API, dengan petunjuk izin yang perlu dicentang di Immich.
  5. Bagian Tailscale: status terpasang dan tersambung, tombol "Sambungkan" dan "Buka Tailscale", sakelar "Sambungkan Tailscale otomatis".
  6. Unggah: "Hanya lewat Wi-Fi" dan album tujuan.
  7. "Uji sambungan" dan "Putuskan".
- **Penerimaan:**
  - AC-20-1: dengan dua alamat terisi, utiefile memakai aturan §7.5 dan pindah alamat sendiri saat jaringan berubah.
  - AC-20-2: Tailscale mati dan sakelar otomatis hidup: utiefile meminta Tailscale tersambung, lalu mencoba lagi sampai 15 detik.
  - AC-20-3: setiap sebab gagal di §7.5 menampilkan teks dan tombol yang berbeda.
  - AC-20-4: alamat `http://` ke server di luar jaringan pribadi ditolak saat disimpan (§7.6).
  - AC-20-5: kunci API tidak pernah tampil utuh setelah disimpan dan tidak ada di log.

### FR-21 Suara: equalizer dan volume rata
- **Aturan:**
  - Lima pita: 60 Hz, 230 Hz, 910 Hz, 3,6 kHz, 14 kHz, masing-masing -12 sampai +12 dB, langkah 1 dB. Preset: Datar, Bass, Vokal, Treble, Rock, Akustik.
  - Dibuka dari pemutar (lembar) dan Pengaturan (halaman). Berlaku langsung saat lagu berjalan.
  - Volume rata memakai tag ReplayGain (`REPLAYGAIN_TRACK_GAIN`, lalu `REPLAYGAIN_ALBUM_GAIN`, atau `R128_TRACK_GAIN`). Lagu tanpa tag tidak diubah.
- **Penerimaan:**
  - AC-21-1: menaikkan pita 60 Hz sebesar 6 dB membuat nada 60 Hz lebih keras daripada nada 3,6 kHz sebesar 5 sampai 7 dB, tanpa sampel yang terpotong.
  - AC-21-2: dengan semuanya mati, suara keluar sama persis bit demi bit.
  - AC-21-3: lagu bertag -6 dB keluar 6 dB lebih pelan sejak sampel pertamanya; tag positif tidak pernah melewati puncak lagu.
  - AC-21-4: pilihan tersimpan setelah aplikasi ditutup.

### FR-22 Kirim lewat Wi-Fi
- **Aturan:**
  - Dari menu "Lainnya" pada file dan folder terpilih. Layar menampilkan kode QR dan alamat `http://<ip>:<port>/<kode>/`. Penerima cukup memakai browser di jaringan yang sama atau di hotspot HP ini.
  - Server hidup hanya selama layar kirim terbuka. Kode acak baru tiap kali.
  - Folder dikirim sebagai ZIP yang dibuat sambil jalan. Lebih dari satu item: ada "Unduh semua".
- **Penerimaan:**
  - AC-22-1: tanpa kode yang benar, semua alamat menjawab 404 dan tidak ada file yang terbaca.
  - AC-22-2: jalur dari permintaan tidak pernah dipakai untuk mencari file; hanya nomor urut dari daftar yang dikirim.
  - AC-22-3: unduhan yang terputus bisa dilanjutkan (`Range`).
  - AC-22-4: kode QR terbaca pembaca QR umum untuk alamat sampai 100 huruf.
  - AC-22-5: keluar dari layar memutus semua sambungan.
  - AC-22-6: tanpa Wi-Fi atau hotspot, layar menjelaskannya dan lanjut sendiri begitu ada.

### FR-23 Folder terkunci
- **Aturan:**
  - File dikunci dari menu "Lainnya". Isinya dienkripsi, lalu file aslinya dihapus setelah salinan terkuncinya dibaca ulang dan cocok.
  - Dibuka dengan sidik jari, wajah, atau PIN HP. Kata sandi (minimal 8 huruf) dibuat di awal dan selalu bisa membuka, juga setelah aplikasi dipasang ulang.
  - Terkunci lagi saat keluar dari layarnya, atau 60 detik setelah aplikasi ditinggalkan.
  - Bisa: lihat foto di dalam aplikasi, buka file lain di aplikasi lain lewat salinan sementara, kembalikan, hapus permanen, ganti kata sandi, buat cadangan, pulihkan cadangan.
- **Penerimaan:**
  - AC-23-1: nama, isi, dan folder asal tidak terbaca dari berkas terkunci tanpa kunci.
  - AC-23-2: berkas yang diubah satu byte atau dipotong ditolak, tidak pernah dikembalikan setengah.
  - AC-23-3: gagal atau batal di tengah jalan: file asli tetap ada, tanpa sisa.
  - AC-23-4: dikembalikan ke folder asal dengan nama, isi, dan tanggal yang sama; nama yang sudah terpakai mengikuti §7.2.
  - AC-23-5: kata sandi salah ditolak; mengganti kata sandi tidak menulis ulang isinya.
  - AC-23-6: cadangan bisa dipulihkan di HP lain dengan kata sandinya.
  - AC-23-7: layar tidak bisa difoto dan tidak tampil di daftar aplikasi terkini.

### FR-24 Lihat gambar sekilas
- **Aturan:**
  - Tekan lama sebuah gambar (jenis `foto`, §7.1) di folder, daftar per jenis, pencarian, duplikat, atau "Terakhir dibuka" menampilkannya besar di atas aplikasi. Hanya file di HP: gambar di Drive dan folder terkunci harus diambil dulu.
  - Dari sana: cubit atau ketuk dua kali untuk memperbesar, Buka, Bagikan, Pilih. Ketukan, atau tombol kembali, menutupnya.
  - Selagi memilih, tekan lama pada gambar tetap memilih seperti file lain.
- **Penerimaan:**
  - AC-24-1: tekan lama pada gambar menampilkannya dan tidak memilih apa pun, juga kalau jarinya lanjut bergeser.
  - AC-24-2: "Pilih" menutup pratinjau dan memulai pilihan dengan gambar itu.
  - AC-24-3: pembaca layar mendapat dua aksi: "Lihat sekilas" dan "Pilih".
  - AC-24-4: gambar yang tidak bisa dibaca menampilkan pesan, dan masih bisa dibuka di aplikasi lain.

### FR-25 Pembaca PDF
Dihapus di 0.0.4 atas permintaan pemilik (ADR-059). PDF dibuka di aplikasi lain (FR-07).

### FR-26 Gerak
- **Aturan:** DESIGN §2.4.
- **Penerimaan:**
  - AC-26-1: folder membesar dari tempat jari mengetuk, dan saat kembali mengecil ke tempat yang sama. Berpindah tab hanya memudar.
  - AC-26-2: rak di Beranda naik satu per satu sekali saja setiap aplikasi dibuka.
  - AC-26-3: dengan animasi Android dimatikan semuanya langsung di tempat.
  - AC-26-4: tombol dan kartu mengecil sedikit selama ditekan dan kembali setelah dilepas.
  - AC-26-5: yang datang dan pergi (isi daftar, tab, pemutar mini, bilah aksi, tanda centang) berganti dengan memudar, tidak melompat.

### FR-27 PDF ke Word dan sebaliknya
Dihapus di 0.0.4 atas permintaan pemilik (ADR-059). Tidak pernah masuk versi yang dirilis.

### FR-28 Kecilkan file
- **Aturan:**
  - Gambar (JPG, PNG, WebP, HEIC, BMP), PDF, dan Office (`docx`, `xlsx`, `pptx`, dan versi makronya).
  - Tiga tingkat. Sisi terpanjang gambar dan mutunya: Ringan 3.000 px dan 85, Sedang 2.000 px dan 80, Kuat 1.280 px dan 70. Gambar di dalam dokumen: 2.200 dan 80, 1.600 dan 70, 1.100 dan 55. Gambar tidak pernah diperbesar.
  - Foto disimpan sebagai JPG dengan tanggal, lokasi, dan data kameranya. Gambar yang tembus pandang disimpan sebagai WebP.
  - Di dokumen hanya gambarnya yang diubah. Tulisan, tata letak, dan tautan tetap.
  - Bawaan: file baru bernama "nama (kecil)". Dengan "Ganti file aslinya", hasilnya memakai nama aslinya dan file asli pindah ke Sampah.
  - Hasil yang tidak lebih kecil dari 95% aslinya dibuang, dan file aslinya dibiarkan.
  - Dibuka dari kartu di Beranda, dari "Lainnya" di menu file, dan dari pratinjau gambar. Beberapa file bisa sekaligus.
  - Tidak ada: video, musik, dan ZIP.
- **Penerimaan:**
  - AC-28-1: foto lebih kecil, berdiri tegak, dan tanggalnya tetap.
  - AC-28-2: yang tembus pandang tetap tembus pandang; gambar bergerak ditolak dengan alasannya.
  - AC-28-3: teks, jumlah halaman, dan urutan halaman PDF tidak berubah.
  - AC-28-4: dokumen bertanda tangan digital ditolak, karena tanda tangannya akan batal. Yang terkunci atau rusak punya pesan sendiri, dan tidak menghentikan file lain.
  - AC-28-5: gambar di Office mengecil dan semua yang merujuknya ikut.
  - AC-28-6: salinannya berdiri di sebelah aslinya, dengan tanggal yang sama.
  - AC-28-7: "Ganti file aslinya" menaruh yang asli di Sampah.
  - AC-28-8: file yang memang sudah kecil tidak disentuh.
  - AC-28-9: membatalkan tidak meninggalkan file setengah jadi.

## 7. Aturan (acuan utama)

### 7.1 Hitungan jenis file
```
terpakai   = total - bebas                (StorageStatsManager, sama dengan pengaturan Android)
foto, video, musik = jumlah ukuran MediaStore per jenis
dokumen    = pdf doc docx xls xlsx ppt pptx txt md csv epub odt ods
lainnya    = file lain yang terbaca
aplikasi   = terpakai - (foto + video + musik + dokumen + lainnya)   // termasuk sistem, minimal 0
```
Contoh: terpakai 84,2 GB; file terbaca 31,4 + 24,8 + 9,6 + 2,1 + 3,6 = 71,5 GB; aplikasi = 12,7 GB.
1 GB = 1.000.000.000 byte, sama dengan pengaturan Android.

### 7.2 Bentrok nama
| Pilihan | Hasil |
|---|---|
| Simpan keduanya (bawaan) | `Nama (1).ext`, lalu `(2)`, dan seterusnya |
| Timpa yang lama | File lama masuk Sampah, baru diganti |
| Lewati | File sumber tidak disentuh |

Folder dengan nama sama digabung, lalu aturan berlaku per file di dalamnya. "Terapkan ke semua" berlaku sampai operasi itu selesai.

### 7.3 Status operasi
| Dari | Ke | Pemicu |
|---|---|---|
| Menunggu | Berjalan | giliran tiba (satu operasi sekaligus) |
| Berjalan | Perlu jawaban | bentrok nama |
| Perlu jawaban | Berjalan | pengguna memilih |
| Berjalan | Selesai, Gagal, Dibatalkan | akhir operasi |

### 7.4 Warna pemutar
1. Ambil warna dominan sampul, lalu gelapkan sampai kontras dengan putih ≥ 7:1. Hasilnya latar.
2. Aksen: warna paling cerah dari sampul, terangkan sampai kontras dengan latar ≥ 4,5:1.
3. "Warna ikut sampul" mati: latar `#0C3E9C`, aksen `#FFB930` (kontras 5,60:1). Lagu tanpa sampul memakai warna sampul gambarnya (ADR-021).

### 7.5 Memilih alamat Immich
```
1. ada alamat Tailscale -> GET {alamat}/api/server/ping, batas 4 detik. Jawaban {"res":"pong"} -> pakai.
2. gagal, ada alamat rumah, dan sedang di Wi-Fi atau kabel -> uji sama, batas 1,5 detik. Berhasil -> pakai.
3. masih gagal, Tailscale terpasang, VPN tidak aktif, sakelar otomatis hidup
   -> kirim CONNECT_VPN ke Tailscale, ulangi langkah 1 tiap 1 detik sampai 15 detik.
4. gagal -> tampilkan sebab.
Dihitung ulang saat jaringan berubah, atau saat permintaan gagal tersambung.
```
Tailscale didahulukan karena jalurnya terenkripsi dan identitas servernya terjamin. Di rumah pun Tailscale menyambung langsung antarperangkat.

| Sebab | Teks | Tombol |
|---|---|---|
| Tailscale belum terpasang | Alamat ini butuh aplikasi Tailscale. | Pasang Tailscale |
| VPN tidak aktif | Tailscale sedang mati. | Sambungkan |
| Server tidak menjawab | Tailscale tersambung, tapi server tidak menjawab. Cek apakah server menyala. | Coba lagi |
| Bukan Immich | Ada yang menjawab di alamat ini, tapi bukan Immich. Cek port-nya. | Ubah alamat |
| Kunci ditolak (401) | Kunci API ditolak. Buat kunci baru di Immich. | Ganti kunci |
| Izin kurang (403) | Kunci API belum punya izin %s. | Lihat petunjuk |

### 7.6 Alamat `http://` yang boleh dipakai
`https://` selalu boleh. `http://` hanya untuk: `10/8`, `172.16/12`, `192.168/16`, `100.64/10` (Tailscale), `fd00::/8`, `fe80::/10`, `*.ts.net`, `*.local`, dan nama tanpa titik (MagicDNS). Selain itu: "Alamat di internet harus memakai https."

## 8. Kebutuhan non-fungsional
- Android 8.0 (API 26) ke atas; HP potret 360 dp ke atas; lanskap dan tablet tidak rusak, tetapi belum dirancang khusus.
- Aksesibilitas: kontras teks ≥ 4,5:1, area sentuh ≥ 48 dp (kecuali punggung rak, lihat `docs/DESIGN.md` §6), berfungsi dengan TalkBack dan ukuran huruf 200%.
- Bahasa UI: Indonesia, semua teks di `strings.xml`.
- Privasi dan keamanan: `docs/SECURITY.md`.

## 9. Asumsi
Dicatat di `docs/DECISIONS.md`.
