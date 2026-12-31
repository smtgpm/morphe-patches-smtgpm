/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.patches.balatro.layout

import app.morphe.patcher.patch.PatchException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.logging.Logger
import java.util.zip.ZipFile

private val logger = Logger.getLogger("BalatroPatches")

internal val steamoddedSource = ModSource(
    "Steamodded", "Steamodded/smods", "980e5264ca22200bc219856d082e51656c1230be",
    "f9271d7647588ac5adee1ac79aca4904008773c088bfd77fd75a36b44b77b9d0", 2 * 1024 * 1024,
)

internal val pokermonSource = ModSource(
    "Pokermon", "InertSteak/Pokermon", "f3529af49abedfae2dfc64b674508d47e5699113",
    "a2d7cb864bfe026f52ff136e21a5c51dd10acd5f11fcdba78b8bfe233d12ef1c", 64 * 1024 * 1024,
)

internal class ModSource(
    private val name: String,
    private val repository: String,
    private val commit: String,
    private val sha256: String,
    private val maxBytes: Int,
) {
    private val url = URI("https://codeload.github.com/$repository/zip/$commit").toURL()

    private fun digest(file: File): String {
        if (!file.isFile || file.length() !in 1L..maxBytes.toLong()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun download(file: File) {
        logger.info("Downloading $name at $commit")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "Morphe-Balatro")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("GitHub returned HTTP ${connection.responseCode}")
            }
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > maxBytes) throw IOException("Download exceeds size limit")
                        output.write(buffer, 0, count)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    fun install(cache: File, mods: File) = archive(cache) { file, _ -> extract(file, mods.resolve(name)) }

    fun <T> archive(cache: File, consume: (File, String) -> T): T {
        val file = cache.resolve("$commit.zip")
        try {
            if (sha256.isEmpty() || digest(file) != sha256) {
                val temp = File.createTempFile(name, ".part", cache)
                try {
                    download(temp)
                    val actual = digest(temp)
                    if (actual.isEmpty()) throw PatchException("Empty download for $name")
                    if (sha256.isEmpty()) return consume(temp, actual)
                    if (actual != sha256) throw PatchException("$name download failed SHA-256 verification")
                    if (!temp.renameTo(file) && digest(file) != sha256) throw IOException("Cannot update the cache")
                } finally {
                    temp.delete()
                }
            } else {
                logger.info("Using verified $name cache")
            }
            return consume(file, sha256)
        } catch (e: IOException) {
            throw PatchException("Could not install $name from GitHub. Check network and storage, then retry. ${e.message}")
        }
    }

    private fun extract(file: File, directory: File) {
        val root = "${repository.substringAfter('/')}-$commit/"
        ZipFile(file).use { zip ->
            for (entry in zip.entries()) {
                if (entry.isDirectory) continue
                val path = entry.name.removePrefix(root)
                if (path == entry.name || path.split('/').any { it.isEmpty() || it == "." || it == ".." || '\\' in it }) {
                    throw PatchException("Invalid $name archive path")
                }
                // Thunderstore metadata interferes with Steamodded's mod discovery.
                if (name == "Pokermon" && path == "manifest.json") continue
                val target = directory.resolve(path)
                target.parentFile.mkdirs()
                zip.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
            }
        }
    }
}
