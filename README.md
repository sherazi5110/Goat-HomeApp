# Goat Home App

Repository: [github.com/sherazi5110/Goat-HomeApp](https://github.com/sherazi5110/Goat-HomeApp) · Download: [latest APK](https://github.com/sherazi5110/Goat-HomeApp/releases/latest)

An ad-free home screen for Android TV / Google TV / projectors with **CloudStream extensions built in**: install a repository with its code or link, and each extension shows on Home as a tile and opens like an app, with its catalogue, its own search, title pages with a source picker, and an **ExoPlayer** player. It also has a full **Live TV** section (M3U / Xtream playlists with a TV guide), ad blocking and speed tweaks, and a runbook so **Claude sets it all up for you**.

Built on an XGIMI Horizon S Max (Android TV 11, 1.7 GB RAM). It should work on any Android TV 8+ box or projector.

![Home](screenshots/01-home.png)

▶️ **[Watch the demo video](screenshots/goat-demo.mp4)** (from an earlier version, before CloudStream extensions)

| | |
|---|---|
| ![Memory](screenshots/02-memory.png) Free memory + which app uses it | ![NextDNS](screenshots/03-nextdns.png) Ads & trackers blocked today |

## What's inside

**Goat Home App** (`launcher/`): the home screen app.
- **No ads or promoted rows.** It opens on what you were watching, with a big artwork backdrop.
- **Continue watching**: whatever you started in an extension, with time left and "done by 10:32 PM". Selecting it opens the title and resumes where you stopped, with the source that played last time.
- **Streaming services** row: **Live TV**, then one tile per installed CloudStream extension, then **+ Extensions**. Extensions named after a service (Netflix, Prime Video, Disney+, Hotstar, HBO Max…) get that service's tile art and colours; others show their icon on a background in its colour. Selecting a tile shows a big banner behind Home with the service's logo (and its animation on the tile). Extensions without built-in artwork get their logo from Wikipedia by name, drawn on its colours; otherwise a title from their catalogue. **Hold OK on a tile** to move it (← →, then OK), hide it, or set your own banner image or logo. An extension opens like an app:
  - a banner that moves through 10 random titles of the extension (‹ › on the remote, swipe, or mouse), then its catalogue rows ("View all" pages through a whole row);
  - **Search** inside that extension only;
  - **Edit catalogue**: show, hide and reorder its rows;
  - **My list** and **History** (everything you watched in that extension, with Remove and Clear history);
  - **hold OK on any poster** for More info, Add/Remove from My list, or Hide this title (bring hidden titles back in Settings → Hidden titles). Hold OK on a Continue watching card — in the extension or on Home — to remove it or mark it as watched;
  - the **title page** (from Stream Goat): artwork, plot, cast, seasons and episodes, Resume / Play, **Sources** (every source's full name, a search box and language/quality chips), Trailer, Mark as watched, My list.
- **Player: ExoPlayer** (Media3, what the official CloudStream app uses, with Stream Goat's controls), with FFmpeg audio for Dolby/DTS sound. It starts the source that played last time, else the best one once the search ends ("Play now" starts early), and moves on to the next source when one fails. Remote: ← → jump 10 s, OK pauses, ↑ ↓ show the controls. Touch: tap for the controls, double-tap a side ±10 s, swipe for brightness (left) and volume (right), pinch to zoom, lock. Sources, subtitles (and their style), audio tracks and volume boost, quality, speed, zoom, next-episode countdown.
- **📺 Live TV** (from Stream Goat): M3U playlists (with an XMLTV guide) and Xtream Codes logins. Channel grid with now/next, country and group filters, favourites, recently watched, a TV guide grid, a channel check that hides dead links, and backups from your other lists when a channel fails. CH+/CH− (or ↑ ↓) change channel. New installs start with the public iptv-org and Free-TV lists.
- **Remote buttons** (Settings → Default home screen → Remote buttons): give a colour, number or app button of your remote a job: open an extension, an app, Live TV or Goat Home from anywhere. They work through the Home-button helper, which Goat Home keeps switched on by itself once it has been allowed to (one debugging command, done by the Default home screen button or `install-goat-home.bat`).
- **Logs and reports** (Settings → Help): shows what the app was doing, its last crashes and the recent log; **Send a report** uploads it (to paste.rs, passwords, logins and keys taken out) and gives you a short link to pass on, or save it to the Download folder.
- **Your apps** row (YouTube, Prime Video, JioHotstar…) plus All apps.
- **Top bar:** free memory, with per-app memory and a "free up" button. Also ads blocked today (NextDNS), clock and weather.
- **Settings on the TV itself** (no PC needed): Extensions (add a repository with a **code or link**, or one extension by its `.cs3` link; install, update, remove), Live TV sources, ad blocking, animation speed, Google TV recommendations, power button. Each projector change has an undo.
- **Switch back to the Google TV home any time** from Goat Home's settings on the TV (or `use-original-home.bat` from the PC), and back to Goat Home again.
- The remote's **Home button** always brings you to Goat Home. The top bar has HDMI input and Wi-Fi shortcuts.

**Adding extensions:** Settings → Extensions (or the **+ Extensions** tile) → type a repository's shortcode, its `repo.json` link or a `cloudstreamrepo://` link → Add → pick the extensions to install. `cloudstreamrepo://` links opened on the TV add the repository directly. Goat Home ships no extensions or repositories.

**Windows scripts** (`windows/`): install, update, switch back, ad blocking on/off, speed tweaks, XGIMI power button. Every script backs up the original setting first and has an undo.

## Set it up with Claude (easiest)

1. Download [this repo](https://github.com/sherazi5110/Goat-HomeApp) (Code → Download ZIP) and unzip it on your Windows PC.
2. Open the Claude desktop app, connect that folder, and say:
   > Set up Goat Home App on my TV using SETUP-WITH-CLAUDE.md
3. Claude asks which parts you want and for the keys only you have:
   - optionally a CloudStream repository (code or link) and a Live TV playlist link;
   - optionally a NextDNS profile.

   It then builds and installs everything, step by step, checking the TV screen as it goes.

Your keys only go into `windows/config.bat` on your PC. Nothing is uploaded anywhere else.

## Set it up yourself

1. TV: enable Developer options → **Network debugging**.
2. `windows/get-adb.bat`, then `find-projector.bat`, then `setup-config.bat` (asks for the address, optionally a CloudStream repository and a Live TV playlist, and writes `config.bat` for you).
   - **Android 11+ / Google TV** (Mi Box S 2nd gen, Chromecast with Google TV, newer TVs) have *Wireless debugging* instead of *Network debugging*: run `pair-device.bat` first, it pairs with the code shown on the TV and saves the address.
3. Download `GoatHome.apk` from [Releases → latest](https://github.com/sherazi5110/Goat-HomeApp/releases/latest) into `windows/`, then run `install-goat-home.bat`.
4. On the TV: Settings → Extensions to add repositories and install extensions; Live TV sources to add playlists.
5. Optional: `ad-block-on.bat`, `speed-up.bat`, `xgimi-power-full-off.bat`.

**Undo:** `use-original-home.bat` puts your old home screen back. `uninstall-goat-home.bat` removes the app. Every tweak has an undo script. Keep the `backup` folder the scripts create.

## Building the APK

GitHub Actions builds it on every change ([Releases → latest](https://github.com/sherazi5110/Goat-HomeApp/releases/latest)), and Goat Home itself can install it: Settings → Updates and backup. Locally (JDK 21 and the Android SDK, platform 36):

```bash
./scripts/fetch-upstream.sh
```

```bash
./gradlew :launcher:assembleRelease
```

The APK is `launcher/build/outputs/apk/release/launcher-release.apk`. `scripts/fetch-upstream.sh` downloads the pinned CloudStream library sources that `cs-library/` compiles, so real `.cs3` extensions link against the same classes as in the official app. The launcher's own screens are in `launcher/src` (Java); the CloudStream side (extension pages, title page, player, Live TV) is in `launcher/kotlin` (Kotlin + Compose), ported from [Stream Goat](https://github.com/sherazi5110/stream-goat).

### Signing

Release APKs are signed with your own private key, which is never committed (`signing-key/` and `*.jks` are in `.gitignore`).

- **GitHub Actions** reads it from the repository secrets `SIGNING_KEYSTORE_BASE64` (the `.jks` file in base64), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD` (Settings → Secrets and variables → Actions). Without them the release build stops with an error.
- **Local builds** read `signing-key/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Without it they use Android's debug key, which is fine for testing but can't update a copy signed with your key.
- **A new key** (only if you have none; keep it backed up, a lost key means reinstalling the app):

```bash
keytool -genkeypair -keystore goat-home-release.jks -storetype PKCS12 -alias goathome -keyalg RSA -keysize 4096 -validity 11000 -dname "CN=Goat Home App"
```

## Credits

- [CloudStream](https://github.com/recloudstream/cloudstream) (the extension library) and [Stream Goat](https://github.com/sherazi5110/stream-goat) (extension loading, title page, sources, Live TV).
- Default Live TV lists: [iptv-org](https://github.com/iptv-org), [Free-TV/IPTV](https://github.com/Free-TV/IPTV).
- Player: [Media3 ExoPlayer](https://github.com/androidx/media), [NextLib](https://github.com/anilbeesetti/nextlib) FFmpeg audio.
- Font: Manrope (SIL Open Font License).

Not affiliated with XGIMI, Google, CloudStream or any streaming service. Goat Home ships no extensions, repositories or video; what you install and watch is up to you.

## Troubleshooting

- **Coming from the old Horizon Home?** Goat Home App is a new app (`com.goat.home`, its own signing key): install it, make it the home screen with `use-goat-home.bat`, then remove the old one with `adb uninstall com.horizon.home`.
- **`'Projector' is not recognized…` / `syntax is incorrect` / `Can't reach the projector at .`** — your `config.bat` lost its formatting (usually from editing it in a chat or a word processor). Delete it and run `setup-config.bat`.
- **Mi Box S 2nd gen / Chromecast with Google TV / other Android 11+ devices** — turn on Developer options (Settings → System → About → click *Android TV OS build* 7 times), then Developer options → *Wireless debugging* → on, and run `pair-device.bat`. The port can change after a restart; just run it again.
- **"Unauthorized"** — accept the *Allow debugging* prompt on the TV (tick *Always allow*).
