# Design system: utiefile

Acuan visual: https://claude.ai/artifact/6ase8NGdwzv4NceVwCNhHr. Kode di sini menunjukkan maksud; cek API pada versi yang terpasang.

## 1. Prinsip
1. **Batang tegak adalah ciri khasnya.** Dipakai hanya untuk rak, gelombang, dan progres. Bagian lain tenang.
2. **Warna berarti jenis file.** Warna jenis tidak dipakai sebagai hiasan. Hanya layar pemutar yang mengikuti sampul.
3. **Daftar tanpa kartu.** Baris duduk langsung di latar.
4. **Jempol dulu.** Aksi utama ada di separuh bawah layar.
5. **Warna tidak pernah sendirian.** Selalu ada teks atau ikon.

## 2. Token

### 2.1 Warna: `ui/theme/Color.kt`
```kotlin
@Immutable
data class RakColors(
    val ground: Color, val surface: Color, val surfaceHigh: Color, val selected: Color,
    val ink: Color, val inkMuted: Color, val line: Color,
    val primary: Color, val onPrimary: Color,
    /** The front of a folder, and what shows behind it. */
    val folder: Color, val folderBack: Color,
    /** Text buttons on an [ink] bar. */
    val accentOnInk: Color,
    val spines: Map<FileKind, SpineColor>,
)

/** [on] is the text colour that stays readable on [fill]. */
@Immutable
data class SpineColor(val fill: Color, val on: Color)

/** Neutral on purpose: black stays black on every screen, without a tint. */
private val Ink = Color(0xFF0A0A0A)

val LightRak = RakColors(
    ground = Color(0xFFF3F6FB), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFE2E9F4),
    selected = Color(0xFFD3E4FF), ink = Ink, inkMuted = Color(0xFF4B5566), line = Color(0xFFCBD4E1),
    primary = Color(0xFF0F5AE8), onPrimary = Color(0xFFFFFFFF), folder = Color(0xFF5BA3FF), folderBack = Color(0xFF1E6FEB),
    accentOnInk = Color(0xFF8DBBFF),
    spines = mapOf(
        FileKind.Photo to SpineColor(Color(0xFFFFB930), Ink),
        FileKind.Video to SpineColor(Color(0xFFD9303E), Color.White),
        FileKind.App to SpineColor(Color(0xFF16235A), Color.White),
        FileKind.Audio to SpineColor(Color(0xFF0F5AE8), Color.White),
        FileKind.Other to SpineColor(Color(0xFFF7A9C1), Ink),
        FileKind.Document to SpineColor(Color(0xFFB5D3FF), Ink),
    ),
)

/** The ground is true black, so that OLED screens switch it off. */
val DarkRak = RakColors(
    ground = Color.Black, surface = Color(0xFF141517), surfaceHigh = Color(0xFF25272B),
    selected = Color(0xFF14315F), ink = Color(0xFFF4F6F9), inkMuted = Color(0xFFA9B0BB), line = Color(0xFF33363C),
    primary = Color(0xFF7DB1FF), onPrimary = Color(0xFF001A41), folder = Color(0xFF5B9DFF), folderBack = Color(0xFF2F67CC),
    accentOnInk = Color(0xFF0F55D6),
    spines = mapOf(
        FileKind.Photo to SpineColor(Color(0xFFFFC44D), Ink),
        FileKind.Video to SpineColor(Color(0xFFFF7070), Ink),
        FileKind.App to SpineColor(Color(0xFF4A5FC4), Color.White),
        FileKind.Audio to SpineColor(Color(0xFF7DB1FF), Ink),
        FileKind.Other to SpineColor(Color(0xFFFFB3CB), Ink),
        FileKind.Document to SpineColor(Color(0xFFC7DBF7), Ink),
    ),
)

val LocalRakColors = staticCompositionLocalOf { LightRak }
```
**Biru** adalah warna aplikasi: tombol, tab aktif, folder, dan musik. **Hitam** netral tanpa rona: `#0A0A0A` untuk teks, `#000000` untuk latar gelap. Tidak ada hijau di antarmuka; sampul album tetap memakai warnanya sendiri.

Kontras terhitung: teks kedua di latar 6,95:1 (terang) dan 9,61:1 (gelap), di baris terpilih 5,85:1 dan 5,88:1; teks di punggung 4,73:1 sampai 14,77:1. Dijaga oleh `ContrastTest`.

### 2.2 Huruf: `ui/theme/Type.kt`
Archivo (lisensi OFL), satu file variabel 659 KB di `res/font/archivo.ttf`, dengan sumbu lebar 62 sampai 125 dan tebal 100 sampai 900.
```kotlin
@OptIn(ExperimentalTextApi::class)
private fun archivo(weight: Int, width: Float) = FontFamily(
    Font(R.font.archivo, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)))
)
object RakType {
    val displayTitle = TextStyle(fontFamily = archivo(700, 112f), fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp)
    val playerTitle  = TextStyle(fontFamily = archivo(700, 112f), fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp)
    val sheetTitle   = TextStyle(fontFamily = archivo(700, 110f), fontSize = 22.sp, lineHeight = 28.sp)
    val section      = TextStyle(fontFamily = archivo(700, 106f), fontSize = 17.sp, lineHeight = 24.sp)
    val rowTitle     = TextStyle(fontFamily = archivo(600, 100f), fontSize = 16.sp, lineHeight = 22.sp)
    val rowMeta      = TextStyle(fontFamily = archivo(400, 100f), fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum")
    val button       = TextStyle(fontFamily = archivo(650, 100f), fontSize = 16.sp, lineHeight = 22.sp)
    val segment      = TextStyle(fontFamily = archivo(600, 92f),  fontSize = 15.sp, lineHeight = 20.sp)
    val spine        = TextStyle(fontFamily = archivo(700, 78f),  fontSize = 17.sp, lineHeight = 20.sp)
    val fileTile     = TextStyle(fontFamily = archivo(750, 70f),  fontSize = 13.sp, lineHeight = 16.sp)
}
```

### 2.3 Bentuk dan jarak: `ui/theme/Shape.kt`
| Token | Nilai | Dipakai untuk |
|---|---|---|
| `spine` | 4 dp, sudut atas saja | Punggung rak |
| `tile` | 6 dp | Tile file, sampul kecil |
| `box` | 12 dp | Sampul besar, kotak tempat |
| `action` | 16 dp | Baris aksi, tombol jeda kecil |
| `fab` | 20 dp | Tombol tambah |
| `sheet` | 28 dp | Dok, lembar, tombol jeda besar |
| `full` | 50% | Aksi utama, tab aktif, file terpilih |

Jarak: 4, 8, 12, 16, 24, 32 dp. Tepi layar 24 dp. Baris: file 68 dp, lagu 66 dp, pengaturan 72 dp.

### 2.4 Gerak: `ui/theme/Motion.kt`
```kotlin
object RakMotion {
    val press  = spring<Float>(dampingRatio = 0.6f,  stiffness = 500f) // putar/jeda: lingkaran <-> kotak bulat
    val select = spring<Float>(dampingRatio = 0.6f,  stiffness = 600f) // tile -> lingkaran centang
    val tab    = spring<Float>(dampingRatio = 0.7f,  stiffness = 400f) // tab aktif melebar
    val player = spring<Float>(dampingRatio = 0.85f, stiffness = 380f) // dok -> layar pemutar
    val fade   = tween<Float>(durationMillis = 200)                    // warna dan pudar
    val leave  = tween<Float>(durationMillis = 90)                     // yang pergi, memberi tempat
    val tint   = tween<Float>(durationMillis = 400)                    // warna yang ikut sampul, baris yang disorot
    val page   = tween<Float>(durationMillis = 340, CubicBezierEasing(0.2f, 0f, 0f, 1f)) // folder dan halaman yang dibuka
    val appear = tween<Float>(durationMillis = 200, delayMillis = 60)  // isi halaman baru, setelah yang lama hampir hilang
    val follow = tween<Float>(320, delayMillis = 60 * urutan)          // bagian halaman yang muncul bergiliran
    val arrive = tween<Float>(durationMillis = 700, LinearEasing)      // rak di Beranda, sekali setelah dibuka
}
const val BACK_SHRINKS = 0.12f // pemutar dan foto Immich mengecil sejauh ini selama gestur kembali ditarik
```
**Membuka folder** (`ui/shell/Transitions.kt`): halaman baru membesar dari 86% dengan titik pusat di tempat jari mengetuk, yang lama membesar ke 106% dan hilang dalam 90 ms, supaya dua daftar tidak bertumpuk. Kembali: arah sebaliknya, ke titik yang sama. Yang tidak dibuka dengan jari di halaman itu (tab, lompatan dari pemutar) hanya memudar.

**Membuka aplikasi:** di Android 12 ke atas tanda putar jatuh ke dalam "u" (360 ms), lalu logonya melebur ke layar pertama (260 ms). Layar pertama naik 28 dp, dan punggung rak muncul dari papan satu per satu.

**Pratinjau gambar:** membesar dari 82% dengan pegas `player`.

**Gerak kecil** (`ui/components/Moving.kt`), dipakai bersama supaya semua komponen bergerak dengan cara yang sama:
| Fungsi | Gerak | Dipakai di |
|---|---|---|
| `yields` | Mengecil ke 96% selama ditekan, kembali dengan pegas `press` | `RakButton`, `CornerButton`, `PlayAllButton`, kartu dan kotak di Beranda, album, tombol pemutar |
| `comesUp` | Memudar masuk sambil naik 20 dp, sekali saja | Bagian Beranda bergiliran, `EmptyState`, kode QR |
| `FadingText` | Kata lama memudar, yang baru masuk | Angka dan keterangan di Beranda |
| `fades` | Isi lama hilang dalam 90 ms, yang baru masuk dalam 200 ms | Memuat ke daftar, daftar ke kisi, tab ke bilah aksi, judul di dok |
| `sideways` | Isi baru datang dari sisi tabnya, 1/8 lebar | Tab Musik dan Immich |
| `popIn`, `popOut` | Membesar dari 50% | Tanda centang di kisi, tombol tambah |

Selain itu: latar baris terpilih dan gambar kecil memudar masuk, pemutar mini naik dari dok, dan tanda suka berdenyut sekali saat lagu disukai.

**Judul yang mengecil** (`CollapsingTitle`): judul besar terdorong ke atas oleh daftar dan berganti menjadi judul kecil di baris tombol. Kalau dilepas di tengah, ia menuju yang terdekat. Tombol tambah pergi selama daftar digulir ke bawah dan kembali begitu digulir ke atas.

**Getar halus:** segmen, sakelar, dan tiap langkah batang equalizer. Mengikuti setelan getar Android.

Jika animasi dimatikan di pengaturan Android, setiap perpindahan langsung ke keadaan akhir (ADR-037). Tidak ada animasi yang berulang sendiri kecuali posisi gelombang saat lagu berjalan.

## 3. Komponen
| Komponen | File | Aturan |
|---|---|---|
| `StorageShelf` | `ui/components/StorageShelf.kt` | §4 |
| `Dock` | `ui/components/Dock.kt` | Pemutar mini 60 dp + tab 52 dp. Saat memilih file, tab diganti 5 aksi. Tersembunyi jika antrean kosong, tab tetap ada |
| `Waveform` | `ui/components/Waveform.kt` | 57 batang (pemutar) atau 38 (mini), jarak 3 dp, tinggi minimal 3 dp, digambar di `Canvas` |
| `FileRow`, `FileCell` | `ui/components/FileRow.kt` | Ikon file atau thumbnail di kiri. Terpilih: di daftar ikonnya menjadi lingkaran centang, di kisi centangnya di pojok supaya ikonnya tetap terbaca |
| `FileFace` | `ui/components/FileIcon.kt` | Muka sebuah file: thumbnail untuk foto dan video di HP (video dengan tanda putar), selain itu `FileIcon`. Dipakai di daftar, kisi, dan Beranda |
| `FileIcon` | `ui/components/FileIcon.kt` | Selembar kertas dengan sudut terlipat dalam warna jenisnya, tanda isinya, dan ekstensinya (paling panjang 5 huruf). Ekstensi yang tidak dikenal tampil besar tanpa tanda. Tinggi 46 dp di daftar, 52 dp di Beranda (96 dp di huruf besar), 76 dp di kisi |
| `FolderIcon` | `ui/components/FileIcon.kt` | Map biru: belakang `folderBack` dengan lidah, depan `folder` |
| `SongRow` | `ui/components/SongRow.kt` | Sampul 48 dp, durasi di kanan |
| `Block` | `ui/components/Block.kt` | Baris dikelompokkan dalam satu blok `surface`: tepi luar 8 dp, sudut luar 20 dp, sudut dalam 4 dp, celah 2 dp di antara baris. Teksnya tetap sejajar di 24 dp. Dipakai semua daftar dan Pengaturan |
| `CollapsingTitle` | `ui/components/CollapsingTitle.kt` | §2.4 |
| `SegmentRow` | `ui/components/SegmentRow.kt` | Aktif: `ink`, bulat penuh. Tidak aktif: `surfaceHigh`, 10 dp |
| `PlayButton` | `ui/components/PlayButton.kt` | Jeda: radius 28 dp. Berhenti: 44 dp (bulat penuh) |
| `RakSheet` | `ui/components/RakSheet.kt` | Lembar bawah, latar gelap 56% |
| `AlbumShelf` | `ui/components/AlbumShelf.kt` | Satu sampul 178 dp + 4 punggung 38 dp |
| `CoverArt` | `ui/components/CoverArt.kt` | Gambar di dalam file, lalu `cover.jpg` di foldernya, lalu sampul gambar (5 pola x 5 palet, ADR-021) |
| `CoverStack` | `ui/player/CoverStack.kt` | Sampul 296 dp + punggung 14 dp lagu berikutnya. Digeser seperti membalik piringan hitam |
| `PlayAllButton` | `ui/components/PlayAllButton.kt` | Tinggi 56 dp, dua bagian: putar dan acak (72 dp), jarak 4 dp |
| `LyricsPane` | `ui/player/LyricsPane.kt` | Menggantikan sampul. Baris sekarang putih penuh di tengah, lainnya 62%. Digulir jari: berhenti mengikuti 3 detik. Ketuk baris untuk lompat |
| `Reorder` | `ui/components/Reorder.kt` | Seret pegangan untuk mengubah urutan, daftar ikut bergulir di tepi |
| `CornerButton` | `ui/components/CornerButton.kt` | Satu tombol tambah di kanan bawah, 60 dp, `ink` |
| `StatusCard` | `ui/settings/StatusCard.kt` | Keadaan sambungan. Baik: latar `selected`. Perlu tindakan: latar `ink` dengan satu tombol |
| `DriveBanner` | `ui/files/DriveNotes.kt` | "Terakhir diperbarui ..." atau "Masuk lagi" di atas daftar Drive |
| `ShotViewer` | `ui/immich/ShotViewer.kt` | Foto Immich satu layar penuh, selalu hitam: geser, cubit, ketuk dua kali. Menutupi dok |
| `SoundPanel` | `ui/sound/SoundPanel.kt` | Lima batang nada seperti punggung rak, digeser naik turun. Dipakai di Pengaturan dan pemutar |
| `PicturePreview` | `ui/preview/PicturePreview.kt` | Gambar di atas hitam 92%, nama dan ukuran di atas, aksi di bawah: empat sebaris, dua sebaris di huruf besar |
| `MusicCard` | `ui/home/Features.kt` | Kartu selebar layar dalam warna sampul lagu terakhir: sampul rata kiri, judul, artis, tombol putar dan acak. Belum ada yang diputar: ajakan dan tombol acak |
| `NewFiles` | `ui/home/NewFiles.kt` | "File terbaru": empat kotak sebaris dengan `FileFace`, di bawahnya nama dan foldernya. Ketuk: buka foldernya, filenya disorot. Tekan lama gambar: pratinjau. Belum terhitung: empat kotak kosong setinggi aslinya. Tidak ada file: bagiannya hilang. Huruf besar: dua sebaris |
| `Features` | `ui/home/Features.kt` | Empat kartu berwarna jenisnya di rak, dua sebaris: Equalizer (`Audio`), Kecilkan file (`Photo`), Kirim file (`Other`), Terkunci (`App`). Masing-masing gambar 64 dp di atas papan 3 dp. Huruf besar: kartu bersusun |
| `PlaceBox` | `ui/home/HomeScreen.kt` | Tempat di Beranda: ikon, nama, dan keadaannya, dua sebaris |
| `ShrinkSheet` | `ui/files/FileSheets.kt` | Tiga tingkat di `SegmentRow` dengan satu kalimat per tingkat, kotak centang "Ganti file aslinya", lalu satu tombol |
| `EmptyState` | `ui/components/EmptyState.kt` | Judul, satu kalimat, satu aksi bila ada |

**Logo:** huruf "u" (`#FFFFFF`) yang menampung tanda putar (`#FFB930`) di atas `#0F5AE8`. Satu tebal garis, tanpa bayangan dan gradasi. File: `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `splash_icon.xml`; versi gambar di `docs/images/logo.png`.

Ikon: Material Symbols Rounded, 24 dp, disimpan sebagai vector drawable (hanya yang dipakai).

## 4. Rumus rak
```
W = lebar layar - 48 dp;  tersedia = W - 5*3 (jarak) - 20 (ruang punggung miring)
lebar_i = 30 + (tersedia - 6*30) * ukuran_i / jumlah_ukuran
```
Contoh W = 342: Foto 77, Video 67, Aplikasi 49, Musik 44, Lainnya 35, Dokumen 33 dp.
Tinggi tetap per jenis supaya ritmenya seperti rak asli dan **bukan data**: 180, 168, 150, 176, 138, 158 dp. Urut dari ukuran terbesar. Punggung terakhir miring 7 derajat ke kiri. Garis rak 6 dp warna `ink`.

## 5. Layar
| Layar | Artboard | Rute |
|---|---|---|
| Izin | Izin pertama kali | `permission` |
| Beranda | Beranda | `home` |
| Jelajah, pilih | Jelajah folder, Pilih banyak file | `files?path=` |
| Lembar operasi | Salin dan file bentrok | lembar |
| Cari | Cari file dan lagu | `search` |
| Bersihkan, duplikat | Bersihkan penyimpanan | `clean`, `duplicates` |
| Daftar per jenis | (memakai layar Jelajah) | `list/{jenis}` |
| Musik | Pustaka musik, Album | `music`, `songs/{tab}?key=` |
| Pemutar, antrean | Sedang diputar, Antrean | lapisan di atas dok |
| Pengaturan | Pengaturan | `settings` |
| Google Drive | Google Drive | `drive?id=`, `drive/search` |
| Setelan Drive | (tidak ada di mockup) | `settings/drive` |
| Immich | Immich | `immich`, `immich/album?id=&name=` |
| Setelan Immich | Sambungan Immich | `settings/immich?fix=` |
| Suara | (tidak ada di mockup) | `settings/sound` |
| Kirim lewat Wi-Fi | (tidak ada di mockup) | `share` |
| Terkunci | (memakai baris Jelajah) | `vault?path=` |
| Kecilkan file, Kirim file | (tidak ada di mockup) | `list/Shrinkable`, `list/Sendable`, dok memakai `PasteBar` |
| Pratinjau gambar | (tidak ada di mockup) | lapisan di atas dok |

Setiap layar punya keadaan: memuat (kerangka, muncul setelah 200 ms), kosong, galat, dan tanpa izin.

## 6. Aksesibilitas
- Area sentuh ≥ 48 dp. Pengecualian: punggung rak minimal 30 dp lebar dengan tinggi ≥ 138 dp; jenis yang sama selalu bisa dicapai lewat pencarian dengan saringan.
- Tile file mengumumkan "Pilih, nama file". Gelombang memakai semantik slider. Rak diumumkan per punggung: "Foto, 31,4 GB".
- Di atas ukuran huruf 130%, yang biasanya berdampingan pindah ke bawah (`hasLargeText()`), dan grid file memakai kolom minimal 140 dp.
- Nama dari pengguna (file, lagu, album) boleh disingkat dengan "…"; teks dari Rak tidak boleh. `assertAccessible` memeriksa nama tombol, ukuran sentuh, dan potongan teks di setiap uji gambar.
- Pada ukuran huruf ≥ 150%, segmen dan tab dok boleh digulir menyamping; tidak ada teks penting yang terpotong.

## 7. Teks UI
Nada: sapaan "kamu", kalimat pendek, kata kerja jelas, tanpa permintaan maaf.
| Kunci | Teks |
|---|---|
| `files_empty_title` / `body` | Folder ini masih kosong / Pindahkan file ke sini, atau buat folder baru dengan tombol tambah. |
| `search_empty_title` / `body` | Tidak ada yang cocok / Coba kata yang lebih pendek, atau ganti saringan ke Semua. |
| `music_empty_title` / `body` | Belum ada lagu / Salin file musik ke HP ini, lalu buka lagi tab Musik. |
| `permission_body_1` | utiefile perlu izin mengelola file supaya bisa menampilkan, memindahkan, dan memutar isi HP ini. |
| `permission_body_2` | File kamu tetap di HP ini, kecuali kamu sendiri yang menghubungkan Google Drive atau Immich. |
| `trash_undo` | %d file dipindah ke Sampah · Urungkan |
| `error_no_space` | Ruang kurang %s. Kosongkan dulu, lalu coba lagi. |
| `error_copy_into_self` | Folder tidak bisa disalin ke dalam dirinya sendiri. |
| `error_no_app` | Tidak ada aplikasi yang bisa membuka file %s. |
| `delete_forever_confirm` | Hapus %d file selamanya? File tidak bisa dikembalikan. |
