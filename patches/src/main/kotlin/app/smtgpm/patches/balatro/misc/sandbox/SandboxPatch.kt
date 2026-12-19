/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.patches.balatro.misc.sandbox

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.smtgpm.patches.balatro.misc.offline.playOfflinePatch
import app.smtgpm.patches.balatro.shared.Constants.COMPATIBILITY_BALATRO_AN1
import app.smtgpm.patches.balatro.shared.Constants.PACKAGE_NAME
import org.w3c.dom.Element

private const val ACTIVITY = "Lorg/love2d/android/PlatformActivity;"

/** Permissions kept: haptics, and the app's own signature permission for its receivers. */
private val KEPT_PERMISSIONS = setOf(
    "android.permission.VIBRATE",
    "$PACKAGE_NAME.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
)

private val UNEXPORTED_COMPONENTS = setOf(
    "com.google.android.gms.games.internal.v2.appshortcuts.PlayGamesAppShortcutsActivity",
    "com.google.android.gms.auth.api.signin.RevocationBoundService",
)

/**
 * Removes every requested permission except [KEPT_PERMISSIONS]. Without INTERNET the app's
 * process is not in the `inet` group, so the kernel refuses any socket it opens: native code
 * included, whatever library asks. The `<queries>` block goes too, so the app cannot list
 * Facebook, Instagram, the Play Store or Play services: binding to billing and Play Games then
 * fails. The two exported Play Games components become private, so only the launcher activity
 * can be started by other apps.
 */
private val sandboxManifestPatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { document ->
            val manifest = document.documentElement
            if (manifest.getAttribute("package") != PACKAGE_NAME) {
                throw PatchException("Unexpected package ${manifest.getAttribute("package")}")
            }
            val permissions = document.getElementsByTagName("uses-permission")
            val removed = (0 until permissions.length).map { permissions.item(it) as Element }
                .filter { it.getAttribute("android:name") !in KEPT_PERMISSIONS }
            if (removed.none { it.getAttribute("android:name") == "android.permission.INTERNET" }) {
                throw PatchException("INTERNET permission not found")
            }
            removed.forEach { it.parentNode.removeChild(it) }

            val queries = document.getElementsByTagName("queries")
            (0 until queries.length).map { queries.item(it) }.forEach { it.parentNode.removeChild(it) }

            // Only the launcher stays reachable from other apps. These two Play Games entry points
            // (app shortcuts, sign-in revocation) have nothing to do once the game is offline.
            val unexported = listOf("activity", "service").flatMap { tag ->
                val nodes = document.getElementsByTagName(tag)
                (0 until nodes.length).map { nodes.item(it) as Element }
            }.filter { it.getAttribute("android:name") in UNEXPORTED_COMPONENTS }
            if (unexported.size != UNEXPORTED_COMPONENTS.size) {
                throw PatchException("Play Games components not found")
            }
            unexported.forEach { it.setAttribute("android:exported", "false") }
        }
    }
}

/**
 * Takes all network access away from the app, so nothing in it can send data, whatever it is.
 *
 * - Manifest: every permission removed except vibration (INTERNET, network state, Bluetooth,
 *   advertising ID, billing, license check, install referrer), the package-visibility queries,
 *   and the export of the Play Games shortcut activity and revocation service.
 * - `PlatformActivity.isInternetAvailable()` returns false: it reads the connectivity service,
 *   which needs the removed ACCESS_NETWORK_STATE permission.
 * - The Singular tracker is not started (`initializeSingular` returns at once).
 *
 * Needs "Play offline without Google sign-in": the game must not wait for cloud saves.
 */
@Suppress("unused")
val sandboxPatch = bytecodePatch(
    name = "Sandbox (no network, no permissions)",
    description = "Removes the internet permission and all other permissions except vibration, " +
        "so the app cannot connect to anything. Also turns off the Singular tracker.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BALATRO_AN1)

    dependsOn(sandboxManifestPatch, playOfflinePatch)

    execute {
        val activity = mutableClassDefBy(ACTIVITY)
        fun method(name: String, returnType: String) = activity.methods.singleOrNull {
            it.name == name && it.returnType == returnType && it.parameterTypes.isEmpty()
        } ?: throw PatchException("$name not found")

        method("isInternetAvailable", "Z").addInstructions(0, "const/4 v0, 0x0\nreturn v0")
        method("initializeSingular", "V").addInstructions(0, "return-void")
    }
}
