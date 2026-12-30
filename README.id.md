<p align="center"><a href="README.md">English</a> · <b>Bahasa Indonesia</b></p>

<p align="center"><img src="docs/banner.png" alt="Yet Another Android Music Player : Plug&Play" width="100%"></p>

<p align="center">Colenak: Colok DAC langsung enak!<br>
<b>Android 12+</b> · Kotlin · Jetpack Compose · Media3</p>

## Apa itu Plug&Play

Satu lagi pemutar musik Android yang dibuat untuk memenuhi kebutuhan pribadi—simpel, bertema ekspresif, bisa memutar lagu secara bit-perfect, dan menyimpan progres playlist. Itu saja, fitur lain sifatnya opsional bagiku.

## Fitur andalan

- **USB Bit-Perfect**: Output eksklusif langsung ke USB DAC lewat driver native.
- **Progres playlist**: Jelajahi dan putar lagu sesuai mood, lalu balik lagi ke playlist dan lanjutkan tanpa kehilangan progres.
- **Material 3**: Tema ekspresif yang mengikuti moodmu.
- **Banyak format**: MP3, M4A/ALAC, FLAC, OGG, Opus, WAV, AIFF, APE, WavPack, dan DSF/DFF.
- **Editor tag**: Tulis metadata dan sampul album langsung ke file.

## Screenshot

<p align="center">
<img src="docs/screenshots/id/home_dark.png" alt="Beranda" width="24%">
<img src="docs/screenshots/id/library_dark.png" alt="Pustaka" width="24%">
<img src="docs/screenshots/id/detail_dark.png" alt="Artis" width="24%">
<img src="docs/screenshots/id/playlist_dark.png" alt="Playlist" width="24%">
</p>

<p align="center">
<img src="docs/screenshots/id/nowplaying_dark.png" alt="Now Playing" width="24%">
<img src="docs/screenshots/id/lyrics_dark.png" alt="Lirik" width="24%">
<img src="docs/screenshots/id/eq_dark.png" alt="Equalizer" width="24%">
<img src="docs/screenshots/id/settings_dark.png" alt="Pengaturan" width="24%">
</p>

<details>
<summary><b>Mode terang</b></summary>
<br>

<p align="center">
<img src="docs/screenshots/id/home_light.png" alt="Beranda" width="24%">
<img src="docs/screenshots/id/library_light.png" alt="Pustaka" width="24%">
<img src="docs/screenshots/id/detail_light.png" alt="Artis" width="24%">
<img src="docs/screenshots/id/playlist_light.png" alt="Playlist" width="24%">
</p>

<p align="center">
<img src="docs/screenshots/id/nowplaying_light.png" alt="Now Playing" width="24%">
<img src="docs/screenshots/id/lyrics_light.png" alt="Lirik" width="24%">
<img src="docs/screenshots/id/eq_light.png" alt="Equalizer" width="24%">
<img src="docs/screenshots/id/settings_light.png" alt="Pengaturan" width="24%">
</p>

</details>

## Varian

| Fitur | Online | Offline |
|---|:---:|:---:|
| Pemutaran lokal, bit-perfect, EQ, editor tag | Ya | Ya |
| Lirik online (LRCLIB, LyricsPlus, lrc.red, Apple Music) | Ya | Tidak |
| Pencocokan tag & sampul (iTunes, Deezer) | Ya | Tidak |
| Bio dan foto artis | Ya | Tidak |
| Pembaruan dalam aplikasi | Ya | Tidak |
| Izin internet | Ya | Tidak |

**[Unduh APK di halaman Releases](../../releases)** (`arm64-v8a` dan `armeabi-v7a`)

## Perlu diketahui

- **Hanya pemutar musik lokal, bukan buat download atau streaming lagu.** Varian online cuma bisa mengambil metadata, lirik, bio, dan foto artis.
- **Akses semua file** itu opsional—dipakai untuk membaca file DSF/DSD, AIFF, dan APE, sekaligus menulis tag tertentu.
- Nama artis, nama album, dan judul lagu dikirim ke layanan pihak ketiga saat kamu memakai fitur online.
- Ini proyek pribadi dan tidak berafiliasi dengan layanan online mana pun yang dipakai. Semua konten milik pemiliknya masing-masing.
- Tidak ada sangkut pautnya dengan [yaap: Yet Another AOSP Project](https://github.com/YAAP).

## Kredit

- [decent-player](https://github.com/Ma145/decent-player): Driver USB bit-perfect.
- [Retro Music](https://github.com/RetroMusicPlayer/RetroMusicPlayer), [Mornye](https://github.com/mornyeapp/Mornye), [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayerOSS): Referensi desain.
- [LRCLIB](https://lrclib.net), [lrc.red](https://lrc.red), [LyricsPlus](https://github.com/ibratabian17/lyricsplus), [Zarz-LRC](https://lyrics.zarz.moe/): Penyedia lirik.
- **Deezer, iTunes**: Metadata, sampul album, dan foto artis.
- **Wikipedia**: Sumber bio artis (berlisensi [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)).


## Lisensi

[GPL-3.0](LICENSE). Daftar komponen pihak ketiga beserta lisensinya bisa dilihat di [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
