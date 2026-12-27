# Fase 10: Kecilkan file dan tampilan baru

**Hasil:** utiefile 0.0.4 beta: file yang lebih kecil, fitur yang lebih sedikit, dan tampilan yang lebih rapi.  
**Kebutuhan:** FR-28, FR-02, FR-03, FR-26  
**Prasyarat:** fase 9 (kode selesai)  
**Di luar fase ini:** mengecilkan video dan musik, dokumen berkata sandi, `.doc` lama.

PDF ke Word dan sebaliknya sempat dibuat di fase ini, lalu dihapus sebelum dirilis (ADR-059).

## P10-T01 Kecilkan
**Files:** `data/shrink/{ShrinkTool,PictureShrink,PdfShrink,PdfFile,OfficeShrink}.kt`, `ui/files/{FileSheets,FileActionsViewModel,FileGroup}.kt`, `ui/preview/PicturePreview.kt`

**Spec**
1. Tingkat dan angkanya di FR-28. Ruang warna gambar tidak diubah.
2. PDF: gambar CMYK, bertopeng warna, atau kurang dari 12 KB dibiarkan. Topeng tetap abu-abu tanpa kompresi yang merusak.
3. `Summary` ditambah `reasons`, `made`, dan `saved`. Satu file yang gagal menampilkan alasannya; beberapa file menampilkan alasan di bawah tiap nama.

**Acceptance:** AC-28-1 sampai AC-28-9.

## P10-T02 Hapus ZIP, pembaca PDF, dan PDF ke Word
**Files:** `ui/shell/{Routes,FileScreens}.kt`, `ui/files/FileSheets.kt`, `ui/home/Features.kt`, `AppContainer.kt`, `strings.xml`

**Spec**
1. Tidak ada kode, teks, ikon, uji, atau gambar yang tersisa dari ketiganya.
2. PDF dan ZIP dibuka lewat `ACTION_VIEW`.
3. ZIP di dalam (cadangan folder terkunci, unduhan folder) memakai `SteadyZip`.

**Acceptance:** AC-07-1 untuk PDF dan ZIP.

## P10-T03 Beranda
**Files:** `ui/home/{HomeScreen,HomeViewModel,Features}.kt`, `ui/files/FileGroup.kt`, `ui/shell/PlayerHost.kt`

**Spec**
1. Urutan dan isinya di FR-02, bentuknya di DESIGN §3.
2. `FileGroup.isTask`: di daftar ini ketukan memilih, dan dok selalu berisi `PasteBar`.

**Acceptance:** AC-02-5 sampai AC-02-9.

## P10-T04 Daftar, judul, dan getar
**Files:** `ui/components/{Block,CollapsingTitle,FileRow,SongRow,SegmentRow}.kt`, `ui/files/FilesScreen.kt`, `ui/settings/`, `ui/sound/SoundPanel.kt`

**Spec:** DESIGN §2.4 dan §3.

**Acceptance:** AC-03-5, AC-03-6, AC-26-3.

## Daftar cek keluar fase
- [x] Perintah AGENTS §4 lolos.
- [x] APK rilis dicoba di emulator di atas versi sebelumnya.
- [ ] `docs/TESTING.md` §3 bagian fase 10 di HP pemilik.
