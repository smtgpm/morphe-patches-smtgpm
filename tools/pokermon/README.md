# Pokermon for Balatro 1.9

Select **Pokermon (experimental)** in Morphe when patching AN1 or APKVision 1.9.
Morphe also applies repack cleanup, **Offline sandbox** and **In-game mods**.
**Skip intro animation** is optional.

The first patch downloads about 55 MB from GitHub. Morphe checks both archives against
pinned SHA-256 hashes before extracting them. No ZIP selection or Python setup is needed.
Later builds can use the verified downloads offline while they remain in the patcher's cache.
On Android, Morphe Manager shares this cache between patch runs. Clearing it or changing
a pinned revision requires downloading the affected archive again.
If verification fails, patching stops. Check your connection and retry. If GitHub has
changed the archives, an updated patch may be needed. The game itself stays offline.

## Settings

Open **Mods** on the title screen or **Settings → Mods**, then choose **Cards & packs → Pokermon**.
Enable the pack and close the menu to reload. During a run the change waits for the next launch.
A failed startup returns to the normal catalog on the next launch.

Reopen Pokermon to access [all six settings groups and screenshots](../../docs/balatro-mods.md#pokermon).
The three switches from earlier builds migrate to Pokermon’s own configuration on first load.

The two modes share settings. Each has its own three profiles, collection progress and checkpoints.
Switch back to resume a run in its original mode. Import backups in the mode where they were made.
Export important saves before testing.

## Regenerating the edit plan

Maintainers need Python 3.11 or newer. Put Pokermon 3.9.2-1221a and Steamodded 26.1223.0
in one directory as `Pokermon-main.zip` and `smods-26.1223.0.zip`. Match the revisions in
`PokermonSources.kt`. Build two APKs with cleanup, Offline sandbox and In-game mods.
Leave Pokermon off and enable Skip intro animation only for the second build.

```sh
python3 tools/pokermon/plan.py /path/to/balatroMods patches/src/main/resources/balatro/pokermon.plan.gz catalog.apk skip-intro.apk
python3 -m unittest discover -s tools/pokermon
(cd tools/pokermon && texlua tests.lua)
```

Regenerate the plan whenever the affected Lua files, adapter or mod versions change.
The plan stores copy instructions, inserted text and hashes for both input and output.
Keep the APKs private and preserve upstream licenses.

## Compatibility

This experimental adapter supports a subset of the Lovely 0.9 API. Its rules CSV lists match counts before limits.
The combined test build had 61 unmatched rules out of 1,147. One shiny shader fell back on the emulator.
The first-run tutorial can start a new game directly until completed. Individual cards and all mod combinations
have not been exhaustively tested.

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
