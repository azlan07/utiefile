# Decisions: Rak

Hanya ditambah, tidak ditulis ulang. Status: `Accepted`, `Proposed` (menunggu G0), `Assumed`, `Superseded`.

## Approaches
| Pilihan | Untung | Rugi | Hasil |
|---|---|---|---|
| Kotlin + Jetpack Compose | Gerak pegas dan bentuk berubah mudah dibuat, kode lebih sedikit | APK beberapa MB lebih besar, perlu profil supaya buka cepat | **Dipilih** |
| Kotlin + XML Views | APK terkecil | Gerak dan tema khusus jauh lebih banyak kode | Ditolak |
| Flutter atau React Native | Lintas platform | Bukan Kotlin, lebih berat, akses file tetap butuh kode native | Ditolak, pemilik meminta Kotlin |

## ADR log
| ID | Keputusan | Status | Alasan |
|---|---|---|---|
| ADR-001 | Kotlin | Accepted | Permintaan pemilik |
| ADR-002 | Jetpack Compose, satu modul, tanpa framework DI | Accepted | Lihat Approaches |
| ADR-003 | Konsep visual "Rak" | Accepted | Menyatukan file dan musik, lihat `docs/RESEARCH.md` |
| ADR-004 | Tanpa izin internet | Superseded oleh ADR-007 | Aplikasi memegang akses ke semua file; ini jaminan privasi yang bisa dicek |
| ADR-005 | Hapus lewat Sampah milik Rak | Accepted | Sampah sistem tidak mencakup semua jenis file dan Android lama |
| ADR-006 | Token warna sendiri, bukan warna dinamis dari wallpaper | Accepted | Warna di Rak berarti jenis file, jadi harus tetap |
| ADR-007 | Internet dipakai hanya untuk Google Drive dan Immich | Accepted | Permintaan pemilik 2026-12-24. Batasnya di SECURITY §5 |
| ADR-008 | Tailscale lewat aplikasi resminya, bukan mesin tertanam | Accepted | Android hanya mengizinkan satu VPN; aplikasi Tailscale menyediakan intent untuk menyambung; APK tetap kecil |
| ADR-009 | Drive memakai cakupan penuh lewat proyek Google Cloud pemilik, tipe Personal | Accepted | `drive.file` tidak bisa menampilkan file yang sudah ada |
| ADR-010 | APK uji memakai `id.rak.app.debug` dengan kunci debug tetap | Accepted | APK uji bisa saling menimpa dan terpasang berdampingan dengan versi rilis |
| ADR-011 | APK yang dikirim ke pemilik memakai jenis build `preview`: R8 seperti rilis, `applicationId` dan kunci sama dengan debug | Accepted | Compose di APK debug jauh lebih lambat, jadi kehalusan gerak tidak bisa dinilai dari sana |
| ADR-012 | Di teks lebih dari 130%, ikon dok pindah ke atas labelnya; teks di punggung rak berhenti membesar di 115% | Accepted | Semua label tetap terlihat tanpa digulir; TalkBack membaca teks penuh |
| ADR-013 | Pengaturan yang gagal disimpan tidak menghentikan aplikasi | Accepted | Penyimpanan penuh adalah keadaan biasa untuk file manager. Layar menjelaskan sebabnya |

## Assumptions awaiting confirmation
| # | Pertanyaan | Bawaan | Dampak jika berubah |
|---|---|---|---|
| A-1 | Cara memasang APK | Dipasang langsung dari file. Sejak 30 September 2026, HP bersertifikat Google di Indonesia bisa meminta "advanced flow": aktifkan mode developer, restart, tunggu sekali 24 jam. Dokumentasi Google belum konsisten apakah ini sudah berlaku untuk pemasangan langsung. Jalan lain: ADB dari komputer (tanpa tunggu), atau akun distribusi terbatas gratis sampai 50 perangkat | Masuk Play Store butuh akun developer berbayar dan peninjauan izin semua file |
| A-6 | Cadangan foto otomatis ke Immich | Tidak ada; unggah manual saja | Butuh layanan latar terjadwal dan pencatatan status per foto |
| A-7 | Menghapus foto di server Immich dari Rak | Tidak ada di v1 | Butuh izin `asset.delete` di kunci API |
| A-2 | Nama aplikasi | "Rak" (`id.rak.app`) | `applicationId` sulit diganti setelah dipasang |
| A-3 | Versi Android minimal | Android 8.0 | Versi lebih lama tidak mendukung font variabel |
| A-4 | Bahasa | Indonesia saja di v1 | Teks sudah di `strings.xml`, bahasa lain tinggal ditambah |
| A-5 | FTP, SMB, root | Tidak ada di v1 | Menambah satu fase |

## Conflicts log
(kosong)

## Open technical notes
- Kecocokan KSP dengan Kotlin 2.5.0 belum dicoba (pertama dipakai bersama Room di fase 2).
- Pemulihan antrean setelah `PlaybackService` dimatikan sistem perlu dicek di HP beberapa merek.
