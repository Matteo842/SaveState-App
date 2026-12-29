package com.savestate.app.data.emulators

import com.savestate.app.data.ProfilesJson
import com.savestate.app.data.SafDocuments
import com.savestate.app.data.SaveSelection
import com.savestate.app.data.model.Emulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class EmulatorsTest {

    /** NetherSX2 and AetherSX2 have the same package name: two entries would list one app twice. */
    @Test
    fun aPackageIsInOneEntryOnly() {
        val packages = Emulators.all.flatMap { it.packages }
        assertEquals(packages.distinct(), packages)
        assertTrue(Emulators.all.all { entry -> entry.packages.containsAll(entry.onlyWithProvider) })
    }

    /**
     * From Android 11 an emulator that is not in the queries of the manifest looks not installed.
     * Google Play does not accept QUERY_ALL_PACKAGES for this app.
     */
    @Test
    fun theManifestListsEveryPackage() {
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        fun names(tag: String) = manifest.getElementsByTagName(tag).let { found ->
            (0 until found.length).map { found.item(it).attributes.getNamedItem("android:name").nodeValue }
        }
        val shizukuApps = setOf("moe.shizuku.privileged.api", "com.hamondev.shevery", "af.shizuku.plus.api")
        val listed = names("package")
        assertEquals(listed.distinct(), listed)
        assertEquals(Emulators.all.flatMap { it.packages }.toSet(), listed.toSet() - shizukuApps)
        assertFalse("android.permission.QUERY_ALL_PACKAGES" in names("uses-permission"))
    }

    @Test
    fun eachEntryHasAWayIn() {
        for (entry in Emulators.all) {
            assertTrue(entry.type.name, entry.folderToPick != null || entry.protectedFolders.isNotEmpty())
        }
    }

    @Test
    fun theFoldersAreOfTheInstalledVersion() {
        val ppsspp = Emulators.named("PPSSPP")!!
        assertEquals(
            listOf("/storage/emulated/0/Android/data/org.ppsspp.ppssppgold/files/PSP"),
            ppsspp.protectedFoldersOf("org.ppsspp.ppssppgold")
        )
    }

    /** Profiles are linked to the emulator by its name, so the two PS2 ones must stay apart. */
    @Test
    fun armsx2IsAnEntryOfItsOwn() {
        val armsx2 = Emulators.named("ARMSX2")!!
        assertEquals(listOf("come.nanodata.armsx2", "com.armsx2", "com.armsx2.nightly"), armsx2.packages)
        assertEquals(
            listOf("/storage/emulated/0/Android/data/come.nanodata.armsx2/files"),
            armsx2.protectedFoldersOf("come.nanodata.armsx2")
        )
        assertEquals(listOf("xyz.aethersx2.android", "xyz.aethersx2.tturnip"), Emulators.named("NetherSX2")!!.packages)
    }

    /** mGBA is not in the list any more, but a profile can still have its name. */
    @Test
    fun profilesOfRemovedEmulatorsStillWork() {
        for (name in listOf(Emulator.MGBA.displayName, Emulator.AETHERSX2.displayName, "Something else")) {
            assertNull(Emulators.named(name))
            val profiles = ProfilesJson.parse("""[{"id":"a","name":"Zelda","emulator":"$name","savePath":"content://x"}]""")
            assertEquals(name, profiles.entries.single().profile.emulator)
            val selection = SaveSelection("Zelda", name)
            assertTrue(selection.includes("Zelda.sav"))
            assertFalse(selection.includes("Zelda II.sav"))
            assertTrue(SaveSelection(null, name).includes("folder/file"))
        }
    }

    /** Profiles made by the older versions of the app have to find the same files. */
    @Test
    fun oldProfilesFindTheSameFiles() {
        fun accepts(emulator: Emulator, prefix: String, file: String) =
            assertTrue(file, SaveSelection(prefix, emulator.displayName).includes(file))
        accepts(Emulator.AZAHAR, "0004000000033500.01", "0004000000033500.01.cst")
        accepts(Emulator.DRASTIC, "Zelda", "Zelda.dsv")
        accepts(Emulator.M64PLUS_FZ, "Zelda", "Zelda.sra")
        accepts(Emulator.DUCKSTATION, "SLUS-00594", "SLUS-00594_1.sav")
        accepts(Emulator.NETHERSX2, "SLUS-20062 (5E115FB6)", "SLUS-20062 (5E115FB6).01.p2s")
        accepts(Emulator.RETROARCH, "Zelda", "Snes9x/Zelda.srm")
    }

    @Test
    fun aMissingFolderIsFoundFromThePickedOne() {
        fun path(picked: String, folder: String) = SafDocuments.pathBelow(picked, folder)
        assertEquals("SAVEDATA/ULUS10041", path("primary:PSP", "primary:PSP/SAVEDATA/ULUS10041"))
        assertEquals("PSP", path("primary:", "primary:PSP"))
        assertEquals("GC/USA", path("root", "root/GC/USA"))
        assertEquals("GC/USA", path("root/", "root/GC/USA"))
        assertEquals("states", path("/data/data/com.retroarch", "/data/data/com.retroarch/states"))
        // Another folder, the picked folder itself, ids that are not paths, and unsafe ones
        assertNull(path("primary:PSP", "primary:PSP2/SAVEDATA"))
        assertNull(path("primary:PSP", "primary:PSP"))
        assertNull(path("msd:12", "msd:345"))
        assertNull(path("primary:PSP", "primary:PSP/../DCIM"))
    }

    /** These names are also of famous games, which must never be shown as emulators. */
    @Test
    fun namesOfGamesNeedTheProvider() {
        for (game in listOf("com.miHoYo.Yuanshen", "com.garena.game.codm")) {
            val entry = Emulators.all.single { game in it.packages }
            assertTrue(game, game in entry.onlyWithProvider && entry.provider != null)
        }
    }

    /**
     * Read in queryRoots of each provider. The folder ids are often paths, the root ids are not:
     * with a path here the picker opened in the shared storage instead of in aPS3e.
     */
    @Test
    fun thePickerOpensInTheEmulator() {
        val roots = Emulators.all.mapNotNull { entry -> entry.provider?.let { entry.type to it.rootId } }.toSet()
        assertEquals(
            "/storage/emulated/0/Android/data/{package}/files/RetroArch",
            roots.single { it.first == Emulator.RETROARCH }.second
        )
        for ((emulator, root) in roots.filter { it.first != Emulator.RETROARCH }) assertEquals(emulator.name, "root", root)
    }
}
