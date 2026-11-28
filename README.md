# Goat Home App

**An ad-free home screen and player for Android TV, Google TV and projectors, with CloudStream extension support built in.**

Repository: [github.com/sherazi5110/Goat-HomeApp](https://github.com/sherazi5110/Goat-HomeApp) · Download: [latest APK](https://github.com/sherazi5110/Goat-HomeApp/releases/latest)

> **Disclaimer.** Goat Home App is a **launcher and a media player**. It comes with **no content, no extensions and no repositories**. It does not host, store, link to or provide any video. Everything you watch comes from extensions, repositories and playlists **you add yourself**, and you are responsible for what you add and for making sure you are allowed to watch it where you live. See [the full disclaimer](#disclaimer).

![Home](screenshots/01-home.jpg)

| | |
|---|---|
| ![Player](screenshots/03-player.jpg) **Player**: sources, subtitles, audio, quality, speed, zoom, next episode | ![Subtitle style](screenshots/04-subtitle-style.jpg) **Subtitle style**, with a live preview |
| ![Live TV](screenshots/05-live-tv.jpg) **Live TV**: your playlists, filters, favourites, channel check | ![Continue watching menu](screenshots/02-continue-watching-menu.jpg) **Hold OK** on Continue watching to remove it or mark it as watched |
| ![Settings](screenshots/06-settings.jpg) **Settings** on the TV itself | ![Extension settings](screenshots/07-extension-settings.jpg) **Extensions**: add a repository by code or link |

Built and tested on an XGIMI Horizon S Max (Android TV 11, 1.7 GB RAM). It should work on any Android TV 8+ box, TV or projector, and also runs on Android tablets with touch and mouse.

---

## What it does

### Home screen
- **No ads, no promoted rows.** Home opens on what you were watching, with its artwork filling the screen.
- **Continue watching:** everything you started, from every extension, with time left and "done by 10:07 PM". Select one to go straight back to where you stopped, with the source that played last time. **Hold OK** on one to *Remove from Continue watching*, *Mark as watched* or open *More info*.
- **Streaming services row:** **Live TV**, then one tile per installed extension, then **+ Extensions**. Extensions named after a service or studio (Prime Video, Disney+, Hotstar, Marvel, Pixar, Star Wars…) get matching tile artwork; others show their own icon on a background in its colour. **Hold OK on a tile** to move it (← →, then OK) or hide it.
- **Your apps row** (pinned or most used) and **All apps**. Hold OK on an app to pin, hide or open its info.
- **Top bar:** clock and weather, free memory (with per-app memory and a "free up" button), ad blocking status (NextDNS), HDMI input and Wi-Fi shortcuts, and Settings.

### Extensions (CloudStream)
Goat Home runs real CloudStream `.cs3` extensions, the same files the official CloudStream app uses. **You add them yourself:** Settings → Extensions (or the **+ Extensions** tile), type a repository's shortcode, its `repo.json` link or a `cloudstreamrepo://` link, then pick the extensions to install. A single extension can also be added by its `.cs3` link.

Each installed extension opens **like its own app**:
- **Top bar:** the extension's name or logo, date and time, **Edit catalogue**, **Home**, **My list**, **History**, **Search** and your **profile** (switch profile, edit profile, exit to Goat Home).
- **Banner:** 10 random titles from the extension, moving by themselves, with ‹ › on the remote, swipe or mouse.
- **Catalogue rows** from the extension, with **View all** for a whole row.
- **Edit catalogue:** show, hide and reorder rows.
- **Search** inside that extension only.
- **My list**, **History** (with Remove and Clear history) and **Continue watching**.
- **Hold OK on a poster** for *More info*, *Add to / Remove from My list* or *Hide this title*. Hidden titles come back in Settings → Hidden titles.
- **With a mouse or air mouse:** the wheel scrolls the page; point at a row and **‹ ›** appear at its ends to move it sideways. A click is always a click; a poster's menu opens with the right button or by holding the left one for a second.
- **Slow extensions:** rows show as soon as they arrive, the page says how long it has been waiting, and it keeps loading if you go back, so the rows are there when you return.
- **Profiles per extension:** each extension can use a different profile ("Dad" in one, "Kids" in another). Each profile has its own Continue watching, My list, history, watched marks and catalogue layout.

### Title page and sources
Artwork, plot, cast, seasons and episodes, Resume / Play, Trailer, Mark as watched (hold OK on an episode), My list, and **Sources**: every source the extension finds, with its full name, a search box and language and quality chips. You can let it **start the best source by itself** or always choose.

### Player (ExoPlayer)
Media3 ExoPlayer, the same engine as the official CloudStream app, with FFmpeg audio for Dolby and DTS sound.
- Starts the source that played last time, otherwise the best one, and moves on to the next source if one fails. A warning appears if a source keeps buffering, with a shortcut to a lower quality.
- **Bottom bar:** Sources, Subtitles, Audio (tracks and volume boost), Quality, Player engine, Speed, Zoom (Fit, Fill, Stretch), Next episode. **Top:** rotate, picture-in-picture, lock, and the time the episode ends.
- **Subtitles:** the extension's own, a file of yours, **Search online** (OpenSubtitles) or **Translate** into your language. **Subtitle style** with a live preview: size, colour, font, bold, outline or shadow, background box, height on screen, italic, all capitals, *Remove closed captions* and *Remove ads* ("Subtitles by…" lines).
- **Skip intro / recap / credits** buttons where skip times are known (AniSkip for anime), and a next-episode countdown when the credits start.
- **Remote:** OK pauses and shows the controls, ← → jump 10 s, ↑ ↓ show the controls (on Live TV they change channel). **Touch:** tap for the controls, double-tap a side to jump 10 s, swipe on the left for brightness and on the right for volume, pinch to zoom, and lock the screen. **Mouse:** click shows the controls.

### Live TV
- **M3U playlists** (with an XMLTV guide) and **Xtream Codes** logins, added by you in Settings → Live TV. The app ships no channels or playlists of its own.
- Channel grid with now and next, country, group and category filters, favourites, recently watched, a **TV guide** grid and search.
- **Channel check:** finds channels that don't work and hides them, and can hide region-locked channels.
- If a channel fails, it tries the same channel from your other lists. CH+ and CH− (or ↑ ↓) change channel in the player.

### Settings (on the TV, no PC needed)
- **Default home screen:** make Goat Home the home screen, the **Home button helper** (the remote's Home button opens Goat Home), *Keep the helper switched on*, and step-by-step instructions with or without a PC.
- **Remote buttons:** give a colour, number or app button of your remote a job: open an extension, an app, Live TV or Goat Home from anywhere.
- **Extensions:** repositories, installed extensions (install, update, remove, settings), and player options (start the best source by itself, prepare sources on the title page, update extensions automatically, how long to look for sources, preferred quality and languages).
- **Live TV:** sources and options.
- **Hidden titles:** bring back titles you hid.
- **Updates and backup:** install Goat Home updates from GitHub Releases, and save or restore **one backup file**. The file holds settings, profiles, My list, history, catalogue layouts, repositories, the list of extensions and Live TV sources. Extensions themselves download again after a restore.
- **Help → Logs and reports:** see what the app was doing and its last crashes, **send a report** (uploaded to paste.rs; passwords, logins, keys and cookies are removed first) and pass on the short link, or save it to the Download folder.
- **Look:** theme, screen edge margin, colours from artwork, weather.
- **Projector changes:** ad and tracker blocking (NextDNS), power button behaviour, animation speed, Google TV recommendations. Each one has an undo.
- **Switch back** to the original Google TV home screen at any time, and back to Goat Home again.

---

## How it works

- **The home screen** (`launcher/src`, Java) is a normal Android TV launcher app (`com.goat.home`). It becomes your home screen through a debugging command that Goat Home can run for you (Settings → Default home screen), or through the Windows scripts.
- **The Home button helper** is a small accessibility service. It only looks at the Home key, the remote buttons you assign, and which app comes to the front. It never reads what's on screen. It runs in its own process so the remote stays responsive.
- **Extensions:** `cs-library/` compiles the CloudStream library from pinned upstream sources (`scripts/fetch-upstream.sh`), so `.cs3` extensions link against the same classes as in the official app. Extensions are downloaded from the repositories you add, loaded inside the app, and asked for catalogue rows, search results, title details and video links.
- **The CloudStream screens** (extension pages, title page, sources, player, Live TV) are in `launcher/kotlin` (Kotlin and Jetpack Compose), ported from [Stream Goat](https://github.com/sherazi5110/stream-goat). The player is Media3 ExoPlayer.
- **Your data stays on the device:** profiles, My list, history, progress and settings are stored locally. Nothing is sent anywhere unless you send a report or make a backup.
- **Online services used** (only for the features named): GitHub Releases (app updates), Open-Meteo (weather), OpenSubtitles through the Stremio add-on and Cinemeta (subtitle search), Google Translate (subtitle translation), AniSkip and AniList (skip times), Wikipedia (some extension logos), paste.rs / dpaste.com (reports you choose to send), NextDNS (only if you set it up).

---

## Set it up with Claude (easiest)

1. Download [this repo](https://github.com/sherazi5110/Goat-HomeApp) (Code → Download ZIP) and unzip it on your Windows PC.
2. Open the Claude desktop app, connect that folder, and say:
   > Set up Goat Home App on my TV using SETUP-WITH-CLAUDE.md
3. Claude asks which parts you want and for the details only you have:
   - optionally a CloudStream repository (code or link) and a Live TV playlist link;
   - optionally a NextDNS profile.

   It then installs everything, step by step, checking the TV screen as it goes.

Your details only go into `windows/config.bat` on your PC.

## Set it up yourself

1. TV: enable Developer options → **Network debugging**.
2. `windows/get-adb.bat`, then `find-projector.bat`, then `setup-config.bat` (asks for the address, optionally a CloudStream repository and a Live TV playlist, and writes `config.bat` for you).
   - **Android 11+ / Google TV** (Mi Box S 2nd gen, Chromecast with Google TV, newer TVs) have *Wireless debugging* instead of *Network debugging*: run `pair-device.bat` first. It pairs with the code shown on the TV and saves the address.
3. Download `GoatHome.apk` from [Releases → latest](https://github.com/sherazi5110/Goat-HomeApp/releases/latest) into `windows/`, then run `install-goat-home.bat`.
4. On the TV: Settings → Extensions to add your repositories and install extensions; Settings → Live TV to add your playlists.
5. Optional: `ad-block-on.bat`, `speed-up.bat`, `xgimi-power-full-off.bat`.

**Without a PC:** install the APK with any file manager or downloader app, open Goat Home, then Settings → Default home screen → *Make Goat Home the home screen*. It asks you to turn on Network debugging once and allow the prompt.

**Undo:** `use-original-home.bat` puts your old home screen back. `uninstall-goat-home.bat` removes the app. Every tweak has an undo script. Keep the `backup` folder the scripts create.

---

## Building the APK

GitHub Actions builds it on every code change ([Releases → latest](https://github.com/sherazi5110/Goat-HomeApp/releases/latest)), and Goat Home can install its own updates (Settings → Updates and backup). To build locally (JDK 21 and the Android SDK, platform 36):

```bash
./scripts/fetch-upstream.sh
```

```bash
./gradlew :launcher:assembleRelease
```

The APK is `launcher/build/outputs/apk/release/launcher-release.apk`.

### Signing

Release APKs are signed with your own private key, which is never committed (`signing-key/` and `*.jks` are in `.gitignore`).

- **GitHub Actions** reads it from the repository secrets `SIGNING_KEYSTORE_BASE64` (the `.jks` file in base64), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD` (Settings → Secrets and variables → Actions). Without them the release build stops with an error.
- **Local builds** read `signing-key/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Without it they use Android's debug key, which is fine for testing but can't update a copy signed with your key.
- **A new key** (only if you have none; keep it backed up, because a lost key means reinstalling the app):

```bash
keytool -genkeypair -keystore goat-home-release.jks -storetype PKCS12 -alias goathome -keyalg RSA -keysize 4096 -validity 11000 -dname "CN=Goat Home App"
```

---

## Troubleshooting

- **Something doesn't work:** right after it happens, open Settings → Help → Logs and reports → **Send a report** and share the link with whoever helps you.
- **The Home button helper keeps switching off:** Settings → Default home screen → Home button helper. Once Goat Home is allowed to switch it on through debugging, it turns it back on by itself.
- **Coming from the old Horizon Home?** Goat Home App is a new app (`com.goat.home`, its own signing key): install it, make it the home screen with `use-goat-home.bat`, then remove the old one with `adb uninstall com.horizon.home`.
- **`'Projector' is not recognized…` / `syntax is incorrect` / `Can't reach the projector at .`:** your `config.bat` lost its formatting (usually from editing it in a chat or a word processor). Delete it and run `setup-config.bat`.
- **Mi Box S 2nd gen / Chromecast with Google TV / other Android 11+ devices:** turn on Developer options (Settings → System → About → select *Android TV OS build* 7 times), then Developer options → *Wireless debugging* → on, and run `pair-device.bat`. The port can change after a restart; just run it again.
- **"Unauthorized":** accept the *Allow debugging* prompt on the TV (tick *Always allow*).

---

## Disclaimer

- Goat Home App is a **home screen (launcher) and a media player**. It **does not come with any content, extensions, repositories or playlists**, and it does not host, store, index or link to any video.
- **You add your own** extensions, repositories and Live TV playlists. They are made and run by third parties that have nothing to do with this project. What they show, and whether you may watch it, is between you and them.
- **You are responsible** for what you install and watch, and for following the laws and terms of service that apply to you.
- The developers have **no control over and accept no responsibility for** third-party extensions, repositories, playlists or the content they provide.
- Service and studio names and logos shown on tiles (for extensions named after them) are trademarks of their owners and are used only to identify them. Goat Home App is **not affiliated with or endorsed by** XGIMI, Google, CloudStream, or any streaming service or studio.
- The software is provided **as is**, without warranty of any kind (see [LICENSE](LICENSE)).

---

## Credits

- **Original author:** Goat Home App began as a fork of **[Horizon](https://github.com/jyotprakash101/horizon) by [jyotprakash101](https://github.com/jyotprakash101)**, the ad-free Android TV launcher whose home screen, Windows setup scripts and projector tweaks this app is built on. Thank you!
- [CloudStream](https://github.com/recloudstream/cloudstream): the extension library and format.
- [Stream Goat](https://github.com/sherazi5110/stream-goat): extension loading, title page, sources, player controls and Live TV.
- [Media3 ExoPlayer](https://github.com/androidx/media) and [NextLib](https://github.com/anilbeesetti/nextlib) (FFmpeg audio).
- Tile artwork: [nuvio-art / nuvio-assets](https://github.com/ImKaptain) by ImKaptain and [prism-wallpapers](https://github.com/bramst0ne/prism-wallpapers) by bramst0ne.
- Font: Manrope (SIL Open Font License).

Released under the [MIT License](LICENSE); the original copyright notice is kept.
