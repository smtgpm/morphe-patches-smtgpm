/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.patches.belote.game

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.smtgpm.patches.belote.shared.Constants.COMPATIBILITY_BELOTE
import app.smtgpm.patches.belote.shared.resignFixPatch
import org.w3c.dom.Element

private const val UNITY_PLAYER = "Lcom/unity3d/player/UnityPlayer;"
private const val EXTENSION = "Lapp/smtgpm/extension/belote/KeepConnectionPatch;"
private const val SERVICE = "app.smtgpm.extension.belote.KeepConnectionService"

/** Declares the extension's foreground service (Android 14+ needs a service type). */
private val keepConnectionManifestPatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { document ->
            val manifest = document.documentElement
            val existing = (0 until manifest.childNodes.length).map { manifest.childNodes.item(it) }
                .filterIsInstance<Element>().filter { it.tagName == "uses-permission" }
                .map { it.getAttribute("android:name") }.toSet()
            listOf(
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            ).filter { it !in existing }.forEach { permission ->
                manifest.appendChild(
                    document.createElement("uses-permission").apply { setAttribute("android:name", permission) },
                )
            }

            val application = document.getElementsByTagName("application").item(0) as Element
            application.appendChild(
                document.createElement("service").apply {
                    setAttribute("android:name", SERVICE)
                    setAttribute("android:exported", "false")
                    setAttribute("android:foregroundServiceType", "specialUse")
                    appendChild(
                        document.createElement("property").apply {
                            setAttribute("android:name", "android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE")
                            setAttribute("android:value", "Keeps an online card game table connected while the player briefly uses another app")
                        },
                    )
                },
            )
        }
    }
}

/**
 * Android pauses the Unity engine (UnityPlayer.onPause) as soon as another app comes to the
 * front. While paused the game sends nothing on its table connection (GameServer over
 * WebSocket), and a few seconds later Android freezes the whole process (cached app freezer),
 * network threads included; the server drops the connection, and back in the game the
 * reconnection fails and the player is kicked from the table. The extension defers that pause
 * by a few minutes, like Unity does in multi-window mode, runs a foreground service meanwhile
 * so the process is not frozen, and cancels both when the game comes back.
 */
@Suppress("unused")
val keepConnectionPatch = bytecodePatch(
    name = "Keep the game connection in the background",
    description = "Switching to another app for a few minutes, e.g. to read a message, no longer drops you from the table.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BELOTE)

    dependsOn(resignFixPatch, keepConnectionManifestPatch)

    extendWith("extensions/extension.mpe")

    execute {
        val player = mutableClassDefBy(UNITY_PLAYER)
        fun method(name: String) = player.methods.firstOrNull { it.name == name && it.parameterTypes.isEmpty() }
            ?: throw PatchException("UnityPlayer.$name() not found")

        method("onPause").addInstructionsWithLabels(
            0,
            """
                iget-object v0, p0, $UNITY_PLAYER->mActivity:Landroid/app/Activity;
                invoke-static { p0, v0 }, $EXTENSION->deferPause(Ljava/lang/Object;Landroid/app/Activity;)Z
                move-result v0
                if-eqz v0, :pause
                return-void
                :pause
                nop
            """,
        )
        method("onResume").addInstructionsWithLabels(
            0,
            """
                invoke-static { }, $EXTENSION->skipResume()Z
                move-result v0
                if-eqz v0, :resume
                return-void
                :resume
                nop
            """,
        )
    }
}
