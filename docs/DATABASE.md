# Database: utiefile

Room, file `rak.db`. Database hanya menyimpan indeks dan catatan; file asli tetap sumber kebenaran, kecuali playlist, Disukai, dan catatan Sampah.

```sql
CREATE TABLE song (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  path TEXT NOT NULL UNIQUE,
  mediaId INTEGER,
  title TEXT NOT NULL, artist TEXT, album TEXT, albumId INTEGER,
  track INTEGER, durationMs INTEGER NOT NULL, sizeBytes INTEGER NOT NULL,
  addedAt INTEGER NOT NULL, modifiedAt INTEGER NOT NULL,
  searchKey TEXT NOT NULL,                      -- huruf kecil tanpa aksen: judul artis album nama file
  likedAt INTEGER, playCount INTEGER NOT NULL DEFAULT 0, lastPlayedAt INTEGER,
  missing INTEGER NOT NULL DEFAULT 0,           -- 1 bila file tidak ditemukan saat pindai
  missingSince INTEGER
);
CREATE INDEX idx_song_album ON song(albumId);
CREATE TABLE playlist (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, createdAt INTEGER NOT NULL);
CREATE TABLE playlist_song (
  playlistId INTEGER NOT NULL REFERENCES playlist(id) ON DELETE CASCADE,
  songId INTEGER NOT NULL REFERENCES song(id) ON DELETE CASCADE,
  position INTEGER NOT NULL,
  PRIMARY KEY (playlistId, position)
);
CREATE TABLE waveform (path TEXT PRIMARY KEY, modifiedAt INTEGER NOT NULL, buckets BLOB NOT NULL); -- 57 byte
CREATE TABLE trash (
  id TEXT PRIMARY KEY,                          -- UUID, juga nama folder di Sampah
  originalPath TEXT NOT NULL, volumeRoot TEXT NOT NULL,
  sizeBytes INTEGER NOT NULL, isDirectory INTEGER NOT NULL, deletedAt INTEGER NOT NULL
);
CREATE TABLE recent_file (path TEXT PRIMARY KEY, openedAt INTEGER NOT NULL);
CREATE TABLE folder_view (path TEXT PRIMARY KEY, sort TEXT NOT NULL, descending INTEGER NOT NULL, grid INTEGER NOT NULL);
CREATE TABLE queue_item (position INTEGER PRIMARY KEY, path TEXT NOT NULL, originalPosition INTEGER NOT NULL); -- urutan sebelum diacak
```
Tabel fase 5 (skema versi 2, migrasi 1 ke 2 hanya menambah tabel):
```sql
CREATE TABLE cloud_entry (            -- cache daftar Drive, boleh dihapus kapan saja
  id TEXT PRIMARY KEY, parentId TEXT NOT NULL, name TEXT NOT NULL, mimeType TEXT NOT NULL,
  targetId TEXT,                      -- tujuan sebuah pintasan
  sizeBytes INTEGER, modifiedAt INTEGER NOT NULL,
  fetchedAt INTEGER NOT NULL          -- pembacaan folder yang menemukannya; yang lebih lama berarti sudah tidak ada
);
CREATE INDEX idx_cloud_parent ON cloud_entry(parentId);
CREATE TABLE cloud_folder (id TEXT PRIMARY KEY, fetchedAt INTEGER NOT NULL); -- kapan terakhir dibaca sampai habis
CREATE TABLE transfer (               -- antrean unggah dan unduh, bertahan setelah aplikasi ditutup
  id INTEGER PRIMARY KEY AUTOINCREMENT, batch TEXT NOT NULL, service TEXT NOT NULL, upload INTEGER NOT NULL,
  localPath TEXT NOT NULL, name TEXT NOT NULL, sizeBytes INTEGER NOT NULL, modifiedAt INTEGER NOT NULL,
  remoteId TEXT, remoteParent TEXT, mimeType TEXT,
  uploadUrl TEXT,                     -- alamat unggahan Drive yang bisa dilanjutkan
  targetName TEXT NOT NULL
);
```
Baris `transfer` hilang begitu filenya sampai, dilewati, atau ditolak. Baris folder diganti dengan isinya saat dibuka.

Lagu aktif, posisi, acak, ulangi, dan semua pengaturan disimpan di DataStore.

## Invarian
1. Memindahkan atau mengganti nama lagu lewat utiefile mengubah `song.path`, tidak membuat baris baru. Playlist dan Disukai ikut terjaga.
2. Lagu yang hilang ditandai `missing = 1` dan disembunyikan, baru dihapus dari database setelah 30 hari.
3. Lagu `missing` dengan `sizeBytes`, `durationMs`, dan nama file yang sama dengan lagu baru dianggap pindah, dan jalurnya diperbarui.
4. Urutan hapus: tulis baris `trash`, pindahkan file, dan hapus barisnya jika pemindahan gagal.
5. File di Sampah: `<volume>/.RakTrash/<id>/<nama asli>`, dengan `.nomedia` di `.RakTrash`. File di Sampah tanpa baris (misalnya setelah utiefile dipasang ulang) dicatat lagi saat aplikasi dibuka; pulihnya ke akar volume.
6. Setiap perubahan skema punya migrasi dan uji migrasi. `fallbackToDestructiveMigration` dilarang.
7. Kunci API Immich tidak pernah masuk database. Ia disimpan terenkripsi di DataStore (`SecretStore`).
