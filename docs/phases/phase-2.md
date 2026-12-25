# Fase 2: File inti

**Hasil:** Pengguna bisa jelajah, pilih, salin, pindah, hapus, dan memulihkan file.  
**Kebutuhan:** FR-03, FR-04, FR-05, FR-07  
**Prasyarat:** daftar cek keluar fase 1  
**Di luar fase ini:** ZIP, pencarian, kartu SD lewat SAF.

## P2-T01 FileRepository
**Files:** `data/files/FileRepository.kt`, `core/{FileKind,NaturalOrder,Formatters}.kt`

**Spec**
1. Daftar isi sebagai `Flow`, diperbarui oleh `FileObserver` dengan jeda 300 ms.
2. Deteksi volume lewat `StorageManager`.

**Acceptance**
- [ ] Uji TESTING §2 nomor 8 lolos.
- [ ] Folder 5.000 file termuat ≤ 500 ms di uji JVM.

**Tests:** Unit dengan folder sementara.

## P2-T02 Layar jelajah
**Files:** `ui/files/{FilesScreen,FilesViewModel}.kt`, `ui/components/FileRow.kt`

**Spec**
1. Jejak lokasi, urutan, daftar/kisi, thumbnail Coil, tombol kembali.
2. Simpan urutan per folder di `folder_view`.

**Acceptance**
- [ ] AC-03-1 sampai AC-03-4 terpenuhi.
- [ ] Gambar layar sama dengan artboard Jelajah folder dalam hal urutan, ukuran baris, dan warna.

**Tests:** ViewModel dan gambar layar.

## P2-T03 FileOperator
**Files:** `data/files/{FileOperator,ConflictPolicy}.kt`

**Spec**
1. **Uji dulu.** Alur Salin TECH-SPEC §5, status PRD §7.3, aturan SECURITY §1 dan §2.

**Acceptance**
- [ ] Uji TESTING §2 nomor 1 sampai 5 lolos.
- [ ] Tidak ada `delete` di luar `data/files`.

**Tests:** Unit, termasuk penulisan yang sengaja digagalkan.

## P2-T04 Layanan dan lembar operasi
**Files:** `data/files/OperationService.kt`, `ui/files/{SelectionBar,CopySheet,OperationViewModel}.kt`

**Spec**
1. Mode pilih, pemilih folder tujuan, progres, bentrok, batal, notifikasi.

**Acceptance**
- [ ] AC-04-1 sampai AC-04-5 terpenuhi.
- [ ] Gambar layar sama dengan artboard Pilih dan Salin dalam hal susunan dan teks.

**Tests:** Robolectric dan gambar layar.

## P2-T05 Sampah
**Files:** `data/files/TrashRepository.kt`, `ui/files/TrashScreen.kt`

**Spec**
1. Invarian DATABASE 4 dan 5, urungkan, pulihkan, kosongkan, pembersihan harian lewat WorkManager.

**Acceptance**
- [ ] AC-05-1 sampai AC-05-3 terpenuhi.
- [ ] Uji TESTING §2 nomor 6 lolos.

**Tests:** Unit dengan jam palsu.

## P2-T06 Buka, info, bagikan, buat
**Files:** `ui/files/{FileInfoSheet,CreateDialog}.kt`, `res/xml/file_paths.xml`

**Spec**
1. `FileProvider`, pemilih aplikasi, ganti nama dengan pengecekan karakter terlarang.

**Acceptance**
- [ ] AC-07-1 sampai AC-07-3 terpenuhi.
- [ ] Nama kosong atau berisi `/` menampilkan pesan dan tidak membuat apa pun.

**Tests:** Robolectric mengecek Intent.

## Daftar cek keluar fase 2
- [ ] Semua Acceptance terpenuhi dan perintah `AGENTS.md` §4 lolos.
- [ ] Daftar cek `docs/SECURITY.md` §4 yang berlaku sudah dicentang.
- [ ] APK fase ini (`assemblePreview`) dikirim ke pemilik.
