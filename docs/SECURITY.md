# Security: utiefile

Dokumen dengan prioritas tertinggi. Ancaman utama: file pengguna hilang, dan sejak fase 5, kredensial cloud bocor.

## 1. Risiko dan penangkalnya
| Risiko | Aturan |
|---|---|
| File hilang saat pindah | Sumber dihapus hanya setelah salinan selesai dan ukurannya cocok |
| File setengah jadi | Tulis ke `<volume>/.RakTrash/parts/<uuid>.rakpart`, lalu ganti nama secara atomik; sisanya dibersihkan saat aplikasi dibuka |
| Salah hapus | Sampah 30 hari, "Urungkan", konfirmasi untuk hapus permanen |
| Tertimpa | Bawaan "Simpan keduanya"; file yang ditimpa masuk Sampah |
| ZIP jahat (`../`, jalur absolut) | Jalur dinormalkan dan harus berada di dalam folder tujuan; jika tidak, entri ditolak |
| ZIP bom | Berhenti jika hasil ekstrak melebihi ruang bebas atau 100.000 entri |
| Tautan simbolik | Tidak diikuti saat menghapus, menyalin, dan menghitung ukuran |
| Data bocor | Internet hanya untuk host yang dihubungkan pengguna (§5), tanpa log isi file, `allowBackup="false"` |
| Aplikasi lain menyalahgunakan | Dari komponen utiefile hanya `MainActivity` yang `exported`. Yang datang dari pustaka dijaga izin sistem, kecuali `MediaButtonReceiver` milik Media3 yang memang harus terbuka untuk tombol headset; `FileProvider` tidak `exported`, izin baca sementara per file |

## 2. Folder terlindung
Operasi hapus, pindah, dan ganti nama ditolak untuk: akar volume, `Android`, `Android/data`, `Android/obb`, dan `.RakTrash`.

## 3. Kunci tanda tangan
- `app/debug.keystore` sengaja masuk git: hanya untuk APK `id.rak.app.debug`, supaya tiap APK uji bisa menimpa yang lama. Bukan rahasia.
- Keystore rilis dibuat sekali (2026-12-25), diserahkan ke pemilik, dan tidak masuk git (`*.jks`, `keystore.properties` ada di `.gitignore`). SHA-1 sertifikatnya `A0:D1:DD:5B:CD:08:A7:79:F0:65:A4:96:D8:71:46:58:F2:03:A1:6B`; `scripts/check-apk.sh` menampilkannya.
- Jika kunci hilang, aplikasi tidak bisa diperbarui; harus dipasang ulang dan playlist hilang.

## 4. Daftar cek akhir fase
- [ ] Daftar izin APK sama persis dengan `ManifestTest`. `INTERNET` baru boleh ada mulai fase 5.
- [ ] Uji `FileOperator`, Sampah, dan ZIP lolos.
- [ ] Tidak ada pemanggilan `delete` di luar `data/files`.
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
