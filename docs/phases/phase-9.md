# Fase 9: Beranda sebagai rangkuman

**Hasil:** utiefile 0.0.3 beta: PDF, equalizer, dan musik di Beranda, dan gerak kecil di semua komponen.  
**Kebutuhan:** FR-02, FR-26  
**Prasyarat:** fase 8 (kode selesai)  
**Di luar fase ini:** melanjutkan PDF di halaman terakhir, mengubah equalizer langsung dari Beranda.

## P9-T01 Isi Beranda
**Files:** `ui/home/Features.kt`, `ui/home/HomeScreen.kt`, `ui/home/HomeViewModel.kt`, `ui/files/FileGroup.kt`, `ui/music/MusicViewModel.kt`, `ui/shell/RakShell.kt`

**Spec**
1. `FileGroup.Pdfs`: semua file `.pdf`. `pdfCount` memakai aturan file tersembunyi yang sama dengan daftarnya.
2. `HomeUiState` ditambah `pdfs`, `sound`, dan `music`. `null` berarti belum diketahui; `music` juga `null` kalau tidak ada lagu.
3. `libraryOf` dipakai bersama oleh tab Musik dan Beranda, jadi "lewati lagu pendek" berlaku di keduanya.

**Acceptance:** AC-02-5 sampai AC-02-8.

## P9-T02 Gerak kecil
**Files:** `ui/components/Moving.kt`, `ui/theme/Motion.kt`, dan komponen di tabel DESIGN §2.4

**Spec**
1. Semua gerak lewat `RakMotion`. Yang berubah per bingkai hanya `graphicsLayer` atau gambar, kecuali yang memang mengubah tempat (pemutar mini, "Tampilkan lainnya").
2. Isi yang pergi tetap memakai keadaan lamanya sampai hilang (`contentKey`).
3. Bertambahnya isi daftar bukan pergantian isi: barisnya sendiri yang bergerak.

**Acceptance:** AC-26-3 sampai AC-26-5.

## Daftar cek keluar fase
- [x] Perintah AGENTS §4 lolos.
- [x] APK rilis dicoba di emulator di atas 0.0.2 beta.
- [ ] `docs/TESTING.md` §3 bagian fase 9 di HP pemilik.
