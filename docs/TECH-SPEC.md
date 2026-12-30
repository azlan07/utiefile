# Tech spec: utiefile

Prinsip: satu modul `:app`, tanpa framework DI, sesedikit mungkin dependensi.

## 1. Stack (versi stabil terbaru per 2026-12-24, dicek di repositori Maven)
| Bagian | Pilihan |
|---|---|
| Bahasa | Kotlin 2.5.0, JDK 21 |
| Build | Gradle 9.9.4, Android Gradle Plugin 9.5.3, KSP 2.3.16 |
| SDK | `minSdk 26`, `compileSdk 37.2` (Compose 1.13 butuh 37.1 ke atas), `targetSdk 37` |
| UI | Compose BOM 2026.12.00 (Compose 1.13.1, Material3 1.5.0) |
| Pemutar | Media3 1.11.2 |
| Database | Room 2.8.5 |
| Preferensi | DataStore 1.3.0 |

Kecocokan Gradle, AGP, dan Kotlin terbukti di P1-T01, KSP dan Room di fase 2.

## 2. Allowed dependencies
- `androidx.compose:compose-bom` dengan `ui`, `foundation`, `animation`, `material3`: UI.
- `androidx.activity:activity-compose` 1.13.1, `androidx.core:core-ktx` 1.20.0, `androidx.lifecycle:lifecycle-viewmodel-compose` 2.11.1: dasar.
- `androidx.navigation:navigation-compose` 2.10.2: rute.
- `androidx.media3:media3-exoplayer`, `media3-session` 1.11.2: pemutaran, notifikasi.
- `androidx.room:room-runtime`, `room-compiler` (KSP): data.
- `androidx.datastore:datastore-preferences`: pengaturan.
- `androidx.profileinstaller:profileinstaller` 1.4.1: buka lebih cepat.
- `io.coil-kt.coil3:coil-compose`, `coil-video` 3.7.0: thumbnail. Modul jaringan ada di baris fase 5.
- `org.jetbrains.kotlinx:kotlinx-coroutines-android` 1.11.0.
- Uji: JUnit4, `org.robolectric:robolectric` 4.18.1, `io.github.takahirom.roborazzi` 1.83.0, `compose-ui-test-junit4`, `kotlinx-coroutines-test`, `room-testing`.

- Fase 5: `com.google.android.gms:play-services-auth` 22.0.0 (izin Drive), `com.squareup.okhttp3:okhttp` 5.5.1 (HTTP), `androidx.media3:media3-datasource-okhttp` (putar audio Drive), `coil-network-okhttp` (thumbnail Immich), `org.jetbrains.kotlinx:kotlinx-serialization-json` 1.13.0. Tanpa SDK Drive dan tanpa SDK Tailscale.

ZIP (cadangan folder terkunci dan unduhan folder) ditulis `SteadyZip` di atas `java.util.zip`. Ikon disalin sebagai vector, tanpa paket ikon.

## 3. Arsitektur
```
 UI (Compose)  ->  ViewModel  ->  Repository            ->  Sumber
 HomeScreen        HomeVM         StorageRepository         StorageStatsManager, MediaStore
 FilesScreen       FilesVM        FileRepository            java.nio.file, FileObserver
 CopySheet         OperationVM    FileOperator + Service    java.nio.file
 MusicScreen       MusicVM        MusicRepository           MediaStore -> Room
 PlayerScreen      PlayerVM       PlaybackController        MediaController -> PlaybackService (ExoPlayer)
 FilesScreen       FilesVM        DriveRepository           CloudHttp -> Drive API v3
 ImmichScreen      ImmichVM       ImmichApi                 CloudHttp -> Immich API
 FileSheets        FileActionsVM  CloudFiles, TransferQueue Drive, Immich, dan FileOperator
                                  ImmichConnector           ConnectivityManager, Tailscale (broadcast)
```
Semua dirakit di `AppContainer`, dibuat sekali di `RakApp : Application`.

## 4. Susunan repositori
```
app/src/main/
  AndroidManifest.xml
  res/font/archivo.ttf  res/values/strings.xml  res/drawable/ic_*.xml
  java/id/rak/app/
    RakApp.kt  AppContainer.kt  CloudContainer.kt  MainActivity.kt
    core/       FileKind.kt  Formatters.kt  NaturalOrder.kt  Permissions.kt
    data/db/    RakDatabase.kt  Entities.kt  Daos.kt
    data/files/ FileRepository.kt  FileOperator.kt  Disk.kt  Names.kt  TrashRepository.kt
                OperationManager.kt  OperationService.kt  MediaIndex.kt  SteadyZip.kt  FileSearch.kt
                FileCatalog.kt  MediaStoreFiles.kt  RecentFiles.kt  NewFiles.kt  ViewCache.kt
    data/storage/ StorageRepository.kt  Volumes.kt  Usage.kt  UsageRepository.kt  JunkScanner.kt  Cleaner.kt  ApkVersions.kt
    data/music/ MediaStoreAudio.kt  MusicRepository.kt  WaveformExtractor.kt  Covers.kt  CoverColors.kt  LrcParser.kt  PlaylistRepository.kt
    data/prefs/ SettingsRepository.kt  CloudSettings.kt  SecretStore.kt
    data/cloud/ CloudHttp.kt  UrlPolicy.kt  NetworkMonitor.kt  Transfers.kt  TransferQueue.kt  TransferJob.kt  CloudFiles.kt
    data/cloud/drive/   DriveAuth.kt  DriveApi.kt  DriveRepository.kt
    data/cloud/immich/  ImmichApi.kt  ImmichConnector.kt  ImmichTransfers.kt  TailscaleBridge.kt
    data/share/ QrCode.kt  ShareServer.kt  SharePage.kt  LocalAddresses.kt
    data/shrink/ ShrinkTool.kt  PictureShrink.kt  PdfShrink.kt  PdfFile.kt  OfficeShrink.kt
    data/vault/ VaultFormat.kt  VaultKeys.kt  Vault.kt  DeviceLock.kt
    playback/   PlaybackService.kt  PlaybackController.kt  QueueStore.kt  QueueFiles.kt  QueueItems.kt  ExternalAudio.kt  SleepTimer.kt
    playback/sound/ SoundSettings.kt  Filters.kt  SoundProcessor.kt  ReplayGain.kt  SoundControl.kt
    ui/theme/   Color.kt  Type.kt  Shape.kt  Motion.kt  RakTheme.kt
    ui/components/ (daftar di DESIGN §3)
    ui/shell/   RakShell.kt  Transitions.kt  FileScreens.kt  CloudScreens.kt  PlayerHost.kt  Routes.kt
    ui/{permission,home,files,search,clean,music,player,settings,immich,sound,share,vault,preview}/
app/src/test/java/id/rak/app/   uji unit, Robolectric, Roborazzi
app/src/test/screenshots/       gambar acuan
```

## 5. Alur utama
**Salin**
1. `FilesVM` mengirim `CopyRequest(sources, targetDir, move)` ke `FileOperator`.
2. `FileOperator` menghitung total, menolak jika ruang kurang atau tujuan di dalam sumber.
3. `OperationService` (foreground, `dataSync`) berjalan. `OperationManager` mengantrekan operasi, satu sekaligus. Tiap file ditulis ke `.RakTrash/parts` di volume tujuan, dicek ukurannya, lalu diganti nama secara atomik.
4. Bentrok menghentikan sementara lewat `CompletableDeferred<ConflictChoice>` yang dijawab lembar UI. Jika UI tertutup, notifikasi mengajak membuka aplikasi.
5. Selesai: `AppContainer.filesChanged(changes)` memberi tahu, berurutan, `QueueFiles` (lagu yang sedang diputar), `QueueStore`, `MusicRepository`, lalu `MediaIndex` yang meminta Android memindai jalurnya.

Pindah dalam satu volume memakai `Files.move(ATOMIC_MOVE)`. Jika gagal karena beda volume, dipakai jalur salin lalu hapus.

**Putar folder**
1. Layar folder mengambil audio di folder sesuai urutan tampil.
2. `PlayerHost.play(paths, start, shuffled, open)` memanggil `PlaybackController.play(...)`, lalu membuka pemutar penuh.
3. Tiap entri antrean punya `id`. `PlaybackService` (`MediaSessionService`) memuat alamat `rak://<id>/<nama file>`, dan `QueueFiles` menjawab file mana yang dibuka saat itu. Karena itu lagu yang diganti nama atau dipindah tetap berjalan. `handleAudioBecomingNoisy = true` dan fokus audio otomatis.
4. Acak menata ulang antrean itu sendiri: lagu sekarang tetap, sisanya diacak, dan urutan asal diingat di `queue_item.originalPosition`. Jadi lembar antrean selalu menunjukkan urutan yang benar-benar akan diputar.
5. `QueueStore` menyimpan antrean saat berubah, dan posisi tiap 5 detik serta saat jeda. Setelah dibuka ulang antrean kembali dalam keadaan jeda, tanpa membuka file dan tanpa notifikasi.
6. File yang tidak bisa diputar dilewati dan disebut namanya. Kalau tidak ada satu pun yang bisa, pemutar berhenti.

**Dok menjadi pemutar**
`PlayerSheet.progress` (0 sampai 1) adalah satu-satunya angka yang menggerakkan sudut, warna, sampul, dan isi. Dilepas di bawah 0,4 kembali ke dok, selain itu terbuka; sentilan cepat menang atas posisi. Angkanya hanya dibaca saat menggambar, jadi tarikan tidak menyusun ulang layar.

**Gelombang**
1. `WaveformExtractor` membaca lewat `MediaExtractor` dan `MediaCodec`, menghitung puncak RMS ke 57 wadah. Lagu panjang dicuplik: pembaca melompat ke tiap wadah dan hanya membaca sebagian kecil.
2. Hasil dinormalkan 0,1 sampai 1 dan disimpan di tabel `waveform`. Hanya satu ekstraksi sekaligus, dibatalkan saat lagu berganti.

**Seluruh HP sekaligus**
1. `FileCatalog` membaca `MediaStore.Files`, lalu menelusuri folder dan mengoreksi hasilnya. Perubahan oleh utiefile sendiri langsung masuk lewat `filesChanged`. `FileEntry.addedAt` berasal dari `DATE_ADDED`. Selama Android belum memindai sebuah file, barisnya tersembunyi (`is_pending`), dan waktunya diambil dari `ctime` di disk. Ganti nama dan pindah lewat utiefile tidak mengubahnya. `NewFiles` memilih 4 yang terbaru darinya.
2. `UsageRepository` (rak), `Cleaner` (Bersihkan), daftar per jenis, dan pencarian semuanya membaca katalog itu.
3. Duplikat: kelompokkan per ukuran, bandingkan 64 KB pertama, lalu seluruh isi. Berjalan hanya saat layar Bersihkan terbuka.

**Unggah dan unduh**
1. `TransferQueue.submit(...)` mencatat tiap file atau folder di tabel `transfer` lebih dulu, baru mendaftarkan operasinya. Permintaan yang dibuat tanpa internet pun tidak hilang saat Android menutup utiefile.
2. Saat gilirannya tiba, folder dibuka jadi daftar isinya (`Remote.open`), lalu file dikirim satu per satu. Sambungan putus ditunggu; hanya penolakan yang jelas dihitung gagal.
3. Unggahan Drive memakai alamat *resumable* yang disimpan di `uploadUrl`, jadi lanjut dari byte terakhir. Unduhan ditulis lewat `FileOperator.receive`, dengan aturan bentrok dan file setengah jadi yang sama seperti salin.
4. Selama ada yang menunggu, `TransferJob` membangunkan utiefile begitu jaringan kembali.
5. "Hanya lewat Wi-Fi", tidak ada internet, dan "masuk lagi" adalah `Hold`: operasi diam dan menyebut alasannya.

**File Drive dibuka di aplikasi lain** lewat salinan di `cacheDir/view` (`ViewCache`, maksimal 500 MB, yang terlama dibuang). Audio diputar langsung lewat `OkHttpDataSource`; lagu Drive tidak ikut dipulihkan ke antrean setelah utiefile ditutup.

**Tidur**
`SleepTimer` hidup di proses, `PlaybackService` memberinya pemutar. Untuk menit: volume turun 5 detik setelah waktunya habis, lalu jeda. Untuk "akhir lagu ini": volume turun di 5 detik terakhir dan `pauseAtEndOfMediaItems` menghentikan tepat di akhir lagu.

**Suara**
`SoundProcessor` duduk di `DefaultAudioSink` dan menghitung lima filter per sampel. `SoundControl` memberinya setelan yang tersimpan. Penguatan ReplayGain dibaca dari `Format.metadata` dan berganti tepat di batas lagu.

**Mengecilkan**
1. `shrinkPicture` membuka gambar sudah diperkecil (`inSampleSize`), jadi foto 200 MP pun muat di memori.
2. `PdfFile` membaca objek PDF langsung dari file yang dipetakan ke memori, dan membangun ulang daftar isi yang rusak. `shrinkPdf` menulis ulang hanya objek yang masih dipakai, dengan gambar baru dan aliran objek terkompresi. Hasilnya dibuka lagi dan jumlah halamannya dicocokkan sebelum diberi nama.
3. `shrinkOffice` mengganti isi `media/`. PNG yang menjadi JPG diikuti di `.rels` dan `[Content_Types].xml`.

`ShrinkTool` menjalankan ketiganya sebagai operasi biasa: ditulis ke `.RakTrash/parts`, disinkronkan, baru diberi nama. Saat mengganti, urutannya: file baru muncul, yang asli masuk Sampah, lalu yang baru mengambil namanya.

**ZIP**
`SteadyZip` punya dua `Deflater` yang tingkatnya tidak pernah berubah: satu yang mengecilkan, satu tanpa kompresi untuk isi yang sudah padat (foto, musik, video). Mengganti tingkat `Deflater` di antara dua entri merusak file berikutnya di Android 11.

**Kirim file dari Beranda**
`FileGroup.Sendable` membuka daftar semua file dari yang terbaru. Pilihannya ditaruh di `AppContainer.sending`, lalu `share` dibuka, sama seperti dari menu file.

**Mengunci**
1. "Kunci" di menu file menaruh pilihannya di `AppContainer.locking` lalu membuka `vault`. Setelah terbuka, lembar konfirmasi muncul.
2. `VaultViewModel` mengambil `VaultKey` saat itu juga dan mengirim operasi `Lock` ke `OperationManager`. Karena operasi memegang kuncinya sendiri, folder boleh terkunci lagi selagi operasi berjalan.
3. Tiap file ditulis terenkripsi ke `.RakTrash/parts`, dibaca ulang dan dicocokkan, dipindahkan ke `.utiefile-terkunci`, baru aslinya dihapus.
4. Mengembalikan memakai `FileOperator.receive`, dengan aturan bentrok yang sama seperti salin.
5. Cadangan `.utievault` berisi `kunci.json` dan semua file terkunci apa adanya. Kata sandi yang berlaku saat dibuat tetap berlaku untuk cadangan itu.

## 6. Izin manifest
`MANAGE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE` (maks. API 32), `WRITE_EXTERNAL_STORAGE` (maks. API 29), `READ_MEDIA_AUDIO`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, `QUERY_ALL_PACKAGES` (cek installer lama), `REQUEST_INSTALL_PACKAGES` (buka APK). `requestLegacyExternalStorage="true"` untuk API 29.

Izin ditambahkan saat fiturnya dibuat, bukan sekaligus. `ManifestTest` menyimpan daftar persisnya dan gagal jika ada izin yang terbawa dependensi.

Fase 5 menambah `INTERNET`, `ACCESS_NETWORK_STATE`, dan `<queries><package android:name="com.tailscale.ipn"/></queries>`. `usesCleartextTraffic="true"` diperlukan karena Android tidak bisa membatasi `http://` per rentang IP; batasnya ditegakkan oleh `UrlPolicy` (PRD §7.6).

Fase 7 menambah `ACCESS_LOCAL_NETWORK` (Android 17, diminta saat dipakai) dan `USE_BIOMETRIC` (Android tidak menanyakannya).

## 6a. Drive, Immich, dan Tailscale
**Drive** (REST v3, dicek terhadap discovery document revisi 20261215 dan sumber google-api-client 2.9.4)
1. `Identity.getAuthorizationClient(activity).authorize()` dengan cakupan `https://www.googleapis.com/auth/drive`. Hasilnya token akses satu jam; panggilan yang sama memberi token baru tanpa interaksi.
2. Cakupan `drive.file` tidak cukup: hanya memperlihatkan file yang dibuat atau dipilih lewat utiefile.
3. Cakupan penuh berstatus *restricted*. Dipakai lewat proyek Google Cloud milik pemilik dengan tipe pengguna **Personal**, yang menurut Google tidak butuh verifikasi dan tidak kedaluwarsa tiap 7 hari. Langkahnya di `docs/SETUP-DRIVE.md`.

**Immich** (spesifikasi OpenAPI v2.7.5 dan v4.0.1 sudah dibandingkan)
| Kebutuhan | Endpoint di bawah `/api` | Izin |
|---|---|---|
| Cek server | `GET /server/ping`, `GET /server/version` | tanpa kunci |
| Cek kunci | `GET /users/me` | `user.read` |
| Garis waktu | `GET /timeline/buckets`, `GET /timeline/bucket?timeBucket=` | `asset.read` |
| Gambar | `GET /assets/{id}/thumbnail?size=thumbnail` atau `preview` | `asset.view` |
| Unduh | `GET /assets/{id}/original` | `asset.download` |
| Album | `GET /albums`, isi lewat `/timeline/bucket?albumId=` | `album.read` |
| Unggah | `POST /assets/bulk-upload-check` dengan SHA-1, lalu `POST /assets` (multipart), header `x-immich-checksum` | `asset.upload` |
| Masuk album | `PUT /albums/{id}/assets` | `albumAsset.create` |

Perbedaan versi: 2.x mewajibkan `deviceAssetId` dan `deviceId` saat unggah, 4.x sudah menghapusnya. utiefile membaca `/server/version` dan hanya mengirimnya ke server 2.x.

**Tailscale.** Android hanya mengizinkan satu VPN aktif, jadi utiefile memakai aplikasi Tailscale yang terpasang, bukan menanam mesinnya.
```kotlin
// receiver com.tailscale.ipn.IPNReceiver diekspor oleh aplikasi Tailscale (dicek di kode sumbernya, 2026-12-24)
context.sendBroadcast(Intent("com.tailscale.ipn.CONNECT_VPN")
    .setClassName("com.tailscale.ipn", "com.tailscale.ipn.IPNReceiver"))
```
Status "VPN aktif" dibaca dari `NetworkCapabilities.TRANSPORT_VPN`. utiefile tidak bisa membedakan Tailscale dari VPN lain, jadi hasil ping tetap penentunya. Penyiapan pertama (masuk akun, izin VPN) dilakukan pengguna di aplikasi Tailscale.

**Android 17.** Aplikasi dengan `targetSdk` 37 butuh izin `ACCESS_LOCAL_NETWORK` untuk menghubungi perangkat di Wi-Fi yang sama. Izin itu diminta lewat tombol "Beri izin" di halaman Immich dan di layar kirim. Selama belum diberikan, alamat rumah tidak dicoba. Alamat Tailscale tidak terpengaruh.

## 6b. Server kirim
`http://<alamat HP>:8090/<kode>/`: `/` halaman daftar, `f/<n>` satu file (mendukung `Range`), `z/<n>` satu folder sebagai ZIP, `all` semuanya sebagai ZIP. ZIP dibuat sambil dikirim, tanpa salinan di HP.

## 7. Konvensi
Ukuran memakai basis 1000 dan koma desimal (`Formatters.size`). Tanggal: "hari ini", "kemarin", lalu `21 Des`. Log hanya di build debug dan tidak memuat isi file.

## 8. Rilis
R8 dan resource shrinking aktif, satu APK universal tanpa kode native sendiri. Versi `0.x` sampai semua fase selesai, lalu `1.0.0`. Pengiriman: file `.apk` langsung ke pemilik.

1. Naikkan `versionCode` dan `versionName`, tulis `CHANGELOG.md`.
2. `./gradlew :app:assembleRelease` dengan `keystore.properties` di akar proyek (ADR-039).
3. `scripts/check-apk.sh app/build/outputs/apk/release/app-release.apk`: ukuran, tanda tangan, izin, profil.
4. Kalau alur buka berubah besar: rekam ulang `app/src/main/baseline-prof.txt` dengan `scripts/baseline-profile.sh`.
