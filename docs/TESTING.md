# Testing: utiefile

## 1. Strategi
| Tingkat | Alat | Cakupan |
|---|---|---|
| Unit | JUnit4 dengan folder sementara asli | Operasi file, urutan, format, LRC |
| Komponen | Robolectric, Room di memori | Repository, migrasi, ViewModel |
| Gambar layar | Roborazzi | Semua layar DESIGN §5, terang dan gelap, huruf 100% dan 200% |
| Perangkat | Daftar cek manual oleh pemilik | §3 |

Emulator di lingkungan build ini jalan tanpa akselerasi: cukup untuk mencoba alur di Android asli, tidak cukup untuk menilai kelancaran. Bluetooth, telepon, dan kelancaran baru terbukti di HP asli.

## 2. Uji wajib
1. Nama bentrok: `a.txt` ada, hasil `a (1).txt`; `a (1).txt` juga ada, hasil `a (2).txt`; `arsip.tar.gz` menjadi `arsip (1).tar.gz`.
2. Salinan dibatalkan di tengah: tujuan tidak berubah dan tidak ada `.rakpart`.
3. Pindah beda volume dengan penulisan gagal di 50%: sumber utuh.
4. Salin folder ke dalam dirinya sendiri: ditolak.
5. Folder terlindung (SECURITY §2): hapus ditolak.
6. Sampah: hapus lalu pulihkan mengembalikan isi yang sama persis; berumur 31 hari terhapus, 29 hari tidak.
7. `SteadyZip`: arsip campuran foto dan teks terbaca kembali sama persis (`SteadyZipTest`). Kerusakan di Android 11 hanya muncul di Android sungguhan, jadi dicoba juga di emulator.
8. Urutan alami: `file2`, `file10`; "Édith" ditemukan dengan kata "edith".
9. utiefile: contoh PRD §7.1 menghasilkan aplikasi 12,7 GB; lebar contoh DESIGN §4 ±1 dp.
10. Ganti nama lagu di playlist: lagu tetap di playlist dan pemutaran lanjut. (Pemutaran: fase 3; playlist: fase 4.)
11. LRC: `[01:02.50]teks` menjadi 62.500 ms; beberapa stempel dalam satu baris didukung.
12. Warna: 200 sampul acak, kontras teks putih ≥ 7:1 dan aksen ≥ 4,5:1.
13. `UrlPolicy`: `http://100.101.102.103:2283`, `http://nas:2283`, `http://nas.x.ts.net` diterima; `http://100.128.0.1`, `http://8.8.8.8`, `http://contoh.com` ditolak; `https://contoh.com` diterima.
14. Pemilihan alamat (PRD §7.5) dengan server palsu: tiap baris tabel sebab menghasilkan sebab yang tepat; server yang tidak menjawab `pong` tidak pernah menerima `x-api-key`.
15. Pengalihan ke host lain: ditolak dan kunci tidak terkirim.
16. Masuk Drive yang gagal: tiap sebab punya pesannya sendiri (`DriveTest`).
17. Unggah Immich ke server 2.x menyertakan `deviceAssetId`; ke 4.x tidak.
18. Suara: AC-21-1 sampai AC-21-3 dihitung pada sampel (`SoundTest`).
19. Server kirim: tanpa kode selalu 404, `Range`, dan semua sambungan putus saat ditutup (`ShareServerTest`).
20. Folder terkunci: tiap bagian file yang diubah, ditukar, atau dipotong ditolak; gagal di tengah meninggalkan aslinya (`VaultFormatTest`, `VaultTest`).
21. Pratinjau: tekan lama pada gambar tidak memilih, selagi memilih tetap memilih (`PreviewFlowTest`).
22. Folder: file baru yang urutannya paling depan langsung terlihat, posisi baca tidak bergeser, dan judul mengecil lalu kembali (`FolderScreenTest`).
23. Gerak: titik asal folder tersimpan untuk jalan pulang, rak naik sekali, dan animasi mati (`PageMotionTest`, `MotionTest`).
24. Beranda: keadaan equalizer, kartu musik yang melanjutkan dan menjeda, folder terkunci, dan 5 file terakhir (`HomeFlowTest`, `MusicFlowTest`).
25. Gerak kecil: bagian halaman bergiliran, tombol yang ditekan, dan pemutar mini yang pergi (`SmallMovementsTest`).
26. Kirim file dari Beranda: pilih, kirim, dan daftarnya masih ada setelah kembali (`ShareFlowTest`).
27. Kecilkan: foto, tembus pandang, PDF dengan topeng dan CMYK, dokumen bertanda tangan, rujukan di Office (`ShrinkTest`).
28. Keamanan file saat mengecilkan: batal, penuh, nama terpakai, ganti lewat Sampah (`ShrinkToolTest`), dan alurnya dari Beranda (`ShrinkFlowTest`).
29. File terbaru: urutan, yang tidak ikut, dan waktu tiba yang tidak hilang (`NewFilesTest`, `FileCatalogTest`); waktu tiba dari Android (`MediaStoreFilesTest`), atau dari disk selama Android belum memindainya (`FileCatalogTest`); ketuk membuka foldernya, file baru muncul sendiri, dan tab kembali ke tempatnya (`HomeFlowTest`).
30. Warna: kontras kedua tema, dan hitam tanpa rona (`ContrastTest`). Semua ikon file ada di gambar `file_icons_*`.

## 3. Daftar cek di HP
- [ ] Musik jalan 30 menit dengan layar mati.
- [ ] Kontrol dari notifikasi, layar kunci, dan headset Bluetooth.
- [ ] Telepon masuk menjeda, lalu lanjut.
- [ ] Salin 1 GB sambil memutar musik tanpa putus.
- [ ] Pindah file dari internal ke kartu SD.
- [ ] Geser cepat di folder dengan ribuan foto.
- [ ] Buka dan tutup pemutar dengan gerakan tarik.
- [ ] Fase 5: Immich terbuka lewat Tailscale di data seluler, dan tetap terbuka setelah pindah ke Wi-Fi rumah.
- [ ] Fase 5: Tailscale dimatikan, lalu utiefile menyambungkannya sendiri.
- [ ] Fase 5: masuk Google Drive, unggah 200 MB, putuskan jaringan di tengah, lalu lanjut.
- [ ] Fase 7: buka folder terkunci dengan sidik jari dan dengan PIN HP. Emulator yang dipakai tidak punya layar kunci.
- [ ] Fase 7: tunggu "Membuka…" setelah kata sandi. Seharusnya 1 sampai 3 detik; catat kalau lebih.
- [ ] Fase 7: pindai kode kirim dengan kamera HP lain, unduh file besar, lalu coba juga lewat hotspot.
- [ ] Fase 7: Android 17: dialog izin perangkat sekitar muncul di layar kirim.
- [ ] Fase 7: dengarkan equalizer lewat headset, geser pelan sambil lagu berjalan: tidak ada bunyi klik.
- [ ] Fase 8: buka aplikasi dari keadaan tertutup di Android 12 ke atas: logo melebur ke Beranda tanpa kedipan.
- [ ] Fase 8: buka dan tutup folder berulang kali, juga dengan gestur kembali: geraknya mulus.
- [ ] Fase 8: tekan lama foto 50 MP dan HEIC.
- [ ] Fase 9: buka Beranda dari keadaan tertutup, tekan kartu-kartunya, ganti tab Musik, dan pilih banyak file: geraknya mulus.
- [ ] Fase 9: ubah equalizer, kembali ke Beranda: batang di kartunya ikut berubah.
- [ ] Fase 10: kecilkan foto 50 MP dan HEIC, lalu cek tanggalnya di galeri.
- [ ] Fase 10: kecilkan PDF, Word, Excel, dan PowerPoint milik sendiri, lalu buka hasilnya di aplikasi aslinya.
- [ ] Fase 10: gulir folder yang panjang: judul mengecil dan kembali dengan mulus.
- [ ] Fase 10: geser equalizer dan ganti sakelar: getarnya halus, dan mati kalau getar sentuh Android dimatikan.
- [ ] Fase 11: ambil foto atau unduh file, lalu buka Beranda: filenya ada di "File terbaru", dan mengetuknya membuka foldernya.
- [ ] Fase 11: thumbnail foto, video, dan sampul lagu tampil di "File terbaru" dan di kisi.
- [ ] Fase 11: logo biru di layar utama HP, termasuk ikon bertema di Android 13 ke atas.

## 4. Perintah
Lihat `AGENTS.md` §4.
