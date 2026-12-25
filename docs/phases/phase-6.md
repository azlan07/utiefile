# Fase 6: Poles dan rilis

**Hasil:** APK rilis bertanda tangan yang memenuhi ukuran PRD §2.  
**Kebutuhan:** FR-12, FR-17, semua NFR  
**Prasyarat:** daftar cek keluar fase 5  
**Di luar fase ini:** Fitur baru.

## P6-T01 Gerak dan aksesibilitas
**Files:** `ui/**`

**Spec**
1. Terapkan DESIGN §2.4 dan §6, termasuk skala animasi 0 dan kembali prediktif.

**Acceptance**
- [x] Pemeriksaan aksesibilitas lint 0 kesalahan.
- [x] Gambar semua layar pada huruf 200% tanpa teks utama yang terpotong.

**Tests:** Gambar layar 200%.

## P6-T02 Kinerja
**Files:** `app/src/main/baseline-prof.txt`, `scripts/`, `ui/**`

**Spec**
1. Profil awal, hilangkan komposisi ulang yang tidak perlu, batasi memori thumbnail.

**Acceptance**
- [x] APK rilis ≤ 12 MB.
- [ ] Target buka dan gulir PRD §2 diukur di HP pemilik dan dicatat di `docs/PROGRESS.md`. Belum diuji di perangkat.

**Tests:** Ukuran APK dicek skrip.

## P6-T03 Rilis `ASK`
**Files:** `app/build.gradle.kts`, `CHANGELOG.md`, `README.md`

**Spec**
1. Buat keystore, serahkan ke pemilik, bangun APK rilis, tulis cara pasang sesuai DECISIONS A-1.

**Acceptance**
- [x] `apksigner verify` menyatakan APK valid.
- [x] Daftar cek SECURITY §4 selesai.
- [ ] Daftar cek TESTING §3 selesai. Belum diuji di perangkat.

**Tests:** Semua perintah AGENTS §4.

## Daftar cek keluar fase 6
- [ ] Semua Acceptance terpenuhi dan perintah `AGENTS.md` §4 lolos. Perintahnya lolos; sisa Acceptance menunggu HP pemilik.
- [x] Daftar cek `docs/SECURITY.md` §4 yang berlaku sudah dicentang.
- [x] APK fase ini (`assemblePreview`) dikirim ke pemilik.
