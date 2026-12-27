# AGENTS.md: utiefile

> Instruksi untuk agen AI. Baca sampai habis sebelum menyentuh kode.

## 1. Proyek ini
utiefile adalah file manager dan pemutar musik lokal untuk Android dalam satu aplikasi. Kotlin dan Jetpack Compose. Internet hanya untuk Google Drive dan server Immich milik pengguna (fase 5). UI berbahasa Indonesia; kode, komentar, dan commit berbahasa Inggris. Perilaku terpenting: **file pengguna tidak pernah hilang karena aplikasi ini.**

## 2. Read order
| Langkah | File | Untuk |
|---|---|---|
| 1 | `docs/PROGRESS.md` | Tugas berikutnya |
| 2 | `docs/phases/` | Spek tugas, acuan utama untuk yang dibangun sekarang |
| 3 | `docs/PRD.md` | FR yang disebut tugas, dan aturan §7 |
| 4 | `docs/TECH-SPEC.md` | Susunan kode, dependensi |
| 5 | `docs/DATABASE.md` | Skema Room |
| 6 | `docs/DESIGN.md` | Token, komponen, teks UI |
| 7 | `docs/SECURITY.md` | Aturan keselamatan file |
| 8 | `docs/TESTING.md` | Uji wajib |
| 9 | `docs/DECISIONS.md` | Sebelum memutuskan hal yang tidak dispesifikasikan |

**Jika dokumen bertentangan:** SECURITY > fase > DATABASE > PRD > DESIGN. Catat di "Conflicts log" pada `docs/DECISIONS.md`.

## 3. Aturan API library
API berubah. Sebelum memakai API library pertama kali, cek sumber versi terpasang atau dokumentasi resmi. Potongan kode di `docs/` menunjukkan maksud, belum tentu lolos kompilasi.

## 4. Commands
```bash
./gradlew :app:assembleDebug          # APK debug, untuk pengembangan
./gradlew :app:assemblePreview        # APK yang dikirim ke pemilik: secepat rilis, tanda tangan debug
./gradlew :app:testDebugUnitTest      # uji unit + Robolectric
./gradlew :app:lintDebug              # lint
./gradlew :app:recordRoborazziDebug   # rekam gambar acuan layar
./gradlew :app:verifyRoborazziDebug   # bandingkan gambar layar
./gradlew :app:assembleRelease        # APK rilis (butuh keystore, lihat SECURITY)
```
Sebelum commit: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` harus lolos.

## 5. Cara kerja tiap tugas
1. Ambil tugas pertama yang belum dicentang di `docs/PROGRESS.md`.
2. Baca Files, Spec, Acceptance, dan FR terkait.
3. Ada yang ambigu: cek `docs/DECISIONS.md`. Jika tugas bertanda `ASK`, tanya pemilik. Selain itu pilih yang paling sederhana dan catat sebagai asumsi.
4. Operasi file dan aturan PRD §7: tulis uji dulu.
5. Jalankan perintah §4, perbaiki semuanya, centang tugas, commit.

## 6. Anti-halusinasi
1. Yang tidak tertulis jangan dikarang.
2. Pastikan file, fungsi, dan paket ada sebelum disebut.
3. Jangan bilang "jalan" tanpa menjalankannya. Sebut perintah dan hasilnya.
4. Yang hanya bisa diuji di HP asli ditulis "belum diuji di perangkat".

## 7. Boundaries
### ALWAYS
- Operasi file lewat `FileOperator`; UI tidak pernah memanggil `File.delete()` atau `renameTo()`.
- I/O di `Dispatchers.IO`, daftar panjang di `LazyColumn` dengan `key`.
- Teks UI di `strings.xml`, warna dan huruf dari token.
- Layar baru punya keadaan memuat, kosong, dan galat, plus uji gambar terang dan gelap.
### ASK FIRST
- Dependensi di luar daftar `docs/TECH-SPEC.md` §2, izin baru di manifest, perubahan skema yang membuang data, perubahan `applicationId` atau kunci tanda tangan.
### NEVER
- Menambah izin `INTERNET` sebelum fase 5, atau membuat permintaan jaringan di luar `CloudHttp`.
- Menulis kunci API, token, atau header ke log.
- Menghapus permanen tanpa konfirmasi pengguna, kecuali Sampah yang sudah lewat 30 hari.
- Commit keystore rilis atau kata sandinya.
- Melemahkan atau melewati uji supaya lolos.

## 8. Konvensi kode
Paket `id.rak.app`. Satu `ViewModel` per layar dengan satu `StateFlow<UiState>`. Kesalahan domain sebagai `sealed interface`, bukan `Exception` mentah ke UI. Commit: `feat(files): ...`, `fix(player): ...`.

## 9. Definition of Done
- [ ] Semua Acceptance dan FR terkait terpenuhi.
- [ ] Uji ditambah, perintah §4 lolos.
- [ ] Terang dan gelap sesuai `docs/DESIGN.md`.
- [ ] `docs/PROGRESS.md` dan `docs/DECISIONS.md` diperbarui.
