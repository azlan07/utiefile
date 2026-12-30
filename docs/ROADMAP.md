# Roadmap: utiefile

| Fase | Nama | Hasil | Tergantung | Spek |
|---|---|---|---|---|
| 1 | Fondasi | APK kosong bertema utiefile, izin, tiga tab | - | `docs/phases/phase-1.md` |
| 2 | File inti | File manager yang bisa dipakai harian | 1 | `docs/phases/phase-2.md` |
| 3 | Musik inti | Pemutar latar belakang yang terhubung ke file | 2 | `docs/phases/phase-3.md` |
| 4 | Kelengkapan | Rak penyimpanan, cari, bersihkan, ZIP, playlist, lirik, pengaturan | 3 | `docs/phases/phase-4.md` |
| 5 | Drive dan Immich | Google Drive dan Immich, termasuk lewat Tailscale | 4 | `docs/phases/phase-5.md` |
| 6 | Poles dan rilis | APK rilis bertanda tangan | 5 | `docs/phases/phase-6.md` |
| 7 | Suara, kirim, folder terkunci | Tiga fitur baru, nama utiefile, versi 0.0.1 beta | 6 | `docs/phases/phase-7.md` |
| 8 | Gerak, pratinjau, PDF | Logo baru, animasi membuka, pratinjau gambar, pembaca PDF, versi 0.0.2 beta | 7 | `docs/phases/phase-8.md` |
| 9 | Beranda sebagai rangkuman | Kartu PDF, Equalizer, dan musik di Beranda, gerak kecil di semua komponen, versi 0.0.3 beta | 8 | `docs/phases/phase-9.md` |
| 10 | Kecilkan file, tampilan baru | Kecilkan gambar, PDF, dan Office; ZIP dan pembaca PDF dihapus; Beranda, daftar, dan judul yang disegarkan; versi 0.0.4 beta | 9 | `docs/phases/phase-10.md` |
| 11 | Biru, ikon file, file terbaru | Palet biru dengan hitam pekat, ikon file dan folder, 4 file terbaru di Beranda, versi 0.0.5 beta | 10 | `docs/phases/phase-11.md` |

## Gerbang
| Gerbang | Setelah | Syarat |
|---|---|---|
| G0 | Dokumen ini | Pemilik menyetujui mockup, PRD, dan design system. **Disetujui 2026-12-24** |
| G1 | Fase 3 | Pemilik memasang APK dan menjalankan `docs/TESTING.md` §3; masukannya masuk ke fase 4 sampai 6 |
| G2 | Fase 6 | Semua ukuran di PRD §2 tercapai atau diterima pemilik |

## Aturan urutan
1. Fase berikutnya mulai setelah daftar cek keluar fase sebelumnya selesai.
2. Jika harus dipangkas: FR-15, lalu FR-08, lalu FR-09. Keselamatan file dan uji tidak pernah dipangkas.
