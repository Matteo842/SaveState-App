package com.savestate.app.data.access

import com.savestate.app.data.emulators.Emulators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AccessRulesTest {

    private fun service(state: ServiceState, isRoot: Boolean = false) = ServiceStatus(state, "Shevery", isRoot)

    @Test
    fun aReadyServiceIsUsedWithoutAskingForRoot() {
        val way = AccessRules.chooseWay(service(ServiceState.READY), needsRoot = false) {
            fail("root must not be asked: it can open a dialog")
            true
        }
        assertEquals(AccessWay.SERVICE, way)
    }

    @Test
    fun withoutAServiceRootWorksAsBefore() {
        for (state in ServiceState.entries.filter { it != ServiceState.READY }) {
            assertEquals(state.name, AccessWay.ROOT, AccessRules.chooseWay(service(state), false) { true })
            assertNull(state.name, AccessRules.chooseWay(service(state), false) { false })
        }
    }

    @Test
    fun thePrivateStorageNeedsRealRoot() {
        val shell = service(ServiceState.READY)
        assertNull(AccessRules.chooseWay(shell, needsRoot = true) { false })
        assertEquals(AccessWay.ROOT, AccessRules.chooseWay(shell, needsRoot = true) { true })
        val rootService = service(ServiceState.READY, isRoot = true)
        assertEquals(AccessWay.SERVICE, AccessRules.chooseWay(rootService, needsRoot = true) { false })
        assertTrue("real root" in AccessRules.explain(shell, needsRoot = true))
    }

    @Test
    fun placesThatNeedRoot() {
        assertTrue(AccessRules.needsRoot("/data/data/org.app/files"))
        assertTrue(AccessRules.needsRoot("/data/user/0/org.app/files"))
        assertFalse(AccessRules.needsRoot("/storage/emulated/0/Android/data/org.app/files"))
        assertFalse(AccessRules.needsRoot("/storage/emulated/0/data/data/x"))
    }

    @Test
    fun theServiceTouchesOnlyPlacesForSaves() {
        assertTrue(AccessRules.isSavePlace("/storage/emulated/0/Android/data/org.app/files/a..b"))
        assertTrue(AccessRules.isSavePlace("/data/data/org.app/files"))
        for (path in listOf(
            "/system/bin/sh", "/data/local/tmp/x", "storage/emulated/0/a", "content://x/y", "",
            "/storage/emulated/0/../../../data/local/tmp/x", "/storage/emulated/0//a", "/storage/./a"
        )) assertFalse(path, AccessRules.isSavePlace(path))
    }

    @Test
    fun theFolderOfTheEmulator() {
        fun check(expected: String?, path: String) = assertEquals(path, expected, AccessRules.appFolder(path))
        val folder = "/storage/emulated/0/Android/data/org.app"
        check(folder, "$folder/files/nand/user/save")
        check(folder, folder)
        check("/storage/12AB-34CD/Android/data/org.app", "/storage/12AB-34CD/Android/data/org.app/files/a")
        check("/data/data/org.app", "/data/data/org.app/files/a")
        check("/data/user/0/org.app", "/data/user/0/org.app/files/a")
        check(null, "/storage/emulated/0/PSP/SAVEDATA/ULUS10041")
        check(null, "/storage/emulated/0/Android/data")
    }

    /** What to do is different for each state, and always names the app that is installed. */
    @Test
    fun explanationsSayWhatToDo() {
        fun text(state: ServiceState) = AccessRules.explain(service(state), needsRoot = false)
        assertTrue("restart" in text(ServiceState.NOT_RUNNING) && "Open Shevery" in text(ServiceState.NOT_RUNNING))
        assertTrue("not allowed" in text(ServiceState.NOT_ALLOWED) && "Shevery" in text(ServiceState.NOT_ALLOWED))
        assertTrue("install" in text(ServiceState.NOT_INSTALLED))
        assertTrue("too old" in text(ServiceState.TOO_OLD))
    }

    @Test
    fun everyProtectedFolderOfTheKnownEmulatorsCanBeUsed() {
        for (emulator in Emulators.all) for (name in emulator.packages) {
            for (path in emulator.protectedFoldersOf(name)) {
                assertTrue(path, AccessRules.isSavePlace(path))
                assertTrue(path, AccessRules.appFolder(path)!!.endsWith("/$name"))
            }
        }
    }

    @Test
    fun savesOnAnSdCard() {
        val card = "/storage/1234-ABCD"
        val tree = "content://com.android.externalstorage.documents/tree"
        for (address in listOf(card, "$card/Android/data/org.app/files", "$tree/1234-ABCD%3APSP/document/1234-ABCD%3APSP%2FSAVEDATA")) {
            assertEquals(address, card, AccessRules.cardOf(address))
        }
        for (address in listOf(
            "/storage/emulated/0/Android/data/org.app", "/storage/self/primary/PSP", "/data/data/org.app/files",
            "$tree/primary%3APSP", "$tree/home%3APSP", "content://org.app.provider/tree/1234-ABCD%3APSP"
        )) assertNull(address, AccessRules.cardOf(address))

        assertNull(AccessRules.onCard("/data/data/org.app/files", card))
        for (emulator in Emulators.all) for (name in emulator.packages) {
            for (path in emulator.protectedFoldersOf(name).filterNot(AccessRules::needsRoot)) {
                val onCard = AccessRules.onCard(path, card)!!
                assertEquals(path, path.removePrefix("/storage/emulated/0"), onCard.removePrefix(card))
                assertTrue(onCard, AccessRules.isSavePlace(onCard))
                assertEquals("$card/Android/data/$name", AccessRules.appFolder(onCard))
            }
        }
    }
}
