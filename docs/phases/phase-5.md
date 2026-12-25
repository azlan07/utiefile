# Fase 5: Drive dan Immich

**Hasil:** Google Drive dan server Immich terbuka dari Rak, termasuk lewat Tailscale.  
**Kebutuhan:** FR-18, FR-19, FR-20, FR-02 (AC-02-4)  
**Prasyarat:** daftar cek keluar fase 4  
**Di luar fase ini:** cadangan otomatis, sinkron dua arah, hapus dari Immich, layanan cloud lain.

## P5-T01 Lapisan jaringan
**Files:** `data/cloud/{CloudHttp,UrlPolicy}.kt`, `data/prefs/SecretStore.kt`, `AndroidManifest.xml`, `ManifestTest.kt`

**Spec**
1. Tetapkan versi OkHttp dan serialization, catat di TECH-SPEC §2.
2. Host yang boleh, header per permintaan, pengalihan, dan `http://` sesuai SECURITY §5.

**Acceptance**
- [x] Uji TESTING §2 nomor 13 dan 15 lolos.
- [x] Daftar izin di `ManifestTest` hanya bertambah `INTERNET` dan `ACCESS_NETWORK_STATE`.

**Tests:** Unit dengan server HTTP palsu.

## P5-T02 Masuk Google Drive `ASK`
**Files:** `data/cloud/drive/{DriveAuth,DriveApi}.kt`, `SETUP-DRIVE.md (di folder docs)`

**Spec**
1. **Butuh pemilik:** buat proyek di Google Cloud Console, aktifkan Drive API, pilih tipe pengguna Personal, lalu buat OAuth client jenis Android dengan paket `id.rak.app.debug` dan SHA-1 `app/debug.keystore` (dan pasangan untuk rilis).
2. Tulis panduan langkah demi langkah di SETUP-DRIVE.
3. FR-18 masuk, token, dan putuskan.

**Acceptance**
- [x] AC-18-4 dan AC-18-5 terpenuhi.
- [ ] Pemilik berhasil masuk di HP dan masih masuk setelah 8 hari. Belum diuji di perangkat.

**Tests:** Unit dengan klien palsu; masuk nyata hanya di HP.

## P5-T03 Jelajah dan transfer Drive
**Files:** `data/cloud/drive/DriveRepository.kt`, `data/cloud/TransferQueue.kt`, `ui/files/*.kt`

**Spec**
1. Sumber file kedua untuk `FilesScreen`, cache `cloud_entry`, unggah yang bisa dilanjutkan, putar audio lewat ExoPlayer.

**Acceptance**
- [x] AC-18-1, AC-18-2, dan AC-18-3 terpenuhi.

**Tests:** Server palsu yang memutus sambungan di tengah.

## P5-T04 Sambungan Immich dan Tailscale
**Files:** `data/cloud/immich/{ImmichConnector,TailscaleBridge,ImmichApi}.kt`, `ui/settings/ImmichSettingsScreen.kt`

**Spec**
1. PRD §7.5 dan §7.6, halaman setelan FR-20.

**Acceptance**
- [x] AC-20-1 sampai AC-20-5 terpenuhi.
- [x] Uji TESTING §2 nomor 14 lolos.

**Tests:** Unit dengan server palsu dan jam palsu; gambar layar untuk tiap sebab gagal.

## P5-T05 Pustaka Immich
**Files:** `data/cloud/immich/ImmichTransfers.kt`, `ui/immich/*.kt`

**Spec**
1. Garis waktu per bulan, album, lihat layar penuh, unduh, unggah dari layar File.

**Acceptance**
- [x] AC-19-1 sampai AC-19-4 terpenuhi.
- [x] Uji TESTING §2 nomor 16 lolos.

**Tests:** Server palsu versi 2.7 dan 4.0, gambar layar.

## Daftar cek keluar fase 5
- [ ] Semua Acceptance terpenuhi (kurang: masuk Google di HP, P5-T02). Perintah `AGENTS.md` §4 lolos.
- [x] Daftar cek `docs/SECURITY.md` §4 dan aturan §5 sudah dicek.
- [x] APK fase ini (`assemblePreview`) dikirim ke pemilik.
