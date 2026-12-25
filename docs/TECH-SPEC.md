# Tech spec: Rak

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

Kecocokan Gradle, AGP, dan Kotlin terbukti di P1-T01. KSP dibuktikan saat pertama dipakai (P2-T05). Jika tidak cocok, turunkan ke pasangan terdekat dan catat di `docs/DECISIONS.md`.

## 2. Allowed dependencies
- `androidx.compose:compose-bom` dengan `ui`, `foundation`, `animation`, `material3`: UI.
- `androidx.activity:activity-compose` 1.13.1, `androidx.core:core-ktx` 1.20.0, `androidx.lifecycle:lifecycle-viewmodel-compose` 2.11.1: dasar.
- `androidx.navigation:navigation-compose` 2.10.2: rute.
- `androidx.media3:media3-exoplayer`, `media3-session`: pemutaran, notifikasi.
- `androidx.room:room-runtime`, `room-ktx`, `room-compiler` (KSP): data.
- `androidx.datastore:datastore-preferences`: pengaturan.
- `androidx.work:work-runtime-ktx` 2.12.0: bersihkan Sampah berkala.
- `androidx.palette:palette-ktx` 1.1.0: warna sampul.
- `androidx.profileinstaller:profileinstaller` 1.4.1: buka lebih cepat.
- `io.coil-kt.coil3:coil-compose`, `coil-video` 3.7.0: thumbnail. Modul jaringan baru masuk di fase 5.
- `org.jetbrains.kotlinx:kotlinx-coroutines-android` 1.11.0.
- Uji: JUnit4, `org.robolectric:robolectric` 4.18.1, `io.github.takahirom.roborazzi` 1.83.0, `compose-ui-test-junit4`, `kotlinx-coroutines-test`, `room-testing`.

- Fase 5: `com.google.android.gms:play-services-auth` 22.0.0 (izin Drive), `com.squareup.okhttp3:okhttp` (HTTP), `androidx.media3:media3-datasource-okhttp` (putar audio Drive), `coil-network-okhttp` (thumbnail Immich), `org.jetbrains.kotlinx:kotlinx-serialization-json`. Versi OkHttp dan serialization ditetapkan di P5-T01. Tanpa SDK Drive dan tanpa SDK Tailscale.

ZIP memakai `java.util.zip`. Ikon disalin sebagai vector, tanpa paket ikon.

## 3. Arsitektur
```
 UI (Compose)  ->  ViewModel  ->  Repository            ->  Sumber
 HomeScreen        HomeVM         StorageRepository         StorageStatsManager, MediaStore
 FilesScreen       FilesVM        FileRepository            java.nio.file, FileObserver
 CopySheet         OperationVM    FileOperator + Service    java.nio.file
 MusicScreen       MusicVM        MusicRepository           MediaStore -> Room
 PlayerScreen      PlayerVM       PlaybackController        MediaController -> PlaybackService (ExoPlayer)
 FilesScreen       FilesVM        DriveRepository           CloudHttp -> Drive API v3
 ImmichScreen      ImmichVM       ImmichRepository          CloudHttp -> Immich API
                                  ImmichConnector           ConnectivityManager, Tailscale (broadcast)
```
Semua dirakit di `AppContainer`, dibuat sekali di `RakApp : Application`.

## 4. Susunan repositori
```
app/src/main/
  AndroidManifest.xml
  res/font/archivo.ttf  res/values/strings.xml  res/drawable/ic_*.xml
  java/id/rak/app/
    RakApp.kt  AppContainer.kt  MainActivity.kt
    core/       FileKind.kt  Formatters.kt  NaturalOrder.kt  Permissions.kt
    data/db/    RakDatabase.kt  Entities.kt  Daos.kt
    data/files/ FileRepository.kt  FileOperator.kt  ConflictPolicy.kt  TrashRepository.kt
                ZipTool.kt  OperationService.kt  FileSearch.kt
    data/storage/ StorageRepository.kt  JunkScanner.kt
    data/music/ MusicRepository.kt  WaveformExtractor.kt  CoverColors.kt  LrcParser.kt
    data/prefs/ SettingsRepository.kt  SecretStore.kt
    data/cloud/ CloudHttp.kt  UrlPolicy.kt  TransferQueue.kt
    data/cloud/drive/   DriveAuth.kt  DriveApi.kt  DriveRepository.kt
    data/cloud/immich/  ImmichApi.kt  ImmichRepository.kt  ImmichConnector.kt  TailscaleBridge.kt
    playback/   PlaybackService.kt  PlaybackController.kt  QueueStore.kt  SleepTimer.kt
    ui/theme/   Color.kt  Type.kt  Shape.kt  Motion.kt  RakTheme.kt
    ui/components/ (daftar di DESIGN §3)
    ui/shell/   RakShell.kt  Routes.kt
    ui/{permission,home,files,search,clean,music,player,settings,immich}/
app/src/test/java/id/rak/app/   uji unit, Robolectric, Roborazzi
app/src/test/screenshots/       gambar acuan
```

## 5. Alur utama
**Salin**
1. `FilesVM` mengirim `CopyRequest(sources, targetDir, move)` ke `FileOperator`.
2. `FileOperator` menghitung total, menolak jika ruang kurang atau tujuan di dalam sumber.
3. `OperationService` (foreground, `dataSync`) berjalan. Tiap file ditulis ke `.nama.rakpart`, dicek ukurannya, lalu diganti nama secara atomik.
4. Bentrok menghentikan sementara lewat `CompletableDeferred<ConflictChoice>` yang dijawab lembar UI. Jika UI tertutup, notifikasi mengajak membuka aplikasi.
5. Selesai: `MediaScannerConnection` memindai jalur yang berubah, dan `MusicRepository.onPathsMoved(map)` memperbarui jalur lagu.

Pindah dalam satu volume memakai `Files.move(ATOMIC_MOVE)`. Jika gagal karena beda volume, dipakai jalur salin lalu hapus.

**Putar folder**
1. `FilesVM` mengambil audio di folder sesuai urutan tampil.
2. `PlaybackController.play(paths, startIndex, source = Folder(path))`.
3. `PlaybackService` (`MediaSessionService`) memuat `MediaItem` dengan `Uri.fromFile`, `handleAudioBecomingNoisy = true`, dan fokus audio otomatis.
4. `QueueStore` menyimpan antrean dan posisi tiap 5 detik dan saat jeda.

**Gelombang**
1. `WaveformExtractor` membaca lewat `MediaExtractor` dan `MediaCodec`, menghitung puncak RMS ke 57 wadah.
2. Hasil dinormalkan 0,1 sampai 1 dan disimpan di tabel `waveform`. Hanya satu ekstraksi sekaligus, dibatalkan saat lagu berganti.

## 6. Izin manifest
`MANAGE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE` (maks. API 32), `WRITE_EXTERNAL_STORAGE` (maks. API 29), `READ_MEDIA_AUDIO`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, `QUERY_ALL_PACKAGES` (cek installer lama), `REQUEST_INSTALL_PACKAGES` (buka APK). `requestLegacyExternalStorage="true"` untuk API 29.

Izin ditambahkan saat fiturnya dibuat, bukan sekaligus. `ManifestTest` menyimpan daftar persisnya dan gagal jika ada izin yang terbawa dependensi.

Fase 5 menambah `INTERNET`, `ACCESS_NETWORK_STATE`, dan `<queries><package android:name="com.tailscale.ipn"/></queries>`. `usesCleartextTraffic="true"` diperlukan karena Android tidak bisa membatasi `http://` per rentang IP; batasnya ditegakkan oleh `UrlPolicy` (PRD §7.6).

## 6a. Drive, Immich, dan Tailscale
**Drive** (REST v3, dicek terhadap dokumentasi di P5-T02)
1. `Identity.getAuthorizationClient(activity).authorize()` dengan cakupan `https://www.googleapis.com/auth/drive`. Hasilnya token akses satu jam; panggilan yang sama memberi token baru tanpa interaksi.
2. Cakupan `drive.file` tidak cukup: hanya memperlihatkan file yang dibuat atau dipilih lewat Rak.
3. Cakupan penuh berstatus *restricted*. Dipakai lewat proyek Google Cloud milik pemilik dengan tipe pengguna **Personal**, yang menurut Google tidak butuh verifikasi dan tidak kedaluwarsa tiap 7 hari. Langkahnya di P5-T02.

**Immich** (spesifikasi OpenAPI v2.7.5 dan v4.0.1 sudah dibandingkan)
| Kebutuhan | Endpoint di bawah `/api` | Izin |
|---|---|---|
| Cek server | `GET /server/ping`, `GET /server/version` | tanpa kunci |
| Cek kunci | `GET /users/me` | `user.read` |
| Garis waktu | `GET /timeline/buckets`, `GET /timeline/bucket?timeBucket=` | `asset.read` |
| Gambar | `GET /assets/{id}/thumbnail?size=thumbnail` atau `preview` | `asset.view` |
| Unduh | `GET /assets/{id}/original` | `asset.download` |
| Album | `GET /albums`, isi lewat `/timeline/bucket?albumId=` | `album.read` |
| Unggah | `POST /assets` (multipart), header `x-immich-checksum` SHA-1 | `asset.upload` |

Perbedaan versi: 2.x mewajibkan `deviceAssetId` dan `deviceId` saat unggah, 4.x sudah menghapusnya. Rak membaca `/server/version` dan hanya mengirimnya ke server 2.x.

**Tailscale.** Android hanya mengizinkan satu VPN aktif, jadi Rak memakai aplikasi Tailscale yang terpasang, bukan menanam mesinnya.
```kotlin
// receiver com.tailscale.ipn.IPNReceiver diekspor oleh aplikasi Tailscale (dicek di kode sumbernya, 2026-12-24)
context.sendBroadcast(Intent("com.tailscale.ipn.CONNECT_VPN")
    .setClassName("com.tailscale.ipn", "com.tailscale.ipn.IPNReceiver"))
```
Status "VPN aktif" dibaca dari `NetworkCapabilities.TRANSPORT_VPN`. Rak tidak bisa membedakan Tailscale dari VPN lain, jadi hasil ping tetap penentunya. Penyiapan pertama (masuk akun, izin VPN) dilakukan pengguna di aplikasi Tailscale.

## 7. Konvensi
Ukuran memakai basis 1000 dan koma desimal (`Formatters.size`). Tanggal: "hari ini", "kemarin", lalu `21 Des`. Log hanya di build debug dan tidak memuat isi file.

## 8. Rilis
R8 dan resource shrinking aktif, satu APK universal tanpa kode native sendiri. Versi `0.x` sampai semua fase selesai. Pengiriman: file `.apk` langsung ke pemilik.
