# Fase 8: Gerak, pratinjau gambar, pembaca PDF

**Hasil:** utiefile 0.0.2 beta: logo baru, animasi membuka, pratinjau gambar, dan pembaca PDF.  
**Kebutuhan:** FR-24, FR-25, FR-26  
**Prasyarat:** fase 7 (kode selesai)  
**Di luar fase ini:** pratinjau video, gambar di Drive dan folder terkunci, mencari teks di PDF, membuka PDF dari aplikasi lain.

## P8-T01 Logo dan versi
**Files:** `res/drawable/ic_launcher_foreground.xml`, `res/drawable/ic_launcher_monochrome.xml`, `docs/images/logo.png`, `app/build.gradle.kts`

**Spec**
1. Satu bentuk: huruf "u" yang menampung tanda putar (DESIGN §3). Semuanya di dalam lingkaran aman 66 dp.
2. `versionName = "0.0.2 beta"`, `versionCode = 3`.

**Acceptance**
- [x] Terbaca di ukuran 48 dp, juga dalam satu warna.

## P8-T02 Gerak
**Files:** `ui/shell/Transitions.kt`, `ui/shell/RakShell.kt`, `ui/theme/Motion.kt`, `ui/components/StorageShelf.kt`, `MainActivity.kt`, `res/drawable-v31/splash_icon.xml`, `res/values-v31/themes.xml`, `res/values-night-v31/themes.xml`

**Spec**
1. `PageMotion` mencatat titik ketukan terakhir di halaman dan mengingatnya per entri navigasi.
2. `NavHost` memakai `enter`, `exit`, `popEnter`, `popExit` dari `PageMotion`, jadi gestur kembali Android ikut menggerakkannya.
3. Semua gerak hanya mengubah `graphicsLayer`; tidak ada penyusunan ulang per bingkai.

**Acceptance:** AC-26-1 sampai AC-26-3.

## P8-T03 Pratinjau gambar
**Files:** `ui/preview/PicturePreview.kt`, `ui/components/FileRow.kt`, `ui/files/DragSelect.kt`, `ui/files/FilesScreen.kt`, `ui/search/SearchScreen.kt`, `ui/home/HomeScreen.kt`, `ui/clean/DuplicatesScreen.kt`

**Spec**
1. `FileEntry.canPreview`: jenis foto dan file ada di HP.
2. `dragSelect.onStart` mengembalikan `false` kalau tekanannya dipakai untuk hal lain; sisa gerakan jari ditelan tanpa memilih.
3. Gambar dimuat maksimal 2.400 piksel; thumbnail dari daftar tampil lebih dulu.

**Acceptance:** AC-24-1 sampai AC-24-4.

## P8-T04 Pembaca PDF
**Files:** `data/pdf/PdfPages.kt`, `ui/pdf/PdfViewModel.kt`, `ui/pdf/PageZoom.kt`, `ui/pdf/PdfScreen.kt`, `ui/shell/FileScreens.kt`, `ui/shell/Routes.kt`

**Spec:** TECH-SPEC §5 "PDF".

**Acceptance:** AC-25-1 sampai AC-25-3.

## Daftar cek keluar fase
- [x] Perintah AGENTS §4 lolos.
- [x] APK rilis dicoba di emulator: PDF asli digambar dengan benar, pratinjau, dan pasang di atas 0.0.1 beta.
- [ ] `docs/TESTING.md` §3 bagian fase 8 di HP pemilik.
