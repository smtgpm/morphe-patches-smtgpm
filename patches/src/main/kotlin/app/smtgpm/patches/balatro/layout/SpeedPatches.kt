/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.patches.balatro.layout

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.ResourcePatchContext
import app.morphe.patcher.patch.rawResourcePatch
import app.smtgpm.patches.balatro.shared.Constants.COMPATIBILITY_BALATRO_AN1
import app.smtgpm.patches.balatro.shared.Constants.PACKAGE_NAME

/** Replaces exactly one occurrence of [old] in a Lua file of the game. */
internal fun ResourcePatchContext.editLua(path: String, old: String, new: String) {
    if (packageMetadata.packageName != PACKAGE_NAME) throw PatchException("Not Balatro")
    val file = get(path)
    if (!file.isFile) throw PatchException("$path not found")
    val lua = file.readText()
    if (lua.split(old).size != 2) throw PatchException("Code to change not found in $path")
    file.writeText(lua.replace(old, new))
}

/**
 * `Game:splash_screen` (assets/game.lua) already skips the logo animation when the setting
 * `skip_splash` is "Yes", but the game has no option to set it. The check is made always true,
 * so the game opens on the main menu.
 */
@Suppress("unused")
val skipIntroPatch = rawResourcePatch(
    name = "Skip intro animation",
    description = "Opens the main menu directly instead of playing the animated logo at launch.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BALATRO_AN1)

    execute {
        editLua(
            "assets/game.lua",
            "if G.SETTINGS.skip_splash == 'Yes' then",
            "if true then -- Morphe: skip intro",
        )
    }
}

/**
 * Appends resources/balatro/fast_forward.lua to assets/main.lua: while a played hand is scored,
 * a fast-forward button is drawn at the right edge. Tapping it runs the game's update loop many
 * times per frame (event timer pushed forward, sound muted) until scoring is over, so the hand's
 * final score, money and joker effects are applied exactly as without the patch.
 */
@Suppress("unused")
val scoringFastForwardPatch = rawResourcePatch(
    name = "Fast-forward scoring",
    description = "Shows a fast-forward button while a played hand is scored. " +
        "Tapping it jumps to the end of the scoring animation.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BALATRO_AN1)

    execute {
        if (packageMetadata.packageName != PACKAGE_NAME) throw PatchException("Not Balatro")
        val code = object {}.javaClass.getResourceAsStream("/balatro/fast_forward.lua")
            ?.bufferedReader()?.readText() ?: throw PatchException("fast_forward.lua missing from the patches")
        val main = get("assets/main.lua")
        val lua = main.readText()
        if ("function love.mousepressed" !in lua || "function love.draw" !in lua) {
            throw PatchException("Unexpected main.lua")
        }
        main.writeText(lua.trimEnd() + "\n" + code)
    }
}
