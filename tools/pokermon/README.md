# Pokermon for Balatro AN1 1.9

This experimental build runs Pokermon 3.9.2-1221a with Steamodded 26.1223.0.
Use a separate test installation with its own saves. Switching content can make a run impossible to resume.

## Local build

Use Python 3.11 or newer. Put the trusted upstream archives in the same folder.
Keep the filenames `Pokermon-main.zip` and `smods-26.1223.0.zip`.
The compiler reads the original AN1 APK and applies the supplied manifests to a private copy of its assets.
It uses no desktop Lovely binary.

```sh
python3 tools/pokermon/build.py /path/to/balatro_1.9-an1.com.apk /path/to/balatroMods /tmp/pokermon.zip
python3 -m unittest discover -s tools/pokermon
./gradlew :patches:buildAndroid
```

On the same computer, select **Pokermon (experimental)** in Morphe and set **Compiled Pokermon ZIP**
to the absolute output path. Disable **In-game mods** and **Skip intro animation**.
The standalone build skips the splash and depends on **Offline sandbox** and **Clear all AN1 Repack additions**.
The patch does not change the app ID. Use a separate clone for testing.

Keep the generated ZIP private. It contains executable mod code, game scripts and mod assets.
Only load trusted inputs. Keep the upstream license and credits files with the mods.

## Compatibility

The compiler targets these releases only. The adjacent rules CSV lists match counts before limits.
The Android adapter uses LÖVE's filesystem and supplies a subset of the Lovely 0.9 API.
It cannot reload patches at runtime. Rebuild to change mods.
This build does not include Pocket Grove, the normal Morphe catalog or the unlock and manual backup controls.

The test build had 50 unmatched rules out of 1,147, including three Pokermon patterns.
The shiny shader used a fallback on the Android emulator. A successful launch does not verify every card,
save migration, shader or mod setting.

## Credits

[Pokermon](https://github.com/InertSteak/Pokermon) and [Steamodded](https://github.com/Steamodded/smods) include GPLv3 license files.
The build tool reads manifests in the format defined by [Lovely](https://github.com/ethangreen-dev/lovely-injector) by Ethan Green and contributors (MIT).
Pokermon also acknowledges [Cryptid](https://github.com/SpectralPack/Cryptid) and [Betmma’s mods](https://github.com/betmma/my_balatro_mods).

The following credits come from Pokermon 3.9.2-1221a. See the in-game Credits tab for guest artists and the [upstream credits](https://github.com/InertSteak/Pokermon#credits) for updates.

| Role | Contributors |
|---|---|
| Lead developer | InertSteak |
| Developers | SDM0, Jevonnissocoolman, Ishtech, Fem, MathIsFun_, Kek, Eternalnacho, Emma |
| Graphic design | GayCoonie, Joey J. Jester, Larantula, The Kuro, Lemmanade, Yamper, MyDude, Numbuh 214, SMG9000, Sonfive, PrincessRoxie, Catzzadilla, bt, KatRoman |
| Game design | Xilande, Lemmanade, PrincessRoxie, Catzzadilla, bt, Emma |
| Sound | Dread |
| QA | Lemmanade, drspectred |
| Localization | Rafael, PainKiller, FlamingRok, Mr. Onyx, PIPIKAI, PanbimboGD, HuyCorn, IlPastaio, heyctf |
| Community management | Astra, Kaethela |
| Special thanks | Marie\|Tsunami, CBMX, 64x64 Pokémon Sprite Resource and the community |
