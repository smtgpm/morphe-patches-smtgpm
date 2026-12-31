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
import app.smtgpm.patches.balatro.shared.Constants.COMPATIBILITY_BALATRO_REPACK
import com.reandroid.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.logging.Logger
import java.util.zip.ZipFile

private val repository = Regex(
    """(?:https://github\.com/)?([\w-]+/[\w.-]+)/?(?:@([a-fA-F0-9]{40}))?(?:#([a-fA-F0-9]{64}))?"""
)
private val identifier = Regex("[A-Za-z0-9_-]{1,64}")
private val allowed = setOf("lua", "json", "png", "jpg", "jpeg", "ogg", "wav", "mp3", "ttf", "otf", "txt", "md", "csv")
private const val MIB = 1024 * 1024
private fun invalid(reason: String): Nothing = throw PatchException("Community mods: $reason")

private fun headCommit(repo: String): String {
    val connection = URI("https://api.github.com/repos/$repo/commits/HEAD").toURL().openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.setRequestProperty("User-Agent", "Morphe-Balatro")
        connection.setRequestProperty("Accept", "application/vnd.github.sha")
        if (connection.responseCode != 200) invalid("$repo lookup returned HTTP ${connection.responseCode}. Try a pinned commit.")
        val sha = connection.inputStream.bufferedReader().use { it.readLine() }.orEmpty()
        if (!sha.matches(Regex("[a-f0-9]{40}"))) invalid("$repo could not resolve HEAD")
        return sha
    } catch (e: IOException) {
        invalid("$repo lookup failed: ${e.message}")
    } finally {
        connection.disconnect()
    }
}

internal data class CommunityMod(
    val id: String, val prefix: String, val name: String, val version: String,
    val requires: List<String>, val conflicts: List<String>, val pin: String,
)

/** Only modern, single-mod repositories. Do not execute mod code in the patcher. */
internal class CommunityInstaller(private val assets: File) {
    private var remaining = 256L * MIB
    private val mods = mutableListOf<CommunityMod>()

    fun install(input: String, cache: File) {
        val sources = input.trim().split(Regex("[,;\\s]+")).filter { it.isNotBlank() }.distinct()
        if (sources.isEmpty()) invalid("Enter at least one GitHub owner/repo.")
        for (spec in sources) {
            val (repo, ref, digest) = repository.matchEntire(spec)?.destructured
                ?: invalid("Expected owner/repo or owner/repo@commit#sha256, got $spec")
            if (repo.substringAfter('/').startsWith('.') || (ref.isEmpty() && digest.isNotEmpty())) {
                invalid("Invalid repository or pin: $spec")
            }
            val commit = ref.lowercase().ifEmpty { headCommit(repo) }
            val source = ModSource("Community-" + repo.substringAfter('/'), repo, commit, digest.lowercase(), 64 * MIB)
            source.archive(cache) { file, hash ->
                add(file, "$repo@$commit#$hash")
            }
        }
    }

    internal fun add(file: File, pin: String) {
        val root = assets.resolve("Mods/staging_" + mods.size)
        val metadata = mutableListOf<JSONObject>()
        val paths = mutableSetOf<String>()
        val repo = pin.substringBefore('@')
        ZipFile(file).use { zip ->
            if (zip.size() > 4096) invalid("$repo exceeds 4096 entries")
            for (entry in zip.entries()) {
                if (entry.isDirectory) continue
                val parts = entry.name.split('/')
                if (parts.size < 2 || parts.any { it.isBlank() || it == "." || it == ".." ||
                        it.any { c -> c < ' ' || c == '\\' || c == ':' } }) invalid("$repo unsafe ZIP path")
                val path = parts.drop(1).joinToString("/")
                val key = path.lowercase()
                if (!paths.add(key)) invalid("$repo duplicate path: $path")
                if (key == "lovely.toml" || key.startsWith("lovely/") || "/lovely/" in key) {
                    invalid("$repo requires a separate review for $path")
                }
                val ext = key.substringAfterLast('.', "")
                if (ext in setOf("so", "dll", "dylib", "exe", "dex", "jar", "apk", "luac", "fs", "vs", "glsl")) {
                    invalid("$repo contains unsupported code: $path")
                }
                if (parts[1].startsWith('.') || ext !in allowed && !key.startsWith("license")) continue
                val limit = if (ext == "json") MIB else 32 * MIB
                if (entry.size !in 0L..minOf(limit.toLong(), remaining)) invalid("$repo exceeds extraction limits")
                val target = root.resolve(path)
                target.parentFile.mkdirs()
                zip.getInputStream(entry).use { input ->
                    target.outputStream().use { out ->
                        val buffer = ByteArray(16384)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (total == 0L && ext == "lua" && buffer[0] == 0x1b.toByte()) {
                                invalid("$repo precompiled Lua is unsupported: $path")
                            }
                            total += count
                            if (total > entry.size) invalid("$repo invalid ZIP size")
                            out.write(buffer, 0, count)
                        }
                        remaining -= total
                    }
                }
                if (ext == "lua" && parts.size <= 3) {
                    val header = target.bufferedReader().use { it.readLine() }
                    if (header?.contains("STEAMODDED HEADER") == true) invalid("$repo uses legacy headers")
                }
                if (ext == "json" && parts.size in 2..3 && parts[1] !in setOf("assets", "localization")) {
                    val json = try { JSONObject(target.readText().removePrefix("\uFEFF")) }
                    catch (_: Exception) { invalid("$repo invalid JSON in $path") }
                    if (json.has("main_file")) {
                        if (parts.size != 2) invalid("$repo contains a nested mod in $path")
                        metadata += json
                    } else if (key == "manifest.json" && !target.delete()) {
                        invalid("Cannot remove Thunderstore metadata")
                    }
                }
            }
        }
        val json = metadata.singleOrNull() ?: invalid("$repo needs exactly one root Steamodded JSON with main_file")
        fun field(key: String) = (json.opt(key) as? String)?.takeIf { it.isNotBlank() }
            ?: invalid("$repo missing $key")
        fun ids(key: String): List<String> {
            if (!json.has(key)) return emptyList()
            val list = json.optJSONArray(key) ?: invalid("$repo invalid $key")
            return (0 until list.length()).map {
                val value = list.getString(it).substringBefore('(').trim()
                if (!identifier.matches(value) || '|' in list.getString(it)) invalid("$repo unsupported $key: " + list.getString(it))
                value
            }
        }
        val id = field("id")
        val prefix = field("prefix")
        val main = field("main_file")
        field("description")
        if (json.optJSONArray("author") == null || !identifier.matches(id) || !identifier.matches(prefix) ||
            !main.endsWith(".lua") || main.split('/').any { it.isBlank() || it.startsWith('.') || '\\' in it } ||
            !root.resolve(main).isFile) invalid("$repo invalid metadata or missing Lua entry point")
        if (id.lowercase() in setOf("steamodded", "lovely", "pokermon", "balatro") ||
            mods.any { it.id.equals(id, true) || it.prefix.equals(prefix, true) }) invalid("Duplicate or reserved ID/prefix: $id/$prefix")
        if (!root.renameTo(assets.resolve("Mods/community_$id"))) invalid("Cannot install $id")
        mods += CommunityMod(id, prefix, field("name"), json.optString("version", "0.0.0"),
            ids("dependencies"), ids("conflicts"), pin)
    }

    fun finish(pokemon: Boolean) {
        val available = mutableSetOf("Steamodded", "Lovely", "Balatro")
        if (pokemon) available += "Pokermon"
        val installed = available + mods.map { it.id }
        for (mod in mods) {
            val missing = mod.requires - installed
            if (missing.isNotEmpty()) invalid("${mod.id} needs ${missing.joinToString()}. Add their repositories.")
            if (pokemon && mod.prefix.equals("poke", true)) invalid("Reserved Pokermon prefix: poke")
            val conflicts = mod.conflicts.filter { it in installed }
            if (conflicts.isNotEmpty()) invalid("${mod.id} conflicts with ${conflicts.joinToString()}")
        }
        val pending = mods.toMutableList()
        while (pending.isNotEmpty()) {
            val next = pending.firstOrNull { available.containsAll(it.requires) } ?: invalid("Dependency cycle: ${pending.map { it.id }}")
            available += next.id
            pending.remove(next)
        }
        val report = mods.map { mod ->
            listOf("community_${mod.id}", mod.id, mod.name, mod.version, mod.pin, mod.requires.joinToString(","))
                .joinToString("\t") { it.replace(Regex("[\\p{Cntrl}]"), " ") }
        }.joinToString("\n")
        assets.resolve("community.tsv").writeText(report)
        Logger.getLogger("BalatroPatches").info("Packaged Steamodded mods:\n$report")
    }
}

@Suppress("unused")
val communityPatch = rawResourcePatch(
    name = "Steamodded Mod Loader",
    description = "Package trusted Lua mods from GitHub. Mods run with game access. Requires the offline sandbox.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_BALATRO_REPACK)
    dependsOn(steamRuntime)
    val repositories by stringOption(
        key = "repositories", default = "", title = "GitHub repositories",
        description = "Comma-separated owner/repo or owner/repo@40-digit-commit#sha256. Only use trusted mods.",
        required = true,
    )
    execute {
        val assets = get("assets/main.lua").parentFile
        // Validate against the final set of selected patches, regardless of execution order.
        assets.resolve("community.request").writeText(repositories.orEmpty())
    }
}

internal fun installCommunityMenu(assets: File, pokemon: Boolean) {
    fun resource(name: String) = CommunityInstaller::class.java.getResourceAsStream("/balatro/$name")!!
        .bufferedReader().use { it.readText() }
    val main = assets.resolve("main.lua")
    val profile = assets.resolve("morphe-poke")
    val menu = resource("community_menu.lua")
    val boot = resource("community.lua")
    fun File.edit(old: String, replacement: String) {
        val content = readText()
        if (content.split(old).size != 2) invalid("Expected one $old in $name")
        writeText(content.replace(old, replacement))
    }
    // Community state must be initialized before the Pokermon boot dispatcher.
    main.writeText("MORPHE_HAS_POKERMON = $pokemon\n$boot\n" + main.readText())
    if (!pokemon) main.edit("local request, loading = 'morphe-pokermon.enabled'", "local request, loading = 'morphe-steam.enabled'")
    for (script in listOf(main, profile.resolve("main.lua"))) {
        script.edit("if pokermon then\n    mods[#mods + 1]", "if MORPHE_HAS_POKERMON and pokermon then\n    mods[#mods + 1]")
        script.edit("local categories = {", "$menu\nlocal categories = {")
        script.edit("local nodes = {{n = G.UIT.R, config = {align = 'cm', padding = 0.04}, nodes = filters}}",
            "filters[#filters + 1] = community_button()\n    local nodes = {{n = G.UIT.R, config = {align = 'cm', padding = 0.04}, nodes = filters}}")
    }
    profile.resolve("main.lua").edit("package.loaded['SMODS.nativefs'] = nfs",
        "MORPHE_COMMUNITY.filter(nfs)\npackage.loaded['SMODS.nativefs'] = nfs")
    for (script in listOf("main.lua", "engine/load_manager.lua", "engine/save_manager.lua")) {
        profile.resolve(script).edit("fs.createDirectory('morphe-poke-profiles')",
            "local root = assert(fs.read('morphe-community.active'))\nfs.createDirectory(root)")
        profile.resolve(script).edit("'morphe-poke-profiles/' .. path", "root .. '/' .. path")
    }
}
