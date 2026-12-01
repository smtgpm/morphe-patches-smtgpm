/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.patches.music.spotify

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.smtgpm.patches.music.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC
import org.w3c.dom.Element

private const val ACTIVITY = "app.smtgpm.extension.music.SpotifyLinkActivity"

/** Declares the extension activity that receives Spotify links. */
private val openSpotifyLinksManifestPatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { document ->
            fun Element.child(tag: String, vararg attributes: Pair<String, String>): Element =
                document.createElement(tag).also { element ->
                    attributes.forEach { (name, value) -> element.setAttribute(name, value) }
                    appendChild(element)
                }

            fun Element.viewFilter(): Element = child("intent-filter").apply {
                child("action", "android:name" to "android.intent.action.VIEW")
                child("category", "android:name" to "android.intent.category.DEFAULT")
                child("category", "android:name" to "android.intent.category.BROWSABLE")
            }

            val application = document.getElementsByTagName("application").item(0) as Element
            application.child(
                "activity",
                "android:name" to ACTIVITY,
                "android:exported" to "true",
                // Shown in the share sheet.
                "android:label" to "Play on YouTube Music",
                "android:theme" to "@android:style/Theme.Translucent.NoTitleBar",
                "android:excludeFromRecents" to "true",
                "android:noHistory" to "true",
                // Opens over the app that had the link, not over YouTube Music.
                "android:taskAffinity" to "",
            ).apply {
                // Songs and albums: open.spotify.com/track/<id>, open.spotify.com/intl-fr/album/<id>.
                viewFilter().apply {
                    child("data", "android:scheme" to "https")
                    child("data", "android:host" to "open.spotify.com")
                    listOf("track", "album").forEach { type ->
                        child("data", "android:pathPrefix" to "/$type/")
                        child("data", "android:pathPattern" to "/intl-.*/$type/.*")
                    }
                }
                // Short links, which can also lead to a playlist or an artist: those are handed
                // back to Spotify or the browser.
                viewFilter().apply {
                    child("data", "android:scheme" to "https")
                    child("data", "android:host" to "spotify.link")
                    child("data", "android:host" to "spotify.app.link")
                }
                // Links shared as text, for apps that open links in their own browser.
                child("intent-filter").apply {
                    child("action", "android:name" to "android.intent.action.SEND")
                    child("category", "android:name" to "android.intent.category.DEFAULT")
                    child("data", "android:mimeType" to "text/plain")
                }
            }
        }
    }
}

/**
 * Spotify links open in YouTube Music. The extension activity reads the title and artist from
 * Spotify, searches YouTube Music for the song or album, and opens the top result in the app.
 *
 * Android cannot verify that the app owns open.spotify.com, so the user enables the links once
 * in Settings > Apps > YouTube Music > Open by default. If Spotify is installed, its own
 * verified links win.
 */
@Suppress("unused")
val openSpotifyLinksPatch = bytecodePatch(
    name = "Open Spotify links",
    description = "Spotify song and album links open the same song or album in YouTube Music. " +
        "Turn on the links once in Settings > Apps > YouTube Music > Open by default.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    dependsOn(openSpotifyLinksManifestPatch)

    extendWith("extensions/extension.mpe")
}
