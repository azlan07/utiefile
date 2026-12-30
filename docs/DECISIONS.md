# Decisions: utiefile

Hanya ditambah, tidak ditulis ulang. Status: `Accepted`, `Proposed` (menunggu G0), `Assumed`, `Superseded`.

## Approaches
| Pilihan | Untung | Rugi | Hasil |
|---|---|---|---|
| Kotlin + Jetpack Compose | Gerak pegas dan bentuk berubah mudah dibuat, kode lebih sedikit | APK beberapa MB lebih besar, perlu profil supaya buka cepat | **Dipilih** |
| Kotlin + XML Views | APK terkecil | Gerak dan tema khusus jauh lebih banyak kode | Ditolak |
| Flutter atau React Native | Lintas platform | Bukan Kotlin, lebih berat, akses file tetap butuh kode native | Ditolak, pemilik meminta Kotlin |

## ADR log
| ID | Keputusan | Status | Alasan |
|---|---|---|---|
| ADR-001 | Kotlin | Accepted | Permintaan pemilik |
| ADR-002 | Jetpack Compose, satu modul, tanpa framework DI | Accepted | Lihat Approaches |
| ADR-003 | Konsep visual "Rak" | Accepted | Menyatukan file dan musik, lihat `docs/RESEARCH.md` |
| ADR-004 | Tanpa izin internet | Superseded oleh ADR-007 | Aplikasi memegang akses ke semua file; ini jaminan privasi yang bisa dicek |
| ADR-005 | Hapus lewat Sampah milik Rak | Accepted | Sampah sistem tidak mencakup semua jenis file dan Android lama |
| ADR-006 | Token warna sendiri, bukan warna dinamis dari wallpaper | Accepted | Warna di Rak berarti jenis file, jadi harus tetap |
| ADR-007 | Internet dipakai hanya untuk Google Drive dan Immich | Accepted | Permintaan pemilik 2026-12-24. Batasnya di SECURITY §5 |
| ADR-008 | Tailscale lewat aplikasi resminya, bukan mesin tertanam | Accepted | Android hanya mengizinkan satu VPN; aplikasi Tailscale menyediakan intent untuk menyambung; APK tetap kecil |
| ADR-009 | Drive memakai cakupan penuh lewat proyek Google Cloud pemilik, tipe Personal | Accepted | `drive.file` tidak bisa menampilkan file yang sudah ada |
| ADR-010 | APK uji memakai `id.rak.app.debug` dengan kunci debug tetap | Accepted | APK uji bisa saling menimpa dan terpasang berdampingan dengan versi rilis |
| ADR-011 | APK yang dikirim ke pemilik memakai jenis build `preview`: R8 seperti rilis, `applicationId` dan kunci sama dengan debug | Accepted | Compose di APK debug jauh lebih lambat, jadi kehalusan gerak tidak bisa dinilai dari sana |
| ADR-012 | Di teks lebih dari 130%, ikon dok pindah ke atas labelnya; teks di punggung rak berhenti membesar di 115% | Accepted | Semua label tetap terlihat tanpa digulir; TalkBack membaca teks penuh |
| ADR-013 | Pengaturan yang gagal disimpan tidak menghentikan aplikasi | Accepted | Penyimpanan penuh adalah keadaan biasa untuk file manager. Layar menjelaskan sebabnya |
| ADR-014 | File setengah jadi ditulis di `.RakTrash/parts`, bukan di sebelah tujuan | Accepted | Folder pengguna tidak pernah berisi file aneh, nama panjang tetap muat, dan sisa setelah aplikasi mati cukup dibersihkan di satu tempat |
| ADR-015 | Pembersihan Sampah harian memakai `JobScheduler`, bukan WorkManager | Accepted | Hasilnya sama tanpa dependensi dan izin tambahan. Setelah HP dihidupkan ulang, jadwalnya aktif lagi saat Rak dibuka; pembersihan juga selalu jalan saat dibuka |
| ADR-016 | Tujuan salin dan pindah dipilih dengan membuka foldernya, lalu "Salin ke sini" di dok | Accepted | Memakai layar yang sudah dikenal, termasuk membuat folder baru di jalan |
| ADR-017 | File yang bentrok dengan folder (atau sebaliknya) selalu disimpan keduanya | Accepted | "Timpa" akan membuang seluruh isi folder |
| ADR-018 | Acak menata ulang antrean, bukan urutan tersembunyi di ExoPlayer | Accepted | Yang tampil di lembar antrean sama dengan yang akan diputar, dan bisa diseret |
| ADR-019 | Pemutar mengenal entri antrean, bukan file. Filenya dicari saat dibuka | Accepted | Lagu yang sedang diputar bisa diganti nama atau dipindah tanpa jeda |
| ADR-020 | Warna sampul dipilih kode sendiri, tanpa `palette-ktx` | Accepted | Bisa diuji tanpa Android, satu dependensi kurang, dan kontras dijamin sejak awal |
| ADR-021 | Lagu tanpa sampul mendapat sampul gambar (25 macam, tetap per album), dan warna pemutar mengikutinya | Accepted | Pustaka tanpa gambar tetap punya wajah, sama seperti di mockup. Dengan "Warna ikut sampul" mati dipakai warna bawaan PRD §7.4 |
| ADR-022 | `ACCESS_NETWORK_STATE` yang dibawa Media3 dibuang dari manifest sampai fase 5 | Accepted | Rak belum memakai jaringan; daftar izin tetap jujur |
| ADR-023 | Semua layar yang melihat seluruh HP memakai satu katalog: indeks Android dulu, lalu penelusuran folder yang mengoreksinya | Accepted | Hasil langsung tampil, tetapi tetap benar untuk file yang belum diindeks. Katalog dibuang dari memori 30 detik setelah tidak dipakai |
| ADR-024 | Angka di punggung rak selalu GB, file APK dihitung sebagai "Aplikasi", isi Sampah sebagai "Lainnya" | Accepted | Angka yang berdampingan harus sebanding, dan jumlahnya harus sama dengan ruang terpakai |
| ADR-025 | ZIP diekstrak ke folder baru di sebelahnya, ZIP baru dibuat di sebelah file pertama, tidak pernah menimpa | Superseded oleh ADR-059 | Aturan yang sama dengan operasi lain: file pengguna tidak pernah hilang. File di dalam ZIP dibuka setelah diekstrak |
| ADR-026 | Duplikat baru boleh dihapus setelah satu salinannya dicek ulang masih utuh di penyimpanan | Accepted | Daftar bisa sudah basi beberapa menit |
| ADR-027 | Dengan "Pakai Sampah" mati, hapus selalu bertanya dulu, dan tetap lewat Sampah sebelum dihapus permanen | Accepted | Aturan folder sistem tetap berlaku, dan hapus yang terputus masih bisa dipulihkan |
| ADR-028 | Satu lagu hanya sekali di tiap playlist, dan nama playlist tidak boleh kembar | Accepted | Menambah folder dua kali tidak menggandakan isinya |
| ADR-029 | Lirik tampil di tempat sampul, bukan layar sendiri | Accepted | Tombol putar dan gelombang tetap terjangkau |
| ADR-030 | Layar Drive dan Immich berada di tab Beranda, dengan rute sendiri (`drive?id=`) | Accepted | Keduanya dibuka dari kotak di Beranda; tab File tetap untuk HP. Layar foldernya sama |
| ADR-031 | Memindahkan dari HP ke Drive berarti mengunggah; file asli tetap di HP. Begitu pula sebaliknya | Accepted | File pengguna tidak pernah hilang. Menghapus aslinya tetap keputusan pemilik |
| ADR-032 | Unduhan yang terputus karena Android menutup Rak mulai lagi per file; unggahan lanjut dari byte terakhir | Accepted | Sisa file setengah jadi selalu dibersihkan saat Rak dibuka (ADR-014) |
| ADR-033 | Pintasan di Drive diganti nama dan dihapus sebagai pintasan, isinya diambil dari tujuannya | Accepted | Menghapus pintasan tidak boleh menghapus folder aslinya |
| ADR-034 | Uji jaringan memakai server HTTP kecil buatan sendiri | Accepted | Bisa memutus sambungan di byte mana pun, tanpa dependensi baru |
| ADR-035 | Cek "sudah ada" di Immich memakai SHA-1 sebelum mengirim | Accepted | Foto yang sudah ada tidak memakai kuota |
| ADR-036 | `TransferJob` memakai `JobScheduler` untuk melanjutkan transfer saat jaringan kembali | Accepted | Sama dengan ADR-015, tanpa WorkManager |
| ADR-037 | Animasi sistem dimatikan: semua perpindahan langsung ke keadaan akhir, tanpa pudar 100 ms | Accepted | Itu yang diminta pengaturan Android, dan Compose melakukannya sendiri untuk semua komponen |
| ADR-038 | Pilihan file dan bilah bawah tidak membangun ulang daftar: baris menerima fungsi tetap (`latest`), layar hanya menerima bagian keadaan yang dipakainya | Accepted | Kemajuan salin datang 10 kali per detik; uji `composedDuring` menjaganya |
| ADR-039 | Kunci rilis: RSA 4096, berlaku 50 tahun, dibaca dari `keystore.properties` di luar git. Tanpa file itu APK rilis tidak bertanda tangan | Accepted | Siapa pun bisa membangun, hanya pemilik yang bisa merilis |
| ADR-040 | Profil awal direkam di emulator dari APK tanpa R8 (`-Pprofile`, `scripts/baseline-profile.sh`), bukan modul Macrobenchmark | Accepted | Tidak menambah modul dan dependensi. Direkam ulang saat alur buka berubah besar |
| ADR-041 | `CloudHttp.call` membaca jawaban server di thread I/O lalu menutupnya; pemanggil memberi fungsi pembaca | Accepted | Pada server yang lambat, isi jawaban sempat dibaca di thread layar dan Android menutup Rak. Kini tidak ada pemanggil yang bisa salah |
| ADR-042 | Nama yang terlihat menjadi utiefile, dibuat oleh utiedev, versi 0.0.1 beta. `applicationId` (`id.rak.app`), nama paket, dan `.RakTrash` tetap; `versionCode` naik ke 2 | Accepted | Permintaan pemilik 2026-12-27. Dengan begitu APK baru menimpa 1.0.0 tanpa kehilangan data, dan pendaftaran Google Cloud tetap berlaku |
| ADR-043 | Equalizer dihitung sendiri (`SoundProcessor`), bukan `android.media.audiofx.Equalizer` | Accepted | Pita dan hasilnya sama di semua HP, bisa diuji per sampel, dan volume bisa diturunkan dulu supaya tidak pecah |
| ADR-044 | Kirim lewat Wi-Fi memakai server HTTP kecil buatan sendiri di atas `ServerSocket`, tanpa enkripsi | Accepted | Penerima cukup punya browser. HTTPS dengan sertifikat buatan sendiri hanya menampilkan peringatan yang menakutkan. Batasnya di SECURITY §6 |
| ADR-045 | Kode QR dibuat sendiri (`QrCode`, mode byte, versi 1 sampai 10) | Accepted | Tanpa dependensi baru. 213 panjang teks dibaca kembali oleh zxing-cpp 3.2.2, dan hasilnya dikunci di `QrCodeTest` |
| ADR-046 | Folder terkunci selalu punya kata sandi. Kunci layar HP hanya jalan pintas yang boleh dimatikan | Accepted | Kunci di Android Keystore hilang saat aplikasi dihapus atau kunci layar diganti; dengan kata sandi isinya tetap bisa dibuka |
| ADR-047 | File terkunci tinggal di `.utiefile-terkunci` di memori internal, bukan di penyimpanan pribadi aplikasi | Accepted | Menghapus aplikasi tidak menghapus isinya. Pemasangan ulang cukup memasukkan kata sandi |
| ADR-048 | Mengunci menghapus file asli langsung, tanpa lewat Sampah, setelah salinan terkuncinya dibaca ulang dan cocok. Lembar konfirmasi menyebutkannya | Accepted | Salinan di Sampah masih bisa dibaca siapa pun selama 30 hari |
| ADR-049 | PDF dibaca dengan `PdfRenderer` bawaan Android, bukan pustaka PDF | Superseded oleh ADR-059 | Tanpa dependensi dan tanpa menambah ukuran APK. Batasnya: tidak ada pencarian teks, dan PDF berkata sandi baru bisa dibuka di Android 15 |
| ADR-050 | Tekan lama pada gambar menampilkannya, tidak lagi memilihnya | Accepted | Permintaan pemilik 2026-12-27. Memilih gambar lewat tile, lewat "Pilih" di pratinjau, atau tekan lama selagi sudah memilih |
| ADR-051 | Folder terbuka dari titik ketukan, tab hanya memudar | Accepted | Gerakan menunjukkan dari mana halaman datang. Tanpa pustaka tambahan, dan hanya lapisan yang digambar ulang |
| ADR-052 | Layar pembuka memakai `SplashScreen` bawaan Android 12, tanpa `core-splashscreen` | Accepted | Di Android 8 sampai 11 layar pertama naik perlahan tanpa logo |
| ADR-053 | Beranda memuat kartu PDF, Equalizer, dan musik. Terakhir dibuka dipotong ke 5 file | Superseded oleh ADR-060 | Permintaan pemilik 2026-12-27: Beranda merangkum aplikasi. Setiap kartu menyebut keadaannya, jadi bukan sekadar pintasan |
| ADR-054 | Gerak kecil dikumpulkan di `Moving.kt`, dan yang berubah tiap bingkai hanya lapisan gambar | Accepted | Komponen baru bergerak dengan cara yang sama, dan daftar panjang tidak disusun ulang selama animasi |
| ADR-055 | PDF ke Word dan Word ke PDF ditulis sendiri di Kotlin (`data/convert`), tanpa pustaka dan tanpa server | Superseded oleh ADR-059 | Permintaan pemilik 2026-12-27. PDFBox dan Apache POI menambah belasan MB dan tidak menyusun halaman; layanan online berarti dokumen pribadi keluar dari HP. Batasnya di FR-27 |
| ADR-056 | Hasil mengecilkan adalah file baru. Mengganti aslinya pilihan, dan aslinya masuk Sampah | Accepted | Mengecilkan membuang detail yang tidak bisa kembali |
| ADR-057 | Foto yang dikecilkan disimpan sebagai JPG, bukan WebP atau HEIC | Accepted | Bisa dibuka di mana pun, termasuk formulir unggahan. WebP hanya untuk yang tembus pandang |
| ADR-058 | Video dan musik belum bisa dikecilkan | Accepted | Butuh Media3 Transformer, dependensi baru yang harus disetujui pemilik dulu |
| ADR-059 | Fitur ZIP, pembaca PDF, dan PDF ke Word atau sebaliknya dihapus. PDF dan ZIP dibuka di aplikasi lain | Accepted | Permintaan pemilik 2026-12-27. "Kecilkan file" tetap, termasuk untuk PDF dan Office. ZIP tetap dipakai di dalam untuk cadangan folder terkunci dan unduhan folder |
| ADR-060 | Beranda: kartu musik dalam warna sampul, lalu Equalizer, Kecilkan file, Kirim file, dan Terkunci. Tempat menjadi kotak berikon | Accepted | Permintaan pemilik 2026-12-27 untuk tampilan yang lebih menarik. Rak tetap satu-satunya bentuk yang menonjol; sisanya mengikuti warnanya |
| ADR-061 | Baris daftar dan Pengaturan dikelompokkan dalam `Block`, dan judul halaman mengecil saat digulir | Accepted | Kelompok terlihat tanpa garis pemisah, dan daftar mendapat ruang lebih |
| ADR-062 | Tingkat kompresi sebuah `Deflater` tidak pernah diganti; `SteadyZip` memakai dua `Deflater` | Accepted | Ditemukan di emulator 2026-12-27: mengganti tingkat di antara entri merusak isinya di Android 11 (60 dari 60 percobaan). Setelah diganti, 0 dari 150 |
| ADR-063 | Panduan Google Cloud dibuka di browser dari halaman Google Drive | Accepted | Pemilik mentok saat masuk 2026-12-28: pesannya tidak menyebut sebab maupun langkah berikutnya. utiefile sendiri tidak menghubungi GitHub |
| ADR-064 | Warna aplikasi biru (`#0F5AE8` terang, `#7DB1FF` gelap), termasuk logo, layar buka, dan sampul gambar | Accepted | Permintaan pemilik 2026-12-30: biru yang segar, bukan hijau. Warna jenis file tetap berbeda satu sama lain; musik memakai biru aplikasi |
| ADR-065 | Hitam netral: teks `#0A0A0A`, latar tema gelap selalu `#000000`. Sakelar "Hitam pekat" dihapus | Accepted | Permintaan pemilik 2026-12-30. Sakelarnya tidak mengubah apa pun lagi |
| ADR-066 | File digambar sebagai kertas dengan tanda jenisnya, folder sebagai map | Accepted | Permintaan pemilik 2026-12-30. Digambar di Compose, jadi warnanya ikut tema tanpa berkas ikon per warna |
| ADR-067 | "File terbaru" memakai waktu file tiba (`DATE_ADDED`, atau `ctime` sebelum Android memindainya), bukan tanggal filenya, dan mengetuknya membuka foldernya | Accepted | Permintaan pemilik 2026-12-30. Tanggal file ikut tersalin, jadi file lama yang baru datang tidak akan terlihat |

## Assumptions awaiting confirmation
| # | Pertanyaan | Bawaan | Dampak jika berubah |
|---|---|---|---|
| A-1 | Cara memasang APK | Dipasang langsung dari file, langkahnya di `README.md`. Verifikasi pengembang berlaku di Indonesia sejak 30 September 2026, tetapi menurut FAQ Google (dicek 2026-12-25) baru untuk toko aplikasi yang ikut serta, belum untuk pemasangan langsung. Kalau nanti berlaku: "advanced flow" (mode pengembang, mulai ulang, tunggu sekali 24 jam), ADB (tanpa tunggu), atau akun distribusi terbatas gratis sampai 50 perangkat. Pembaruan APK ikut aturan yang sama | Masuk Play Store butuh akun developer berbayar dan peninjauan izin semua file |
| A-6 | Cadangan foto otomatis ke Immich | Tidak ada; unggah manual saja | Butuh layanan latar terjadwal dan pencatatan status per foto |
| A-7 | Menghapus foto di server Immich dari Rak | Tidak ada di v1 | Butuh izin `asset.delete` di kunci API |
| A-2 | Nama aplikasi | Terjawab 2026-12-27: utiefile. `applicationId` tetap `id.rak.app` (ADR-042) | Mengganti `applicationId` berarti aplikasi baru: data lama tidak ikut dan Google Cloud didaftarkan ulang |
| A-3 | Versi Android minimal | Android 8.0 | Versi lebih lama tidak mendukung font variabel |
| A-4 | Bahasa | Indonesia saja di v1 | Teks sudah di `strings.xml`, bahasa lain tinggal ditambah |
| A-8 | Menulis ke kartu SD di Android 8 sampai 10 | Tidak didukung, hanya baca; Rak menjelaskannya. Android 11+ bisa penuh | Butuh jalur Storage Access Framework terpisah |
| A-9 | Izin `ACCESS_LOCAL_NETWORK` supaya alamat rumah Immich jalan di Android 17 | Terjawab 2026-12-27: diminta, karena "Kirim lewat Wi-Fi" juga membutuhkannya. Dialognya muncul saat fiturnya dipakai | Tanpa izin itu keduanya tidak jalan di Android 17 |
| A-5 | FTP, SMB, root | Tidak ada di v1 | Menambah satu fase |

## Conflicts log
(kosong)

## Open technical notes
- Pemulihan antrean setelah `PlaybackService` dimatikan sistem perlu dicek di HP beberapa merek.
