# Fase 11: Biru, ikon file, dan file terbaru

**Hasil:** utiefile 0.0.5 beta: palet biru dengan hitam pekat, ikon file yang sebenarnya, dan empat file terbaru di Beranda.  
**Kebutuhan:** FR-02, FR-03, FR-17  
**Prasyarat:** fase 10 (kode selesai)  
**Di luar fase ini:** pilihan warna oleh pengguna, ikon per aplikasi untuk APK.

## P11-T01 Palet
**Files:** `ui/theme/{Color,RakTheme}.kt`, `ui/components/CoverArt.kt`, `data/music/CoverColors.kt`, `data/share/SharePage.kt`, `ui/settings/SettingsScreen.kt`, `data/prefs/SettingsRepository.kt`, `res/values*/themes.xml`, `res/drawable*/{ic_launcher_foreground,splash_icon}.xml`

**Spec**
1. Nilainya di DESIGN §2.1. Hitam tanpa rona: merah, hijau, dan birunya sama.
2. Sakelar "Hitam pekat" dan simpanannya dihapus.

**Acceptance:** AC-17-1, dan `ContrastTest` lolos untuk kedua tema.

## P11-T02 Ikon file
**Files:** `ui/components/{FileIcon,FileRow}.kt`, `ui/music/MusicScreen.kt`, `res/drawable/`

**Spec:** `FileFace`, `FileIcon`, dan `FolderIcon` di DESIGN §3. Digambar, bukan berkas per warna.

**Acceptance:** AC-03-7.

## P11-T03 File terbaru
**Files:** `data/files/{NewFiles,FileModels,FileCatalog,MediaStoreFiles}.kt`, `ui/home/{NewFiles,HomeScreen,HomeViewModel}.kt`, `ui/shell/RakShell.kt`, `AppContainer.kt`

**Spec**
1. `newest(count)`: urut waktu tiba dalam kelompok 10 menit, lalu tanggal file. Waktu tiba di masa depan dianggap tidak diketahui.
2. Waktu tiba dari `DATE_ADDED`, atau `ctime` selama Android belum memindai filenya. Memeriksa ulang, mengganti nama, dan memindahkan file lewat utiefile tidak mengubahnya.
3. `null` = belum terhitung (kotak kosong), daftar kosong = bagiannya tidak ada.

4. Tab setelah meloncat ke sebuah folder: tumpukan File yang lama dibuang, keadaan Beranda dicatat (`openPlace` di `RakShell.kt`).

**Acceptance:** AC-02-10 sampai AC-02-13.

## Daftar cek keluar fase
- [x] Perintah AGENTS §4 lolos.
- [x] APK rilis dicoba di emulator di atas versi sebelumnya.
- [ ] `docs/TESTING.md` §3 bagian fase 11 di HP pemilik.
