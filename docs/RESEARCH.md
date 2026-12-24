# Riset desain

Tanggal: 2026-12-24. **Batasan:** situs galeri (Dribbble, Behance) dan sebagian besar artikel tidak bisa dibuka dari lingkungan kerja. Poin dari sana berasal dari ringkasan hasil pencarian, bukan dari melihat gambarnya. README GitHub dan halaman resmi Android dibaca langsung.

| Temuan | Sumber | Dipakai untuk |
|---|---|---|
| Google melaporkan 46 studi dengan 18.000+ peserta; elemen utama ditemukan sampai 4x lebih cepat pada gaya Expressive. Angka dari Google sendiri. | [Google Design](https://design.google/library/expressive-material-design-google-research), [Fast Company](https://www.fastcompany.com/91333562/google-maximalist-new-material-design-kit) | Tombol utama besar, bentuk berubah saat ditekan, gerak pegas |
| Files by Google dirombak ke gaya Expressive dengan tombol lebih tegas dan thumbnail lebih besar | [Gadget Hacks](https://android.gadgethacks.com/news/files-by-google-just-got-its-biggest-design-refresh-since-2017/) | Tile file 44x48 dp, bukan ikon kecil |
| Beranda per jenis file dan ringkasan penyimpanan adalah pola umum; kode warna per jenis membantu | [File Manager, App Store](https://apps.apple.com/us/app/file-storage/id1498297596), [Storex, Contra](https://contra.com/p/e2WmXlml-storex-storage-management-mobile-app) | Rak menggabungkan ringkasan dan pintu masuk per jenis |
| Banyak konsep file manager memakai dasbor kartu dan statistik | [Dribbble, file manager app](https://dribbble.com/tags/file-manager-app) | Sengaja dihindari supaya tidak generik |
| Material Files: jejak lokasi, tampilan bersih, detail rapi | [README](https://github.com/zhanghai/MaterialFiles) | Jejak lokasi, daftar tanpa kartu |
| Auxio: UX tegas, sederhana, privat, luring; PixelPlayer: palet dari sampul | [Auxio](https://github.com/OxygenCobalt/Auxio), [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) | Tanpa internet, warna pemutar dari sampul |
| Pengguna mengeluhkan pemutar yang sulit dipakai satu tangan dan tombol putar yang terlalu kecil | [Spotify Community](https://community.spotify.com/t5/Android/Android-app-now-playing-new-layout/m-p/7056766/highlight/true), [Emby](https://emby.media/community/topic/137261-improving-emby-music-on-android-ui-tweaks-and-qol-wishlist) | Kontrol di separuh bawah, tombol putar 140x88 dp |
| Izin "semua file" tidak membuka `Android/data` milik aplikasi lain | [Android Developers](https://developer.android.com/training/data-storage/manage-all-files) | Bukan-tujuan v1 |
| Verifikasi developer berlaku di Indonesia sejak 30 September 2026 | [Android Developers](https://developer.android.com/developer-verification), [FAQ](https://developer.android.com/developer-verification/guides/faq) | `docs/DECISIONS.md` A-1 |
| Immich: kunci lewat header `x-api-key`, izin per kunci, endpoint garis waktu dan unggah | [OpenAPI Immich v4.0.1](https://github.com/immich-app/immich/blob/v4.0.1/open-api/immich-openapi-specs.json) | FR-19, TECH-SPEC §6a |
| Immich menganjurkan Tailscale untuk akses jarak jauh | [Panduan Immich](https://docs.immich.app/guides/remote-access) | FR-20 |
| Aplikasi Tailscale menerima `CONNECT_VPN` dari aplikasi lain | [IPNReceiver](https://github.com/tailscale/tailscale-android/blob/main/android/src/main/java/com/tailscale/ipn/IPNReceiver.java) | FR-20 |
| Token Drive di Android berumur satu jam dan diminta ulang tanpa interaksi | [Android Developers](https://developer.android.com/identity/authorization) | FR-18 |
| Tipe pengguna Personal bebas verifikasi dan batas 7 hari (dari ringkasan pencarian, halaman aslinya tidak bisa dibuka) | [Google Cloud Help](https://support.google.com/cloud/answer/15549945) | ADR-009, dibuktikan di P5-T02 |

## Konsep yang dipilih
**Rak.** Buku dan piringan sama-sama disimpan berdiri di rak, jadi satu gambar mewakili file dan musik. Batang tegak menjadi bahasa bersama: punggung penyimpanan, bilah gelombang lagu, dan progres salinan.
