/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.patches.tarot.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

internal object Constants {
    const val PACKAGE_NAME = "com.eryodsoft.android.cards.tarot.lite"
    const val VERSION = "3.3.2"

    val COMPATIBILITY_TAROT = Compatibility(
        name = "French Tarot",
        packageName = PACKAGE_NAME,
        apkFileType = ApkFileType.APK,
        appIconColor = 0x1B5E20,
        signatures = setOf(
            // SHA-256 of Eryod Soft's signing certificate.
            "36d9f9b1c1043305643e5964c006270693d6a5afe92e26ce0621f7df437d23e2",
        ),
        targets = listOf(
            // Last version tested.
            AppTarget(version = VERSION),
            // The patches match code by its content, not by obfuscated names.
            AppTarget(
                version = null,
                isExperimental = true,
                description = "Untested version.",
            ),
        ),
    )
}
