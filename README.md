# 🧩 smtgpm patches

Patches for card games and YouTube Music, for use with [Morphe](https://morphe.software).

<a href="https://morphe.software/add-source?github=smtgpm/morphe-patches-smtgpm">
  <img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" height="48">
</a>

Or add `https://github.com/smtgpm/morphe-patches-smtgpm` as a patch source in Morphe Manager.
The patched app is signed differently, so **uninstall the original first**.

## 🎮 Patched apps

| App | Package | Tested version | Get the APK |
|---|---|---|---|
| **Belote.com** (GameDuell) | `com.gameduell.mobile.belote` | 2.12.9 (arm64-v8a) | APKMirror `.apkm` |
| **French Tarot** (Eryod Soft) | `com.eryodsoft.android.cards.tarot.lite` | 3.3.2 (arm64-v8a) | [APKPure](https://apkpure.com/french-tarot/com.eryodsoft.android.cards.tarot.lite) |
| **YouTube Music** (Google) | `com.google.android.apps.youtube.music` | Same as the official Morphe patches | APKMirror `.apk` |

Newer versions can be patched as experimental. A patch that can't find its target stops with
the reason instead of changing the wrong code.

<details>
<summary><img src=".github/assets/icons/belote.png" alt="" height="36" align="center">&nbsp; <b>Belote.com</b> · 9 patches</summary>

| Patch | What it does |
|---|---|
| Claim daily wheel automatically | Claims the free daily wheel spin in the background when it is ready. |
| Open packs automatically | Opens every unopened pack in "My packs", fast and without pauses. |
| Remove full-screen ads | Removes full-screen ads. Optional reward videos stay. |
| Fast startup on VPN | Stops the loading screen from hanging when a download stalls. |
| Rotate in both landscape directions | Turns with the phone when it is held upside down. |
| Claim missions automatically | Claims daily missions as soon as they are done. |
| Fast game end | Shows the result screen right after the last trick. |
| Keep the game connection in the background | Switching to another app for a few minutes, e.g. to read a message, no longer drops you from the table. |
| MicroG-RE support | Allows Google sign-in through MicroG-RE. |

**Before patching:** install [MicroG-RE](https://github.com/MorpheApp/MicroG-RE/releases) and
sign in there, and link your progress to Google or Facebook before uninstalling the original.
Input is the split APK as an `.apkm`; to build one from a phone:

```bash
adb shell pm path com.gameduell.mobile.belote
adb pull <path>/base.apk && adb pull <path>/split_config.arm64_v8a.apk
zip -0 belote-2.12.9.apkm base.apk split_config.arm64_v8a.apk
```

Details: [docs/belote.md](docs/belote.md) · New game version: [docs/UPDATING.md](docs/UPDATING.md)

</details>

<details>
<summary><img src=".github/assets/icons/tarot.png" alt="" height="36" align="center">&nbsp; <b>French Tarot</b> · 2 patches</summary>

| Patch | What it does |
|---|---|
| Remove ads | Removes all ads, like the paid version. The ads consent ("cookies") screen goes with them. |
| Disable analytics and crash reports | Turns off Firebase Analytics, crash reports and the advertising ID. |

Input is the single APK from APKPure. Game statistics stay on the phone and are lost when the
original is uninstalled.

Details: [docs/tarot.md](docs/tarot.md)

</details>

<details>
<summary><b>YouTube Music</b> · 1 patch</summary>

| Patch | What it does |
|---|---|
| Open Spotify links | Spotify song and album links open the same song or album in YouTube Music. |

Apply it in the same run as the official Morphe YouTube Music patches. After installing, turn
on the links once: **Settings → Apps → YouTube Music → Open by default → Add links**, and tick
`open.spotify.com`, `spotify.link` and `spotify.app.link`. If the Spotify app is installed, it
keeps its own links; turn off "Open supported links" for Spotify, or use **Share → Play on
YouTube Music** from any app.

The title and artist are read from Spotify and searched on YouTube Music, which opens the top
result. Spotify playlist and artist links are handed back to Spotify or the browser.

</details>

## 🩹 Patches list

<!-- PATCHES_START -->
> **[v1.5.0-dev.1](https://github.com/smtgpm/morphe-patches-smtgpm/releases/tag/v1.5.0-dev.1)**&nbsp;&nbsp;&middot;&nbsp;&nbsp;`dev`&nbsp;&nbsp;&middot;&nbsp;&nbsp;**12 patches** across **3 apps**&nbsp;&nbsp;&middot;&nbsp;&nbsp;[Full details](PATCHES.md)

| # | App | Patches | Version | Package |
|---|---|---|---|---|
| 1 | [**Belote.com**](PATCHES.md#belotecom-comgameduellmobilebelote) | 9 | `2.12.9` | [`com.gameduell.mobile.belote`](https://play.google.com/store/apps/details?id=com.gameduell.mobile.belote) |
| 2 | [**French Tarot**](PATCHES.md#french-tarot-comeryodsoftandroidcardstarotlite) | 2 | `3.3.2` | [`com.eryodsoft.android.cards.tarot.lite`](https://play.google.com/store/apps/details?id=com.eryodsoft.android.cards.tarot.lite) |
| 3 | [**YouTube Music**](PATCHES.md#youtube-music-comgoogleandroidappsyoutubemusic) | 1 | `experimental 9.46.51`, `experimental 9.45.51`, `experimental 9.44.52`, `9.30.53`, `9.20.53`, `9.15.51` | [`com.google.android.apps.youtube.music`](https://play.google.com/store/apps/details?id=com.google.android.apps.youtube.music) |
<!-- PATCHES_END -->

<details>
<summary><b>🛠️ Building and releases</b></summary>

- `./gradlew buildAndroid` writes the bundle to `patches/build/libs/patches-*.mpp`.
- `python3 tools/check_game_updates.py` checks Google Play and APKPure for newer game versions
  (exit code 1 = update found).
- Belote's native hook code is in [native/belote](native/belote); after changing it, run
  `python3 native/belote/build.py` and commit the regenerated `NativeData.kt`.
- Work happens on `dev` with [semantic commits](https://www.conventionalcommits.org/). `feat:`
  and `fix:` publish a pre-release; merging into `main` publishes a stable release.

</details>

## ⚠️ Disclaimer

Not affiliated with GameDuell, Eryod Soft or the Morphe project. Patching changes the game
client and may break the game's terms of service. Use at your own risk.

Licensed under the [GNU General Public License v3.0](LICENSE).
