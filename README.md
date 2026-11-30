# 🧩 smtgpm patches

Quality-of-life patches for two card games, for use with [Morphe](https://morphe.software):

- [🃏 **Belote.com**](#-belotecom) by GameDuell (`com.gameduell.mobile.belote`)
- [🎴 **French Tarot**](#-french-tarot) by Eryod Soft (`com.eryodsoft.android.cards.tarot.lite`)

Every patch can be selected on its own in Morphe Manager.

## 🚀 Add the source

Add this repository to Morphe Manager: tap the button below, or add
`https://github.com/smtgpm/morphe-patches-smtgpm` as a patch source. Then follow the steps for
your game below.

<a href="https://morphe.software/add-source?github=smtgpm/morphe-patches-smtgpm">
  <img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" height="48">
</a>

The patched app has a different signature than the original, so **uninstall the original
first**.

## 🃏 Belote.com

The daily bonus is claimed for you, collection packs open by themselves and fast, the forced ads
are gone, and the game loads reliably behind a VPN. Google sign-in keeps working through
MicroG-RE.

| Patch | What it does |
|---|---|
| Claim daily wheel automatically | Claims the free daily wheel spin in the background when it is ready, and the chip counter counts up. A wheel opened with a free spin spins, collects and closes by itself. |
| Open packs automatically | Opening "My packs" opens every unopened pack one after another, all cards at once and without pauses, star packs included. |
| Remove full-screen ads | Removes every full-screen ad in the game. Optional reward videos stay. |
| Fast startup on VPN | Stops the loading screen from hanging when a download stalls, e.g. behind a VPN. |
| Rotate in both landscape directions | The game turns with the phone when it is held upside down in landscape. |
| Claim missions automatically | Claims daily missions as soon as they are done, even during a game, so the next one starts right away. |
| Fast game end | Shows the result screen right after the last trick instead of one second later. |
| MicroG-RE support | Allows Google sign-in through MicroG-RE (needed after patching). |

**Tested on 2.12.9 (versionCode 2216), arm64-v8a.** Newer versions are allowed as experimental:
the game logic is compiled native code, and the patches find every method, field and instruction
they change **by name** at patch time. If the game changed something a patch needs, that patch
stops with the reason instead of changing the wrong code. To check a new version before
patching, see [docs/UPDATING.md](docs/UPDATING.md).

### How to patch

1. Install [MicroG-RE](https://github.com/MorpheApp/MicroG-RE/releases) on your phone and sign in
   to your Google account there (needed for "Login with Google").
2. Get the original 2.12.9 split APK, either as an `.apkm` from APKMirror, or from a phone
   where it is installed:

   ```bash
   adb shell pm path com.gameduell.mobile.belote   # lists base.apk and split_config.arm64_v8a.apk
   adb pull <path>/base.apk
   adb pull <path>/split_config.arm64_v8a.apk
   zip -0 belote-2.12.9.apkm base.apk split_config.arm64_v8a.apk
   ```

3. In Morphe Manager, select the APKM, pick the patches you want, and patch.
4. **Link your progress to Google or Facebook** before uninstalling the original, then sign in
   again after installing the patched app.

How each patch works and how it was tested: [docs/belote.md](docs/belote.md).

## 🎴 French Tarot

The free version runs like the paid one, without ads, and stops sending analytics and crash
reports.

| Patch | What it does |
|---|---|
| Remove ads | Removes banners, full-screen ads and reward videos, like the paid version. The ads consent ("cookies") screen goes with them. |
| Disable analytics and crash reports | Turns off Firebase Analytics, crash reports and the advertising ID, which the app collects without asking. |

**Tested on 3.3.2 (versionCode 50000036), arm64-v8a.** Newer versions are allowed as
experimental: the patches find the code they change by its content, not by its obfuscated names.

### How to patch

1. Download the 3.3.2 APK from [APKPure](https://apkpure.com/french-tarot/com.eryodsoft.android.cards.tarot.lite).
   It is a single APK, not a split. Morphe Manager's "help me find it" has no download page for
   this app and opens a web search instead.
2. In Morphe Manager, select the APK, pick the patches you want, and patch.
3. Game statistics stay on the phone and are lost when the original is uninstalled.

How each patch works and how it was tested: [docs/tarot.md](docs/tarot.md).

## 🩹 Patches list

<!-- PATCHES_START -->
> **[v1.3.0-dev.4](https://github.com/smtgpm/morphe-patches-smtgpm/releases/tag/v1.3.0-dev.4)**&nbsp;&nbsp;&middot;&nbsp;&nbsp;`dev`&nbsp;&nbsp;&middot;&nbsp;&nbsp;**10 patches** across **2 apps**&nbsp;&nbsp;&middot;&nbsp;&nbsp;[Full details](PATCHES.md)

| # | App | Patches | Version | Package |
|---|---|---|---|---|
| 1 | [**Belote.com**](PATCHES.md#belotecom-comgameduellmobilebelote) | 8 | `2.12.9` | [`com.gameduell.mobile.belote`](https://play.google.com/store/apps/details?id=com.gameduell.mobile.belote) |
| 2 | [**French Tarot**](PATCHES.md#french-tarot-comeryodsoftandroidcardstarotlite) | 2 | `3.3.2` | [`com.eryodsoft.android.cards.tarot.lite`](https://play.google.com/store/apps/details?id=com.eryodsoft.android.cards.tarot.lite) |
<!-- PATCHES_END -->

## 🛠️ Building locally

- Run `./gradlew buildAndroid`. The bundle is written to `patches/build/libs/patches-*.mpp`.
- Patch with [Morphe Desktop](https://github.com/MorpheApp/morphe-desktop) like any other bundle:

  ```bash
  java -jar morphe-desktop.jar patch -p patches/build/libs/patches-<version>.mpp <game>.apk(m)
  ```

- **Is there a newer game version?** Run `python3 tools/check_game_updates.py`. It reads each
  game's tested version from the patches, looks up the latest one on Google Play and APKPure,
  and, if a phone is connected over adb, shows the installed version. Exit code 1 means an
  update was found.

### Belote.com

- The native hook code lives in [native/belote](native/belote). After changing it, run
  `python3 native/belote/build.py` (needs `clang-18` and `ld.lld`) to regenerate
  `patches/src/main/kotlin/app/smtgpm/patches/belote/shared/NativeData.kt`, and commit both.
- **New game version?** The patches find their targets by name. Run
  `python3 tools/check_update.py belote-NEW.apkm` and follow [docs/UPDATING.md](docs/UPDATING.md).

### French Tarot

- Plain bytecode and manifest patches, no native code. A new version only needs the patches
  applied and the game tried; [docs/tarot.md](docs/tarot.md) lists what each patch looks for.

## 🧑‍💻 Releases

Work happens on `dev` with [semantic commits](https://www.conventionalcommits.org/)
(`feat:`, `fix:`, `chore:`). `feat:` and `fix:` commits publish a pre-release from `dev`
(enable pre-releases for this source in Morphe Manager), and merging `dev` into `main`
publishes a stable release. Releases are created by [release.yml](.github/workflows/release.yml) only.

## ⚠️ Disclaimer

This project is not affiliated with GameDuell, Eryod Soft or the Morphe project. Patching
changes the game client and may break the game's terms of service. Use it at your own risk.

## 📜 License

smtgpm patches are licensed under the [GNU General Public License v3.0](LICENSE).
