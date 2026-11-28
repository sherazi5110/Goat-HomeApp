# Setup runbook for Claude

> **Human:** give Claude this whole repository (or its link) and say
> *"Set up Goat Home App on my TV using SETUP-WITH-CLAUDE.md."*
> Claude works with access to your PC (the Claude desktop app with your folder connected, or Claude Code).
> It will ask you for the few things only you can provide (keys, logins, a button press on the TV).

---

## Rules for Claude

1. **Ask before every change to the TV**, say what it does and how to undo it. Every script backs up the original value the first time it runs; the matching undo script restores it.
2. **Keys stay private.** Put the user's keys only into `windows/config.bat` on their PC. Never commit them, never paste them into chat summaries, never put them in screenshots or in this repo.
3. Never type passwords or verification codes for the user; ask them to do it.
4. Do one part at a time and check it worked (a TV screenshot via `adb exec-out screencap -p`) before moving on.
5. If the user's PC isn't Windows, run the same `adb` commands the `.bat` files contain directly.

## 0. Ask first

Ask the user, in one message:
- What TV device? (Android TV / Google TV / XGIMI projector / other). Android 8+ is needed for Goat Home App.
- Which parts do they want?
  - **A. Goat Home App** — the ad-free home screen, with CloudStream extensions opened like apps and Live TV
  - **B. Extensions and Live TV sources** — a CloudStream repository (code or link) and an M3U playlist, if they have them
  - **D. Ad blocking** (NextDNS, optional)
  - **E. Speed tweaks** (shorter animations, Google TV recommendations off)
  - **F. XGIMI power button** (full shutdown so the logo shows on every start) — XGIMI only
- Their first name for the greeting (optional).

## 1. Connect to the TV (needed for A, D, E, F)

1. Tell the user how to enable network debugging on the TV:
   Settings → Device Preferences → About → click **Build** 7 times → back → Developer options → turn on **USB debugging** and **Network debugging** (on Google TV: Settings → System → About → Android TV OS build).
2. On the PC, in the `windows` folder: run `get-adb.bat` (downloads Google's ADB), then `find-projector.bat`.
3. Run `setup-config.bat` (or write `config.bat` yourself with only `@echo off` and `set "KEY=value"` lines — **no comment lines**, CRLF endings).
   - Android 11+ / Google TV devices (Mi Box S 2nd gen, Chromecast with Google TV): there is no Network debugging, only *Wireless debugging*. Run `pair-device.bat` (pair code + address from the TV), which saves the address. The port changes after reboots.
4. First connection: the TV shows **"Allow network debugging?"** — the user ticks *Always allow* and presses **Allow**.

## 2. Collect keys (only for the parts chosen)

| Key | Needed for | How the user gets it |
|---|---|---|
| NextDNS profile ID | D | https://my.nextdns.io → new profile → the 6-character ID |
| NextDNS API key | A — "ads blocked today" counter (optional) | my.nextdns.io → Account → API |
| CloudStream repository code or link | B (optional) | the user provides it |
| M3U playlist link | B (optional) | the user provides it |

Write them into `windows/config.bat` (`NEXTDNS_ID`, `NEXTDNS_KEY`, `NAME`, `CS_REPO`, `M3U`). Nothing else.

## 3. Extensions and Live TV (B)

Goat Home ships no extensions. If the user gave a repository (`CS_REPO`) or a playlist (`M3U`), `install-goat-home.bat` hands them to Goat Home, which adds them. Then on the TV: Settings → Extensions (or the **+ Extensions** tile on Home) → open the repository → **Install** the extensions they want. More repositories: type a shortcode or a link there. Live TV playlists: Settings → Live TV sources.

## 4. Goat Home App (A)

1. Get `GoatHome.apk` from https://github.com/sherazi5110/Goat-HomeApp/releases/latest (or build it: `./scripts/fetch-upstream.sh` then `./gradlew :launcher:assembleRelease`, needs JDK 21 and the Android SDK, platform 36). Put it in the `windows` folder.
2. Run `install-goat-home.bat`. It installs the app, grants its permissions, backs up the current home screen and Home-button setting, makes Goat Home the home screen, and passes the keys from `config.bat`.
3. On the TV: if it asks **"Allow network debugging?"** again (Goat Home uses it for the memory panel and the in-app projector settings), the user allows it.
4. Check with a screenshot. Undo any time: `use-original-home.bat` (or `uninstall-goat-home.bat`).

What the user gets is described in the README. The Live TV tile is the first tile in "Streaming services", followed by one tile per installed extension.

## 6. Optional tweaks

- D: `ad-block-on.bat` (undo `ad-block-off.bat`)
- E: `speed-up.bat` (undo `undo-speed-up.bat`)
- F: `xgimi-power-full-off.bat` (undo `xgimi-power-standby.bat`)

## 7. Finish

Tell the user what was installed, where the undo scripts are, and that the `backup` folder next to the scripts must be kept for the undo scripts to work.
