# Balatro on Android

These patches support **[AN1](https://an1.com/7388-balatro-apk.html) and [APKVision](https://apkvision.org/games/strategy/balatro-116978/download/v1.9-apk/) 1.9, build 48 (ARM64)**. The Play Store build is unsupported.
Check your file against the [tested APK hashes](balatro-cleanup.md). Cleanup removes known additions but cannot guarantee a third-party APK is safe.

## Setup

1. Back up your progress before replacing an installation. Uninstalling can erase local saves.
2. In [Morphe Manager](../README.md), select your APK. Keep **Remove potential malicious code (AN1 or APKVision)** and **Offline sandbox** enabled. Cleanup alone leaves internet access on.
3. Select **In-game mods**. Leave **Skip intro animation** on if you want to go straight to the menu.
4. For Pokémon cards, also select **Pokermon**. Morphe downloads and verifies about 55 MB the first time. No ZIP selection is needed.
5. For [community mods](#community-mods), select **Steamodded Mod Loader** and enter the repositories in its options.
6. Patch and install. All catalog entries start switched off.

## In-game mods

Tap **Mods** on the title screen or **Options → Settings → Mods** during a run.
Choose a category, tap a mod and turn on **Enable**. Green means on. Blue means off.
**Back** returns to the same category. You can combine mods and change them without patching again.

[All 17 mods and their settings](balatro-mods.md#individual-mods) · [Screenshots](balatro-mods.md#screenshots)

![Balatro Mods menu with category filters](balatro/catalog.png)

| To try | Where to go |
|---|---|
| Hand labels, suit badges or scoring speed | **Quality of life** |
| Pick your first shop Joker or hold cards between shops | **Gameplay** |
| Unlock a challenge or change starting money and slots | **Cheats** |
| Add a Grove Pack to new runs | **Cards & packs → [Pocket Grove](balatro-mods.md#pocket-grove) → New runs** |
| Switch to Pokémon cards | **Cards & packs → [Pokermon](balatro-mods.md#pokermon) → Enable**, then close the menu |

## Community mods

**Only install code you trust.** Lua mods run inside the game and can change or delete local saves.
The offline sandbox blocks direct network access. It does not isolate one mod from another.
Back up your data before testing a new combination.

1. Select **Steamodded Mod Loader** for a supported 1.9 repack. It includes the catalog, cleanup and offline sandbox.
2. In **GitHub repositories**, paste public GitHub URLs or `owner/repo` names separated by commas, spaces or newlines. Include any dependencies. Use the separate **Pokermon** patch for Pokermon itself.
3. Patch, install, then open **Mods → Community**. Tap a mod to enable it and its packaged dependencies. Disable dependent mods first when turning off a library.
4. Close the menu from the title screen to reload. During a run, selections wait for the next launch. **Disable all** turns off community additions. Adding or updating repositories requires repatching.

![Community menu showing the two local test mods running on Android 14](balatro/community.png)

This example passed packaging checks. The four upstream mods have not been tested together in gameplay.

```text
Balatro-Mods/CFJoker, jlwoolf/balatro-dna-splice, jlwoolf/balatro-loader-api, jlwoolf/balatro-config-api
```

A plain repository name resolves its current default branch at patch time. GitHub may rate-limit lookups.
For reproducible builds, copy the `owner/repo@commit#sha256` entries from the patch log or
`assets/community.tsv` inside the APK. For example, the tested CFJoker archive is:

```text
Balatro-Mods/CFJoker@027bca2ad3407aa8d1ff20836441f6d81b227238#ba263f659aae22f5b346a529b42f37f22a28daab6317dd367a49f0b312b4e31d
```

The digest verifies the archive against the supplied pin. A first download without a pin has no independent integrity check.

### Compatibility

Use one [Steamodded JSON manifest](https://docs.smods.dev/API%20Documentation/Mod-Metadata/) per repository at its root, with a Lua entry point.
The importer checks dependency IDs, conflicts, cycles and duplicate IDs and prefixes. Steamodded checks version constraints when loading.
Alternative dependencies, legacy headers, native binaries, custom shaders and additional Lovely patches are unsupported.
Archives are limited to 64 MiB compressed and 4,096 entries each, 32 MiB per extracted file (1 MiB for JSON) and 256 MiB extracted across community mods.
The importer packages common Lua, image, audio, font and text formats. Desktop controls and APIs may still fail on Android.

### Profiles and recovery

Each selected set of mod IDs and archive hashes has separate progress. Select the same set to return to its saves.
If Pokermon is packaged, community mods run alongside it. Enabling one also enables Pokermon.
Turn off all community mods to return to the original Pokermon profiles, then disable Pokermon for the base game.
Settings remain shared. Old profiles stay on disk.

If a selected archive changes or disappears, select your mods again. A crash before reaching the title screen leaves a startup marker.
The next launch clears the selection. This recovery covers startup failures only. If a mod fails later, disable it from the title screen.

## Saves and restarts

- **Offline sandbox** keeps saves on your device. Google sign-in and cloud sync are disabled.
- **Easy Mode**, **Extra Slots**, **Choose First Shop Joker** and **Pocket Grove** apply to new runs.
- **Unlocks** persist after you switch the mod off. **Unlock All** permanently disables achievements for that profile after confirmation.
- **Pokermon** uses separate profiles. Switch back to resume your normal run. Switch modes from the title screen for an immediate reload. During a run, the change waits until the next launch.

Missing Pokermon? Check that you selected its separate patch in Manager. [Pokermon setup and troubleshooting](../tools/pokermon/README.md)

[Technical notes and cleanup checks](balatro-cleanup.md) · [Earlier AN1 audit](balatro-security-audit.md)
