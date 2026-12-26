/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.patches.balatro.layout

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patcher.patch.stringOption
import app.smtgpm.patches.balatro.misc.an1.removeRepackPatch
import app.smtgpm.patches.balatro.misc.sandbox.sandboxPatch
import app.smtgpm.patches.balatro.shared.Constants.COMPATIBILITY_BALATRO_REPACK
import java.io.File
import java.util.zip.ZipFile

@Suppress("unused")
val pokermonPatch = rawResourcePatch(
    name = "Pokermon (experimental)",
    description = "Loads a local Steamodded and Pokermon build. Use a separate install with In-game mods disabled.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_BALATRO_REPACK)
    dependsOn(removeRepackPatch, sandboxPatch)

    val overlay by stringOption(
        key = "overlay",
        title = "Compiled Pokermon ZIP",
        description = "Absolute path to the ZIP created by tools/pokermon/build.py on this machine.",
        required = true,
    )

    execute {
        val file = File(overlay ?: throw PatchException("Select the compiled Pokermon ZIP"))
        if (!file.isAbsolute || !file.isFile) throw PatchException("Cannot read the compiled Pokermon ZIP")
        val main = get("assets/main.lua")
        if (main.readText().contains("G.MORPHE_CONTENT")) {
            throw PatchException("Disable In-game mods for the standalone Pokermon build")
        }
        ZipFile(file).use { zip ->
            val required = listOf("main.lua", "game.lua", "Mods/Pokermon/Pokermon.json", "Mods/Steamodded/version.lua")
            if (required.any { zip.getEntry("assets/$it") == null }) {
                throw PatchException("Expected a compiled Pokermon overlay")
            }
            val assets = main.parentFile.canonicalFile
            for (entry in zip.entries()) {
                val path = entry.name
                if (!path.startsWith("assets/") || entry.isDirectory ||
                    path.split('/').any { it.isEmpty() || it == "." || it == ".." || '\\' in it }
                ) throw PatchException("Invalid Pokermon asset path")
                val target = if (path.startsWith("assets/Mods/")) {
                    assets.resolve(path.removePrefix("assets/"))
                } else {
                    get(path)
                }
                if (!target.canonicalFile.startsWith(assets)) throw PatchException("Invalid Pokermon asset path")
                target.parentFile.mkdirs()
                zip.getInputStream(entry).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }
}
