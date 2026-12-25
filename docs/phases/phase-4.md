# Fase 4: Kelengkapan

**Hasil:** Semua layar pada mockup berfungsi.  
**Kebutuhan:** FR-02, FR-06, FR-08, FR-09, FR-14, FR-15, FR-16, FR-17  
**Prasyarat:** daftar cek keluar fase 3 dan masukan G1  
**Di luar fase ini:** Fitur baru di luar PRD.

## P4-T01 Beranda
**Files:** `data/storage/StorageRepository.kt`, `ui/home/*.kt`

**Spec**
1. Hitungan PRD §7.1 disimpan sementara supaya tampil seketika, lalu diperbarui.

**Acceptance**
- [x] AC-02-1 sampai AC-02-3 terpenuhi.
- [x] Uji TESTING §2 nomor 9 lolos.

**Tests:** Unit dan gambar layar.

## P4-T02 Pencarian
**Files:** `data/files/FileSearch.kt`, `ui/search/*.kt`

**Spec**
1. Lagu dari `searchKey`, file dari `MediaStore.Files` ditambah penelusuran folder, jeda ketik 150 ms.

**Acceptance**
- [x] AC-06-1 dan AC-06-2 terpenuhi.

**Tests:** Unit dengan 50.000 entri palsu.

## P4-T03 Bersihkan
**Files:** `data/storage/JunkScanner.kt`, `ui/clean/*.kt`

**Spec**
1. Duplikat: kelompok ukuran, lalu 64 KB pertama, lalu SHA-256 penuh.

**Acceptance**
- [x] AC-09-1 dan AC-09-2 terpenuhi.
- [x] Pemindaian bisa dibatalkan.

**Tests:** Unit dengan file kembar dan file berukuran sama tetapi isi beda.

## P4-T04 ZIP
**Files:** `data/files/ZipTool.kt`, `ui/files/ZipScreen.kt`

**Spec**
1. Lewat `OperationService`, aturan SECURITY §1.

**Acceptance**
- [x] AC-08-1 dan AC-08-2 terpenuhi.
- [x] Uji TESTING §2 nomor 7 lolos.

**Tests:** Unit dengan ZIP jahat buatan uji.

## P4-T05 Playlist dan Disukai
**Files:** `ui/music/PlaylistScreen.kt`, `data/db/Daos.kt`

**Spec**
1. Buat, ganti nama, hapus, urutkan, tambah dari pilihan lagu atau folder.

**Acceptance**
- [x] AC-14-1 dan AC-14-2 terpenuhi.

**Tests:** Room di memori.

## P4-T06 Lirik dan pengatur waktu
**Files:** `data/music/LrcParser.kt`, `ui/player/LyricsPane.kt`, `playback/SleepTimer.kt`

**Spec**
1. FR-15 dan FR-16.

**Acceptance**
- [x] AC-15-1, AC-15-2, dan AC-16-1 terpenuhi.
- [x] Uji TESTING §2 nomor 11 lolos.

**Tests:** Unit dengan jam palsu.

## P4-T07 Pengaturan
**Files:** `data/prefs/SettingsRepository.kt`, `ui/settings/*.kt`

**Spec**
1. Semua sakelar mockup, Ikut sistem, Hitam pekat.

**Acceptance**
- [x] AC-17-1 dan AC-17-2 terpenuhi.

**Tests:** DataStore dan gambar layar.

## Daftar cek keluar fase 4
- [x] Semua Acceptance terpenuhi dan perintah `AGENTS.md` §4 lolos.
- [x] Daftar cek `docs/SECURITY.md` §4 yang berlaku sudah dicentang.
- [x] APK fase ini (`assemblePreview`) dikirim ke pemilik.
