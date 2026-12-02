/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.patches.music.links

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.smtgpm.patches.music.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC
import org.w3c.dom.Document
import org.w3c.dom.Element

private const val EXTENSION_ACTIVITY = "app.smtgpm.extension.music.links.OpenMusicLinksActivity"

/** Declares the extension activity that receives the music links. */
private val openMusicLinksManifestPatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { document ->
            val application = document.getElementsByTagName("application").item(0) as Element
            application.appendChild(
                document.element(
                    "activity",
                    "android:name" to EXTENSION_ACTIVITY,
                    "android:exported" to "true",
                    // Shown in the share sheet.
                    "android:label" to "Play on YouTube Music",
                    "android:theme" to "@android:style/Theme.Translucent.NoTitleBar",
                    "android:excludeFromRecents" to "true",
                    "android:noHistory" to "true",
                    // Opens on top of the app with the link instead of bringing YouTube Music forward.
                    "android:taskAffinity" to "",
                ).apply {
                    val types = listOf("track", "album", "artist")

                    // Spotify: open.spotify.com/track/<id>, or open.spotify.com/intl-fr/album/<id>.
                    // Playlist links stay with Spotify or the browser.
                    addViewFilter(
                        document,
                        "open.spotify.com",
                        types.flatMap { listOf("/$it/", "/intl-.*/$it/.*") },
                    )
                    // Apple Music: music.apple.com/fr/song/<name>/<id>, also /album/ and /artist/.
                    addViewFilter(
                        document,
                        "music.apple.com",
                        listOf("song", "album", "artist").map { "/.*/$it/.*" },
                    )
                    // Deezer: deezer.com/track/<id>, or deezer.com/fr/album/<id>.
                    addViewFilter(
                        document,
                        "www.deezer.com",
                        types.flatMap { listOf("/$it/", "/.*/$it/.*") },
                    )
                    addViewFilter(
                        document,
                        "deezer.com",
                        types.flatMap { listOf("/$it/", "/.*/$it/.*") },
                    )
                    // Short links. They can also lead to a playlist,
                    // which the extension then hands back to the app of the service or the browser.
                    listOf("spotify.link", "spotify.app.link", "link.deezer.com").forEach { host ->
                        addViewFilter(document, host, emptyList())
                    }

                    // Links shared as text, for apps that open links in their own browser.
                    appendChild(
                        document.element("intent-filter").apply {
                            appendChild(document.element("action", "android:name" to "android.intent.action.SEND"))
                            appendChild(document.element("category", "android:name" to "android.intent.category.DEFAULT"))
                            appendChild(document.element("data", "android:mimeType" to "text/plain"))
                        },
                    )
                },
            )
        }
    }
}

private fun Document.element(tag: String, vararg attributes: Pair<String, String>): Element =
    createElement(tag).apply {
        attributes.forEach { (name, value) -> setAttribute(name, value) }
    }

/**
 * Adds a filter for https links of [host]. With no [pathPatterns], every path of the host matches.
 * A pattern without a wildcard is a path prefix.
 */
private fun Element.addViewFilter(document: Document, host: String, pathPatterns: List<String>) {
    appendChild(
        document.element("intent-filter").apply {
            appendChild(document.element("action", "android:name" to "android.intent.action.VIEW"))
            appendChild(document.element("category", "android:name" to "android.intent.category.DEFAULT"))
            appendChild(document.element("category", "android:name" to "android.intent.category.BROWSABLE"))
            appendChild(document.element("data", "android:scheme" to "https"))
            appendChild(document.element("data", "android:host" to host))
            pathPatterns.forEach { pattern ->
                val attribute = if ('*' in pattern) "android:pathPattern" else "android:pathPrefix"
                appendChild(document.element("data", attribute to pattern))
            }
        },
    )
}

/**
 * Song, album and artist links of Spotify, Apple Music and Deezer open in YouTube Music.
 * The extension activity reads the title and artist from the service, searches YouTube Music for
 * the same item, and opens the top result in the app.
 *
 * Android cannot verify that the app owns these domains, so the user turns the links on once in
 * the system "Open by default" settings of the app. If the app of a service is installed, its own
 * verified links take precedence, and the share sheet entry still works.
 */
@Suppress("unused")
val openMusicLinksPatch = bytecodePatch(
    name = "Open music links",
    description = "Opens Spotify, Apple Music and Deezer song, album and artist links in YouTube Music. " +
        "The links must be turned on in the \"Open by default\" settings of the app. " +
        "Do not use it together with the official \"Open Spotify links\" patch. " +
        "Root installation is not supported.",
    // The share menu lists the app for all shared text, including text without a link.
    default = false,
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    dependsOn(openMusicLinksManifestPatch)

    extendWith("extensions/extension.mpe")
}
