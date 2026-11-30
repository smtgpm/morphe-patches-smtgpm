# 🧩 smtgpm patches

Patches for **Belote.com** (`com.gameduell.mobile.belote`) and **French Tarot** by Eryod Soft
(`com.eryodsoft.android.cards.tarot.lite`), for use with [Morphe](https://morphe.software).

## ❓ About

Quality-of-life patches for the Unity card game Belote.com: the daily bonus is claimed for you,
collection packs open by themselves and fast, the forced ads are gone, and the game loads
reliably behind a VPN. Google sign-in keeps working through MicroG-RE.

Every patch can be selected on its own in Morphe Manager.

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

### French Tarot

| Patch | What it does |
|---|---|
| Remove ads | Removes banners, full-screen ads and reward videos, like the paid version. The ads consent ("cookies") screen goes with them. |
| Disable analytics and crash reports | Turns off Firebase Analytics, crash reports and the advertising ID, which the app collects without asking. |

**Tested on French Tarot 3.3.2 (versionCode 50000036), arm64-v8a.** The app is a single APK (no
split), so the `.apk` from the Play Store or APKPure can be patched directly. Newer versions are
allowed as experimental. How the patch works: [docs/tarot.md](docs/tarot.md).

### Supported Belote version

**Tested on Belote.com 2.12.9 (versionCode 2216), arm64-v8a.** Newer versions are allowed as
experimental: the game logic is compiled native code, and the patches find every method, field
and instruction they change **by name** at patch time. If the game changed something a patch
needs, that patch stops with the reason instead of changing the wrong code. To check a new
version before patching, see [docs/UPDATING.md](docs/UPDATING.md).

## 🚀 How to use

1. Install [MicroG-RE](https://github.com/MorpheApp/MicroG-RE/releases) on your phone and sign in
   to your Google account there (needed for "Login with Google").
2. Add this repository to Morphe Manager: tap the button below, or add
   `https://github.com/smtgpm/morphe-patches-smtgpm` as a patch source.

   <a href="https://morphe.software/add-source?github=smtgpm/morphe-patches-smtgpm">
     <img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" height="48">
   </a>

3. Get the original 2.12.9 split APK, either as an `.apkm` from APKMirror, or from a phone
   where it is installed:

   ```bash
   adb shell pm path com.gameduell.mobile.belote   # lists base.apk and split_config.arm64_v8a.apk
   adb pull <path>/base.apk
   adb pull <path>/split_config.arm64_v8a.apk
   zip -0 belote-2.12.9.apkm base.apk split_config.arm64_v8a.apk
   ```

4. In Morphe Manager, select the APKM, pick the patches you want, and patch.
5. The patched app has a different signature, so **uninstall the original first**. Link your
   progress to Google or Facebook before you do, then sign in again after installing.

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
  java -jar morphe-desktop.jar patch -p patches/build/libs/patches-<version>.mpp belote-2.12.9.apkm
  ```

- The native hook code lives in [native/belote](native/belote). After changing it, run
  `python3 native/belote/build.py` (needs `clang-18` and `ld.lld`) to regenerate
  `patches/src/main/kotlin/app/smtgpm/patches/belote/shared/NativeData.kt`, and commit both.
- **Is there a newer game version?** Run `python3 tools/check_game_updates.py`. It reads each
  game's tested version from the patches, looks up the latest one on Google Play and APKPure,
  and, if a phone is connected over adb, shows the installed version. Exit code 1 means an
  update was found.
- **New game version?** The patches find their targets by name. Run
  `python3 tools/check_update.py belote-NEW.apkm` and follow [docs/UPDATING.md](docs/UPDATING.md).

How the patches work, the addresses they use and how each one was tested are described in
[docs/belote.md](docs/belote.md) and [docs/tarot.md](docs/tarot.md).

## 🧑‍💻 Releases

Work happens on `dev` with [semantic commits](https://www.conventionalcommits.org/)
(`feat:`, `fix:`, `chore:`). `feat:` and `fix:` commits publish a pre-release from `dev`
(enable pre-releases for this source in Morphe Manager), and merging `dev` into `main`
publishes a stable release. Releases are created by [release.yml](.github/workflows/release.yml) only.

## ⚠️ Disclaimer

This project is not affiliated with GameDuell, Eryod Soft or the Morphe project. Patching changes the
game client and may break the game's terms of service. Use it at your own risk.

## 📜 License

smtgpm patches are licensed under the [GNU General Public License v3.0](LICENSE).
