<p align="center"><b>English</b> · <a href="README.id.md">Bahasa Indonesia</a></p>

<p align="center"><img src="docs/banner.png" alt="Yet Another Android Music Player : Plug&Play" width="100%"></p>

<p align="center">PLUG in your DAC & PLAY!<br>
<b>Android 12+</b> · Kotlin · Jetpack Compose · Media3</p>

## What is Plug&Play

Yet Another Android Music Player built to fulfill my needs—a simple, expressively themed music player that plays songs bit-perfectly and saves playlist progress. That's it; other features are optional for me.

## Highlights

- **USB Bit-Perfect**: Exclusive output straight to your USB DAC through a native driver.
- **Playlist progress**: Browse and play whatever fits your mood, then come back to your playlist and resume right where you left off.
- **Material 3**: Expressive theming that follows your mood.
- **Wide format support**: MP3, M4A/ALAC, FLAC, OGG, Opus, WAV, AIFF, APE, WavPack, and DSF/DFF.
- **Tag editor**: Write metadata and cover art straight to your files.

## Screenshots

<p align="center">
<img src="docs/screenshots/en/home_dark.png" alt="Home" width="24%">
<img src="docs/screenshots/en/library_dark.png" alt="Library" width="24%">
<img src="docs/screenshots/en/detail_dark.png" alt="Artist" width="24%">
<img src="docs/screenshots/en/playlist_dark.png" alt="Playlist" width="24%">
</p>

<p align="center">
<img src="docs/screenshots/en/nowplaying_dark.png" alt="Now Playing" width="24%">
<img src="docs/screenshots/en/lyrics_dark.png" alt="Lyrics" width="24%">
<img src="docs/screenshots/en/eq_dark.png" alt="Equalizer" width="24%">
<img src="docs/screenshots/en/settings_dark.png" alt="Settings" width="24%">
</p>

<details>
<summary><b>Light mode</b></summary>
<br>

<p align="center">
<img src="docs/screenshots/en/home_light.png" alt="Home" width="24%">
<img src="docs/screenshots/en/library_light.png" alt="Library" width="24%">
<img src="docs/screenshots/en/detail_light.png" alt="Artist" width="24%">
<img src="docs/screenshots/en/playlist_light.png" alt="Playlist" width="24%">
</p>

<p align="center">
<img src="docs/screenshots/en/nowplaying_light.png" alt="Now Playing" width="24%">
<img src="docs/screenshots/en/lyrics_light.png" alt="Lyrics" width="24%">
<img src="docs/screenshots/en/eq_light.png" alt="Equalizer" width="24%">
<img src="docs/screenshots/en/settings_light.png" alt="Settings" width="24%">
</p>

</details>

## Variants

| Feature | Online | Offline |
|---|:---:|:---:|
| Local playback, bit-perfect, EQ, tag editor | Yes | Yes |
| Online lyrics (LRCLIB, LyricsPlus, lrc.red, Apple Music) | Yes | No |
| Tag & cover matching (iTunes, Deezer) | Yes | No |
| Artist bios and photos | Yes | No |
| In-app updates | Yes | No |
| Internet permission | Yes | No |

**[Download the APK from Releases](../../releases)** (`arm64-v8a` and `armeabi-v7a`)

## Good to know

- **This is a local music player app. It doesn't support music downloading or online music streaming.** The online variant can only fetch metadata, lyrics, bios, and artist images.
- **All files access** is optional. It is used to find DSF/DSD, AIFF, and APE files, as well as to write certain tags.
- Artist names, album names, and song titles are sent to third-party services when you use online features.
- This is a personal project and is not affiliated with the online services it uses. All content belongs to its respective owners.
- Not affiliated with [yaap: Yet Another AOSP Project](https://github.com/YAAP).

## Credits

- [decent-player](https://github.com/Ma145/decent-player): USB bit-perfect driver.
- [Retro Music](https://github.com/RetroMusicPlayer/RetroMusicPlayer), [Mornye](https://github.com/mornyeapp/Mornye), [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayerOSS): Design references.
- [LRCLIB](https://lrclib.net), [lrc.red](https://lrc.red), [LyricsPlus](https://github.com/ibratabian17/lyricsplus), [Zarz-LRC](https://lyrics.zarz.moe/): Lyrics providers.
- **Deezer, iTunes**: Metadata, artwork, and artist photos.
- **Wikipedia**: Artist biographies (licensed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)).


## License

[GPL-3.0](LICENSE). Third-party components and their licenses are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
