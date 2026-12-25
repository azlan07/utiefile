# Fase 3: Musik inti

**Hasil:** Musik berjalan di latar dan terhubung dengan file. Berakhir di gerbang G1.  
**Kebutuhan:** FR-10, FR-11, FR-12, FR-13  
**Prasyarat:** daftar cek keluar fase 2  
**Di luar fase ini:** Playlist, lirik, pengatur waktu tidur.

## P3-T01 Pustaka
**Files:** `data/db/*.kt`, `data/music/MusicRepository.kt`

**Spec**
1. Sinkron MediaStore ke Room, pantau perubahan, invarian DATABASE 1 sampai 3.

**Acceptance**
- [ ] AC-10-1 terpenuhi di Robolectric.
- [ ] 2.000 lagu palsu tersinkron ≤ 5 detik.

**Tests:** Room di memori dan uji skema.

## P3-T02 PlaybackService
**Files:** `playback/{PlaybackService,PlaybackController,QueueStore}.kt`

**Spec**
1. `MediaSessionService` dengan ExoPlayer, simpan dan pulihkan antrean.

**Acceptance**
- [ ] AC-11-5 lolos di uji.
- [ ] Dari `MediaController`: putar, jeda, geser, dan berikutnya mengubah status pemutar.

**Tests:** Robolectric; AC-11-1 sampai AC-11-4 lewat daftar cek HP.

## P3-T03 Layar musik
**Files:** `ui/music/{MusicScreen,MusicViewModel}.kt`, `ui/components/{AlbumShelf,SongRow}.kt`

**Spec**
1. Lima tab, urutan, acak semua, pencarian kosong, rak album.

**Acceptance**
- [ ] Gambar layar sama dengan artboard Pustaka musik dan Album dalam hal susunan dan ukuran.
- [ ] Tab Playlist menampilkan keadaan kosong.

**Tests:** ViewModel dan gambar layar.

## P3-T04 Dok dan pemutar
**Files:** `ui/player/{PlayerScreen,PlayerViewModel}.kt`, `ui/components/Dock.kt`

**Spec**
1. Dok membesar mengikuti jari lewat satu nilai progres 0 sampai 1.
2. Geser sampul untuk pindah lagu, tombol kembali menutup pemutar.

**Acceptance**
- [ ] AC-12-1 terpenuhi.
- [ ] Dilepas di progres < 0,4 kembali ke dok, selain itu terbuka penuh.

**Tests:** Uji gerakan Compose dan gambar layar.

## P3-T05 Gelombang dan warna
**Files:** `data/music/{WaveformExtractor,CoverColors}.kt`

**Spec**
1. TECH-SPEC §5 Gelombang, PRD §7.4 warna.

**Acceptance**
- [ ] AC-12-3 terpenuhi.
- [ ] Uji TESTING §2 nomor 12 lolos.

**Tests:** Unit; ekstraksi nyata dicek di HP.

## P3-T06 Antrean dan jembatan
**Files:** `ui/player/QueueSheet.kt`, `MusicRepository.onPathsMoved`, filter intent `audio/*`

**Spec**
1. Seret urutan, geser untuk mengeluarkan, FR-13 seluruhnya.

**Acceptance**
- [ ] AC-12-2 dan AC-13-1 sampai AC-13-6 terpenuhi.
- [ ] Uji TESTING §2 nomor 10 lolos.

**Tests:** Robolectric dengan pemutar palsu.

## Daftar cek keluar fase 3
- [ ] Semua Acceptance terpenuhi dan perintah `AGENTS.md` §4 lolos.
- [ ] Daftar cek `docs/SECURITY.md` §4 yang berlaku sudah dicentang.
- [ ] APK fase ini (`assemblePreview`) dikirim ke pemilik.
