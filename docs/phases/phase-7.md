# Fase 7: Suara, kirim lewat Wi-Fi, folder terkunci

**Hasil:** utiefile 0.0.1 beta dengan tiga fitur baru.  
**Kebutuhan:** FR-21, FR-22, FR-23  
**Prasyarat:** fase 6 (kode selesai)  
**Di luar fase ini:** menerima file dari browser, thumbnail di folder terkunci, equalizer untuk aplikasi lain.

## P7-T01 Nama, credit, versi
**Files:** `app/build.gradle.kts`, `res/values/strings.xml`, `ui/settings/SettingsScreen.kt`, `README.md`, `CHANGELOG.md`, `docs/**`

**Spec**
1. Semua teks yang terlihat memakai `utiefile`; Pengaturan menampilkan versi dan "Dibuat oleh utiedev".
2. `versionName = "0.0.1 beta"`, `versionCode = 2` supaya bisa dipasang di atas 1.0.0.
3. `applicationId`, paket, dan `.RakTrash` tidak berubah (ADR-042).

**Acceptance**
- [x] Tidak ada "Rak" sebagai nama aplikasi di `strings.xml`.

## P7-T02 Suara
**Files:** `playback/sound/SoundSettings.kt`, `playback/sound/SoundProcessor.kt`, `playback/sound/ReplayGain.kt`, `playback/PlaybackService.kt`, `ui/sound/SoundPanel.kt`, `data/prefs/SettingsRepository.kt`

**Spec**
1. `SoundProcessor : BaseAudioProcessor` (PCM 16 bit) menghitung lima filter biquad. Pita terluar berupa *shelf*.
2. Sebelum filter, volume diturunkan sebesar puncak lengkung gabungan supaya tidak pecah.
3. Perubahan geseran dihaluskan per 256 sampel supaya tidak berbunyi klik.
4. ReplayGain dibaca di `ForwardingAudioSink.configure(...)` dari `Format.metadata`, lalu berlaku saat `onFlush`, jadi tepat di batas lagu juga saat tanpa jeda.

**Acceptance:** AC-21-1 sampai AC-21-4.

## P7-T03 Kirim lewat Wi-Fi
**Files:** `data/share/QrCode.kt`, `data/share/ShareServer.kt`, `data/share/SharePage.kt`, `data/share/LocalAddresses.kt`, `ui/share/ShareScreen.kt`, `ui/share/ShareViewModel.kt`

**Spec**
1. `ServerSocket` di port 8090 (atau yang bebas), hanya `GET` dan `HEAD`, kepala permintaan maksimal 8 KB, batas tunggu 15 detik, 8 sambungan sekaligus.
2. Kode: 10 huruf acak dari `SecureRandom` tanpa huruf yang mirip.
3. Sambungan yang masuk lewat alamat selain Wi-Fi, hotspot, dan Ethernet ditutup.
4. Android 17: minta `ACCESS_LOCAL_NETWORK` dulu.

**Acceptance:** AC-22-1 sampai AC-22-6.

## P7-T04 Folder terkunci
**Files:** `data/vault/VaultFormat.kt`, `data/vault/VaultKeys.kt`, `data/vault/Vault.kt`, `data/vault/DeviceLock.kt`, `ui/vault/VaultScreen.kt`, `ui/vault/VaultViewModel.kt`

**Spec**
1. Letak: `<memori internal>/.utiefile-terkunci/`. `kunci.json` berisi kunci utama yang dibungkus kata sandi (PBKDF2-HMAC-SHA256, 600.000 putaran). Tiap file `<uuid>.utk`.
2. Format `.utk`: `UTK1`, salt 16 byte, panjang metadata 4 byte, lalu bagian-bagian AES-256-GCM 64 KB. Kunci per file dari HMAC-SHA256(kunci utama, salt). Nonce: nomor bagian + tanda bagian terakhir.
3. Pembungkus kedua: kunci Android Keystore yang hanya bekerja 30 detik setelah kunci layar HP dibuka, disimpan di `filesDir`.
4. Semua pekerjaan panjang lewat `OperationManager`; menulis lewat `Disk.newPart` dan `FileOperator.receive`.
5. Folder itu terlindung seperti `.RakTrash` (SECURITY §2).

6. Pekerjaan yang diantrekan memegang `VaultKey` sendiri, jadi folder boleh terkunci selagi berjalan.

**Acceptance:** AC-23-1 sampai AC-23-7.

## P7-T05 Rilis beta
**Acceptance**
- [x] Perintah `AGENTS.md` §4 lolos, daftar cek SECURITY §4 dicentang.
- [x] APK rilis dicoba di emulator: equalizer saat lagu berjalan, unduh dari browser, kunci dan kembalikan file.
- [ ] Belum diuji di perangkat: sidik jari, kirim antar HP sungguhan, Android 17.
