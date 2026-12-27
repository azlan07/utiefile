# Security: utiefile

Dokumen dengan prioritas tertinggi. Ancaman utama: file pengguna hilang, dan sejak fase 5, kredensial cloud bocor.

## 1. Risiko dan penangkalnya
| Risiko | Aturan |
|---|---|
| File hilang saat pindah | Sumber dihapus hanya setelah salinan selesai dan ukurannya cocok |
| File setengah jadi | Tulis ke `<volume>/.RakTrash/parts/<uuid>.rakpart`, lalu ganti nama secara atomik; sisanya dibersihkan saat aplikasi dibuka |
| Salah hapus | Sampah 30 hari, "Urungkan", konfirmasi untuk hapus permanen |
| Tertimpa | Bawaan "Simpan keduanya"; file yang ditimpa masuk Sampah |
| Cadangan jahat (ZIP) | Dari cadangan folder terkunci hanya nama yang cocok dengan pola file terkunci yang dibaca. Tiap bagian diperiksa keasliannya, ukurannya dicek terhadap ruang bebas, dan yang ditolak tidak meninggalkan apa pun |
| Tautan simbolik | Tidak diikuti saat menghapus, menyalin, dan menghitung ukuran |
| Dokumen jahat saat dikecilkan | PDF dan Office dibaca kode sendiri di Kotlin, jadi yang terburuk adalah pekerjaan yang gagal. Kedalaman, jumlah objek, dan ukuran hasil bongkar dibatasi. Skrip dan tautan di dalamnya tidak pernah dijalankan |
| Tanda tangan digital hilang diam-diam | PDF dan Office yang bertanda tangan ditolak, tidak dikecilkan |
| Data bocor | Internet hanya untuk host yang dihubungkan pengguna (§5), server lokal hanya selama layar kirim terbuka (§6), tanpa log isi file, `allowBackup="false"` |
| Aplikasi lain menyalahgunakan | Dari komponen utiefile hanya `MainActivity` yang `exported`. Yang datang dari pustaka dijaga izin sistem, kecuali `MediaButtonReceiver` milik Media3 yang memang harus terbuka untuk tombol headset; `FileProvider` tidak `exported`, izin baca sementara per file |

## 2. Folder terlindung
Operasi hapus, pindah, dan ganti nama ditolak untuk: akar volume, `Android`, `Android/data`, `Android/obb`, `.RakTrash`, dan `.utiefile-terkunci`. Dua yang terakhir juga tidak muncul di daftar, pencarian, dan Bersihkan.

## 3. Kunci tanda tangan
- `app/debug.keystore` sengaja masuk git: hanya untuk APK `id.rak.app.debug`, supaya tiap APK uji bisa menimpa yang lama. Bukan rahasia.
- Keystore rilis dibuat sekali (2026-12-25), diserahkan ke pemilik, dan tidak masuk git (`*.jks`, `keystore.properties` ada di `.gitignore`). SHA-1 sertifikatnya `A0:D1:DD:5B:CD:08:A7:79:F0:65:A4:96:D8:71:46:58:F2:03:A1:6B`; `scripts/check-apk.sh` menampilkannya.
- Jika kunci hilang, aplikasi tidak bisa diperbarui; harus dipasang ulang dan playlist hilang.

## 4. Daftar cek akhir fase
- [ ] Daftar izin APK sama persis dengan `ManifestTest`. `INTERNET` baru boleh ada mulai fase 5.
- [ ] Uji `FileOperator`, Sampah, dan `SteadyZip` lolos.
- [ ] Tidak ada pemanggilan `delete` pada file pengguna di luar `data/files` dan `data/vault`.
- [ ] Komponen `exported` sesuai §1.

## 5. Jaringan dan kredensial (fase 5)
| Aturan | Cara |
|---|---|
| Hanya host yang dikenal | Semua permintaan lewat `CloudHttp`. Host yang boleh: `www.googleapis.com` dan alamat Immich tersimpan. Pengalihan ke host lain ditolak |
| Kunci tidak ikut bocor | Header `x-api-key` dan `Authorization` ditempel per permintaan setelah host dicek |
| Kunci disimpan terenkripsi | AES-GCM dengan kunci dari Android Keystore, hasilnya di DataStore |
| Tanpa refresh token | Token Drive berumur pendek diminta ke layanan Google Play tiap perlu, disimpan di memori saja |
| Hak seminimal mungkin | Kunci API Immich cukup: `user.read`, `asset.read`, `asset.view`, `asset.download`, `asset.upload`, `album.read`, `albumAsset.create` |
| `http://` terbatas | Aturan PRD §7.6, diperiksa saat menyimpan dan lagi sebelum tiap permintaan |
| Log | Header, URL lengkap, dan nama file cloud tidak pernah ditulis ke log |
| Salinan dari Drive | File yang dibuka di aplikasi lain disalin ke `cacheDir/view`, dibagikan per file, dan dihapus saat Drive diputuskan |

**Risiko yang diterima:** alamat rumah memakai `http://`. Di Wi-Fi asing, perangkat lain bisa punya IP yang sama dan berpura-pura jadi Immich, lalu menerima kunci API. Karena itu alamat Tailscale selalu didahulukan, halaman pengaturan menjelaskan risikonya, dan alamat rumah boleh dikosongkan.

## 6. Kirim lewat Wi-Fi (fase 7)
| Aturan | Cara |
|---|---|
| Hanya selama diperlukan | `ShareServer` hidup selama layar kirim terbuka. Keluar dari layar memutus semua sambungan |
| Hanya yang punya kode | Alamat memuat 10 huruf acak dari `SecureRandom`. Tanpa itu jawabannya selalu 404 |
| Hanya file yang dipilih | Permintaan menyebut nomor urut, tidak pernah jalur file |
| Hanya jaringan lokal | Sambungan yang masuk lewat alamat selain Wi-Fi, hotspot, dan Ethernet ditutup, termasuk data seluler dan VPN |
| Tahan gangguan | Hanya `GET` dan `HEAD`, kepala permintaan maksimal 8 KB, batas tunggu 15 detik, 8 sambungan sekaligus |

**Risiko yang diterima:** kirimannya tidak dienkripsi. Orang lain di Wi-Fi yang sama yang menyadap lalu lintasnya bisa melihat kode dan isi file. Layarnya menyebutkan ini dan menyarankan untuk menghindari Wi-Fi umum.

## 7. Folder terkunci (fase 7)
| Aturan | Cara |
|---|---|
| Kunci utama acak | 32 byte dari `SecureRandom`, dibungkus AES-256-GCM dengan kunci dari kata sandi (PBKDF2-HMAC-SHA256, 600.000 putaran, salt 16 byte) di `kunci.json` |
| Isi file | `UTK1`, salt 16 byte, panjang metadata, lalu bagian 64 KB AES-256-GCM. Tiap file punya kunci sendiri. Nomor bagian dan tanda "bagian terakhir" ikut dalam nonce, jadi bagian tidak bisa diubah, ditukar, atau dibuang tanpa ketahuan |
| Metadata | Nama, folder asal, ukuran, dan tanggal ikut terenkripsi. Yang tetap terlihat: jumlah file, perkiraan ukuran, dan waktu dikunci |
| Kunci layar HP | Salinan kunci utama dibungkus kunci Android Keystore yang hanya bekerja 30 detik setelah kunci layar dibuka |
| Terkunci lagi sendiri | Saat layarnya ditutup, atau satu menit setelah utiefile ditinggalkan |
| Layar | `FLAG_SECURE`: tidak bisa difoto dan kosong di daftar aplikasi terkini |
| Foto | Dibuka di memori saja, tanpa cache |

**Risiko yang diterima**
- Kata sandi yang lupa tidak bisa dipulihkan siapa pun. Layar pembuatannya menyebutkan ini.
- Siapa pun yang tahu PIN HP bisa membuka folder kalau kunci layar HP dinyalakan. Layar penawarannya menyebutkan ini.
- File selain foto dibuka di aplikasi lain lewat salinan sementara di `cacheDir/vault`. Salinannya dihapus saat kembali atau terkunci, tetapi aplikasi itu bisa menyimpannya sendiri.
- Isi file asli yang sudah dihapus mungkin masih tersisa di chip penyimpanan sampai tertimpa. Alat forensik bisa menemukannya, aplikasi biasa tidak.
- Aplikasi lain yang punya akses semua file bisa menghapus folder terkunci, tetapi tidak bisa membacanya. Penangkalnya cadangan.
