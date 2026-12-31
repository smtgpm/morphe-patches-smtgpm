/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

import app.morphe.patcher.patch.PatchException
import app.smtgpm.patches.balatro.layout.CommunityInstaller
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CommunityModTest {
    @get:Rule val temp = TemporaryFolder()

    private fun archive(
        id: String,
        requires: String = "",
        conflict: String = "",
        extra: String = "assets/1x/atlas.png",
        main: String = "main.lua",
    ) = temp.newFile().also { file ->
        val json = """{"name":"Sample", "id":"$id", "prefix":"$id", "author":["test"],
            "description":"test", "main_file":"$main", "dependencies":[$requires], "conflicts":[$conflict]}"""
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((path, text) in mapOf("mod.json" to json, "main.lua" to "error('never run')", extra to "sample")) {
                zip.putNextEntry(ZipEntry("fixture-main/$path"))
                zip.write(text.toByteArray())
            }
        }
    }

    private fun reject(reason: String, test: CommunityInstaller.() -> Unit) {
        val result = runCatching { CommunityInstaller(temp.newFolder()).test() }
        val error = result.exceptionOrNull()
        check(error is PatchException && reason in error.message.orEmpty()) { "Expected $reason, got $error" }
    }

    @Test
    fun acceptsMultipleArchivesInAnyOrder() {
        val assets = temp.newFolder()
        with(CommunityInstaller(assets)) {
            add(archive("cards", "\"lib (>=1.0)\",\"Steamodded\""), "org/cards")
            add(archive("lib"), "org/lib")
            finish(false)
        }
        check(assets.resolve("Mods/community_cards/main.lua").readText() == "error('never run')")
        check(assets.resolve("community.tsv").readLines().size == 2)
    }

    @Test
    fun rejectsInvalidArchivesAndPaths() {
        reject("unsafe ZIP") { add(archive("test", extra = "../escape"), "bad") }
        reject("unsafe ZIP") { add(archive("test", extra = "src\\escape"), "bad") }
        reject("unsupported code") { add(archive("test", extra = "lib.so"), "bad") }
        reject("review") { add(archive("test", extra = "lovely/hooks.toml"), "bad") }
        reject("entry point") { add(archive("test", main = "missing.lua"), "bad") }
        reject("reserved") { add(archive("Steamodded"), "bad") }
        reject("owner/repo") { install("https://example.com/org/mod", temp.root) }
    }

    @Test
    fun rejectsBrokenDependencies() {
        reject("needs lib") { add(archive("cards", "\"lib\""), "cards"); finish(false) }
        reject("Duplicate") { repeat(2) { add(archive("abc"), "abc") } }
        reject("conflicts") { add(archive("cards", conflict = "\"Pokermon\""), "cards"); finish(true) }
        reject("cycle") {
            add(archive("abc", "\"xyz\""), "abc")
            add(archive("xyz", "\"abc\""), "xyz")
            finish(false)
        }
    }
}
