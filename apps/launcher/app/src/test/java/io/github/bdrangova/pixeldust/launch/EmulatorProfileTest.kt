package io.github.bdrangova.pixeldust.launch

import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class EmulatorProfileTest {
    private val sample = EmulatorProfile("Example", "dev.example", "dev.example.Player",
        mapOf("PSP" to listOf("iso", "cso")))
    private val bundled get() = File("src/main/assets/emulators").listFiles()!!
        .filter { it.extension == "json" }.map { file ->
            EmulatorProfile.parse(file.readBytes()).also { assertEquals(file.nameWithoutExtension, it.packageName) }
        }

    @Test fun bundledProfilesAreValidAndUnique() {
        val profiles = bundled
        assertEquals(profiles.size, profiles.distinctBy { it.packageName }.size)
        assertTrue(profiles.map { it.name }.containsAll(listOf("PPSSPP", "PPSSPP Gold", "Dolphin",
            "AetherSX2", "DuckStation", "melonDS", "RetroArch", "RetroArch 32", "RetroArch 64")))
    }

    @Test fun suggestionsRespectTheSelectedSystemAsWellAsTheExtension() {
        val profiles = bundled
        fun names(system: String, extension: String) = availableFor(profiles, system, extension).map { it.name }
        assertTrue("Dolphin" in names("Wii", "ISO"))
        assertFalse("Dolphin" in names("PSP", "iso"))
        assertFalse("PPSSPP" in names("PSP", "nds"))
        assertTrue("melonDS" in names("Nintendo DS", "nds"))
        assertTrue("DuckStation" in names("PlayStation", "chd"))
        assertTrue("AetherSX2" in names("PlayStation 2", "chd"))
        assertTrue(names("PSP", "cso").indexOf("RetroArch") > names("PSP", "cso").indexOf("PPSSPP"))
        assertTrue(names("Unknown", "iso").isEmpty())
    }

    @Test fun builtInActivitiesReceiveTheirExpectedLaunchMethods() {
        val byPackage = bundled.associateBy { it.packageName }
        fun check(pkg: String, activity: String, route: Route) {
            val profile = byPackage.getValue(pkg)
            assertEquals(activity, profile.activity)
            assertEquals(route, profile.route)
        }
        check("org.dolphinemu.dolphinemu", "org.dolphinemu.dolphinemu.ui.main.MainActivity",
            Route(Method.MainUriExtra, "AutoStartFile"))
        check("me.magnum.melonds", "me.magnum.melonds.ui.emulator.EmulatorActivity", Route())
        for (edition in listOf("org.ppsspp.ppsspp", "org.ppsspp.ppssppgold")) {
            check(edition, "org.ppsspp.ppsspp.PpssppActivity", Route())
        }
        for (edition in listOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32")) {
            check(edition, "com.retroarch.browser.retroactivity.RetroActivityFuture", Route(Method.RetroArch))
        }
    }

    @Test fun namedArgumentMethodsRequireOneSimpleKey() {
        for (method in listOf(Method.MainUriExtra, Method.UriExtra, Method.PathExtra)) {
            val profile = sample.copy(route = Route(method, "bootPath"))
            assertEquals(profile, EmulatorProfile.parse(Json.encodeToString(profile).encodeToByteArray()))
            for (bad in listOf(null, "", "android.intent.extra.STREAM", "k".repeat(65), "a\nb")) {
                assertThrows(IllegalArgumentException::class.java) { sample.copy(route = Route(method, bad)) }
            }
        }
        for (method in listOf(Method.View, Method.RetroArch)) {
            assertThrows(IllegalArgumentException::class.java) { sample.copy(route = Route(method, "key")) }
        }
    }

    @Test fun untrustedDocumentsAreValidatedDuringDecode() {
        val valid = Json.encodeToString(sample)
        for (bad in listOf(
            valid.replace("Example", "   "),
            valid.replace("Example", "A\u202EB"),
            valid.replace("dev.example.Player", ".Short"),
            valid.replace("dev.example", "not a package"),
            valid.replace("PSP", "Other"),
            valid.replace("iso", ".iso"),
            valid.replace("iso", "cso"),
            valid.replace("iso", "sh"),
            valid.replaceFirst("{", """{"command":"run","""),
            valid.replaceFirst("{", """{"route":{"method":"Custom"},"""),
            valid.replaceFirst("{", """{"route":{"method":"UriExtra"},"""),
            valid + " ".repeat(EmulatorProfile.MAX_BYTES),
        )) {
            assertThrows(IllegalArgumentException::class.java) { EmulatorProfile.parse(bad.encodeToByteArray()) }
        }
        assertThrows(java.nio.charset.CharacterCodingException::class.java) {
            EmulatorProfile.parse(byteArrayOf(0xFF.toByte()))
        }
    }

    @Test fun changedRoutesAndWrongCoresCannotReceiveASavedLaunch() {
        val retro = sample.copy(route = Route(Method.RetroArch))
        val runner = Runner("id", "Retro", route = retro.route, core = "ppsspp")
        assertTrue(retro.accepts(runner, "PSP", "cso"))
        for (bad in listOf(null, "mgba", "../other")) {
            assertFalse(retro.accepts(runner.copy(core = bad), "PSP", "cso"))
        }
        assertFalse(retro.accepts(runner, "PSP", "gba"))
        assertFalse(sample.accepts(runner, "PSP", "cso"))
        assertFalse(sample.accepts(runner.copy(route = sample.route), "PSP", "cso"))
        assertFalse(sample.accepts(runner.copy(route = null, core = null), "PSP", "iso"))
        assertThrows(IllegalArgumentException::class.java) {
            retro.copy(games = mapOf("Disc" to listOf("iso")))
        }
    }

    @Test fun sameActivityOffersBothExplicitRoutesWithoutChangingTheSavedChoice() {
        val generic = Runner("dev.app/dev.app.Player@publisher", "Player", "application/octet-stream")
        val profile = generic.copy(route = Route(Method.MainUriExtra, "bootPath"))
        val choices = Choices(copies = mapOf("game" to profile))
        val selected = mutableListOf<Runner>()
        val options = emulatorOptions(listOf(profile), listOf(generic)) { selected.add(it) }
        assertEquals(listOf("Suggested", "Android file handler"), options.map { it.value })
        options.forEach { it.run() }
        assertEquals(listOf(profile, generic), selected)
        assertEquals(profile, choices.resolve("game", "PSP"))
        assertEquals(generic, choices.resolve("game", "PSP", selected.last()))
    }

    @Test fun identicalHandlerLabelsIdentifyTheirDistinctActivitiesWithoutShowingSignatures() {
        val handlers = listOf("One", "Two").map { Runner("dev.app/dev.app.$it@publisher", "Player") }
        val options = emulatorOptions(emptyList(), handlers) {}
        assertEquals(listOf("Player · dev.app/dev.app.One", "Player · dev.app/dev.app.Two"),
            options.map { it.label })
    }

    @Test fun existingM2HandlersRemainGeneric() {
        val choices = Json.decodeFromString<Choices>(
            """{"systems":{"PSP":{"id":"pkg/activity@signer","label":"Original","companion":true}}}""")
        assertEquals(Runner("pkg/activity@signer", "Original", companion = true),
            choices.resolve("game", "PSP", extension = "iso"))
        assertTrue(choices.custom.isEmpty())
    }

    @Test fun defaultsOnlyCoverApprovedExtensionsAndSurviveRestart() {
        val runner = Runner("id", sample.name, route = sample.route, extensions = sample.games["PSP"])
        val specific = Runner("different", "Other")
        val saved = Choices(mapOf("copy" to specific), mapOf("PSP" to runner), listOf(sample))
        val restored = Json.decodeFromString<Choices>(Json.encodeToString(saved))
        assertEquals(saved, restored)
        assertEquals(runner, restored.resolve("file", "PSP", extension = "ISO"))
        assertNull(restored.resolve("file", "PSP", extension = "pbp"))
        assertEquals(specific, restored.resolve("copy", "PSP", extension = "pbp"))
    }

    @Test fun pathMethodsRequireAnUnambiguousStorageDocument() {
        val root = "/storage/emulated/0"
        assertEquals("$root/A B/Moon.gba", sharedPath("primary:A B/Moon.gba", root))
        assertEquals("/storage/0A1B-2345/Game.iso", sharedPath("0A1B-2345:Game.iso", root))
        for (unsafe in listOf("primary:", "primary:/file", "primary:../file", "primary:dir/./file",
            "primary:a//b", "primary:a\u0000", "0123-4567:dir/../b", "downloads:23", "file")) {
            assertNull(sharedPath(unsafe, root))
        }
    }
}
