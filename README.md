# PaperPlay

A music player for Android and desktop (Windows, Linux) that keeps your music in **your own Telegram bot and chats**.
You bring a Telegram API id, API hash and bot token; PaperPlay scans your chats, builds a library and plays the songs.
Nothing is sent to any other service.

Built with Kotlin and Compose Multiplatform.

## Screenshots

### Desktop

<p align="center">
  <img src="docs/screenshots/desktop-home.png" width="100%" alt="Desktop: home">
</p>

<p align="center">
  <img src="docs/screenshots/desktop-player.png" width="49%" alt="Desktop: player with synced lyrics">
  <img src="docs/screenshots/desktop-lyrics.png" width="49%" alt="Desktop: full lyrics view with translation">
  <img src="docs/screenshots/desktop-devices.png" width="49%" alt="Desktop: devices panel controlling a linked phone">
  <img src="docs/screenshots/desktop-songs.png" width="49%" alt="Desktop: songs list">
  <img src="docs/screenshots/desktop-albums.png" width="49%" alt="Desktop: albums grid">
  <img src="docs/screenshots/desktop-profile.png" width="49%" alt="Desktop: profile with listening stats">
  <img src="docs/screenshots/desktop-eq.png" width="49%" alt="Desktop: equalizer">
</p>

### Phone

<p align="center">
  <img src="docs/screenshots/phone-home.png" width="30%" alt="Phone: home">
  <img src="docs/screenshots/phone-player.png" width="30%" alt="Phone: player">
  <img src="docs/screenshots/phone-eq.png" width="30%" alt="Phone: equalizer">
</p>

<p align="center">
  <img src="docs/screenshots/phone-search.png" width="30%" alt="Phone: search by decade, language and genre">
  <img src="docs/screenshots/phone-library.png" width="30%" alt="Phone: library">
  <img src="docs/screenshots/phone-profile.png" width="30%" alt="Phone: profile with listening stats">
</p>

> **Status:** work in progress. Playing, scanning, indexing and removing duplicates are tried on a phone; many other
> features are not tried on a real device yet. [`CHECKLIST.md`](CHECKLIST.md) lists what is done and what is not.

## Features

- **Library from Telegram:** reads songs from the chats, channels and forum topics you choose, with the main bot, extra
  bots or your own account. Forum topics show up as lists next to your playlists.
- **Chat index:** index other chats, see which songs you already have, which are better than yours (FLAC over AAC) and
  which are missing, and copy them into your main chat.
- **Cleanup:** find and delete duplicate songs; one copy always stays.
- **Search:** by title, artist, album, genre, year and language, plus decade, language and genre pages.
- **Playing:** queue, shuffle, repeat, sleep timer, speed, 10-band equalizer, loudness levelling, synced lyrics,
  Dolby (E-AC-3, Atmos) on Android, and bit-perfect output to USB DACs (Android) or exclusive WASAPI / ALSA (desktop).
- **Song info:** tags, covers and lyrics from MusicBrainz, Deezer, iTunes, TheAudioDB, LRCLIB and others.
- **Mixes and stats:** daily, genre and weather mixes, listening statistics, ListenBrainz, Spotify playlist import.
- **Several devices:** encrypted sync between your own devices on the same network, remote control, hand playback over,
  and listening sessions others on your Wi-Fi can join.
- **Backup:** everything to a zip (optionally with a password), restore on a new device.
- **Looks:** Material or glass, many backgrounds, colours from the song or your wallpaper, standby clock screen on Android,
  mini player and tray on desktop.

## Get the apps

Download from the **Releases** page: stable releases (`v1.3.0`) and numbered pre-releases (`v1.3.1-beta.1`).

| File | What it is |
|---|---|
| `PaperPlay-<version>-android-release.apk` | Android app |
| `PaperPlay-<version>-windows-x64.zip` and `-setup.exe` | Windows app (Windows 10 or newer, 64-bit, unsigned) |
| `PaperPlay-<version>-linux-x64.tar.gz` / `.deb` | Linux app (the `.deb` depends on `libmpv2`) |
| `SHA256SUMS.txt` | checksums (the in-app updater checks them) |

The app checks for updates itself (Settings > About), stable by default or beta if you choose.

## Setup

Enter your Telegram API id, API hash and bot token in the first-run setup. They stay on the device: Android Keystore on
Android, DPAPI on Windows, Secret Service on Linux (a `0600` file when there is no keyring).

## Build it yourself

You need JDK 17. Gradle runs on a JDK 25 daemon it downloads on the first build.

```powershell
.\gradlew.bat :androidApp:assembleDebug          # Android debug APK
.\gradlew.bat :desktopApp:run                    # run the desktop app
.\gradlew.bat :core:jvmTest :player:jvmTest      # tests
```

- The Android sound libraries (`libengine.so`, `libusb_audio.so`, `libusb-1.0.so`) are not in Git. Build them from
  `engine/` with `cargo ndk` before an Android build; without them the equalizer and DAC output do not work.
- The desktop libvlc files are not in Git either. Copy `libvlc.dll`, `libvlccore.dll` and the needed `plugins` folders
  from a VLC 3.x install into `desktopApp/src/jvmMain/resources/vlc/windows`; without them the app uses the installed VLC.
- TDLib comes from `desktopApp/third_party/tdlib` (Linux: build it with `scripts/linux/build_tdlib.sh`).
- `scripts\release.ps1` builds the signed Android release and the Windows installer.

CI (`.github/workflows/build.yml`) builds every push to `main` and `beta`.

## Releases

A push to `beta` publishes a pre-release, a push to `main` a stable release. The version and change log come from commit
subjects:

| Subject starts with | Effect |
|---|---|
| `feat:` | minor bump |
| `fix:` / `perf:` | patch bump |
| `feat!:` or `BREAKING CHANGE` | major bump |
| `docs:` `chore:` `ci:` `build:` `style:` `test:` `refactor:` | no release on its own |
| no prefix | patch bump |

Stable releases are added to [`CHANGELOG.md`](CHANGELOG.md). The logic is in `scripts/release/release.py`.

## Project layout

| Module | Contents |
|---|---|
| `core` | database, Telegram client, library, sync, backup |
| `player` | playback engines and queue |
| `ui` | shared Compose screens and theme |
| `engine` | Rust audio core (Android) |
| `platformLinux` | Linux paths, D-Bus, Secret Service |
| `androidApp`, `desktopApp` | app entry points |

## Known limitations

- A bot can delete only posts younger than 48 hours; older duplicates need your own account logged in.
- A bot cannot see songs another bot posted as itself in a group; extra bots or your account can read them.
- Devices must run the same app version to sync or pair.
- No macOS package yet.
