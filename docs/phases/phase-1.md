# Fase 1: Fondasi

**Hasil:** APK bertema Rak terpasang, meminta izin, dan punya tiga tab.  
**Kebutuhan:** FR-01, FR-17 (tema)  
**Prasyarat:** G0 disetujui  
**Di luar fase ini:** Operasi file dan pemutaran.

## P1-T01 Proyek dan toolchain
**Files:** `settings.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`, `RakApp.kt`, `AppContainer.kt`, `MainActivity.kt`, `.gitignore`

**Spec**
1. Pasang Android SDK 37, buat proyek dengan versi TECH-SPEC §1.
2. Manifest hanya berisi izin yang dipakai fase ini (TECH-SPEC §6), aktifkan R8 untuk rilis.
3. Layar tepi ke tepi, ikon aplikasi: tiga punggung di atas garis rak.

**Acceptance**
- [x] `./gradlew :app:assembleDebug` selesai dan `app-debug.apk` ada.
- [x] `aapt2 dump permissions` tidak memuat `INTERNET`.

**Tests:** Uji yang membaca manifest gabungan dan gagal jika ada `INTERNET`.

## P1-T02 Token dan tema
**Files:** `ui/theme/*.kt`, `res/font/archivo.ttf`

**Spec**
1. Salin token DESIGN §2.
2. `RakTheme(mode, pureBlack)` memetakan token ke `MaterialTheme`.

**Acceptance**
- [x] Semua pasangan warna DESIGN §2.1 lolos uji kontras ≥ 4,5:1.
- [x] Gambar layar huruf menampilkan lebar 70, 78, 100, dan 112 yang terlihat berbeda.

**Tests:** Uji kontras dan gambar token terang/gelap.

## P1-T03 Komponen dasar
**Files:** `ui/components/{Dock,SegmentRow,PlayButton,RakSheet,EmptyState,StorageShelf,Waveform}.kt`

**Spec**
1. Bangun dengan data contoh sesuai DESIGN §3 dan §4.

**Acceptance**
- [x] Lebar punggung contoh = 77, 67, 49, 44, 35, 33 dp (±1).
- [x] `PlayButton` berubah radius 28 dp ke 44 dp saat status berganti.

**Tests:** Uji rumus rak; gambar tiap komponen.

## P1-T04 Izin dan kerangka
**Files:** `core/Permissions.kt`, `ui/permission/PermissionScreen.kt`, `ui/shell/{RakShell,Routes}.kt`

**Spec**
1. Alur FR-01 untuk API 26 sampai 37, dicek ulang setiap `onResume`.
2. Tiga tab dengan keadaan tersimpan per tab.

**Acceptance**
- [x] AC-01-1, AC-01-2, dan AC-01-3 lolos di Robolectric.
- [x] Berpindah tab lalu kembali mempertahankan posisi gulir.

**Tests:** Robolectric untuk API 26, 29, 30, 34.

## Daftar cek keluar fase 1
- [ ] Semua Acceptance terpenuhi dan perintah `AGENTS.md` §4 lolos.
- [ ] Daftar cek `docs/SECURITY.md` §4 yang berlaku sudah dicentang.
- [ ] APK fase ini (`assemblePreview`) dikirim ke pemilik.
