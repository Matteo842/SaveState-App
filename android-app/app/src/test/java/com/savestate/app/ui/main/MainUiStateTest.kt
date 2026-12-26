package com.savestate.app.ui.main

import com.savestate.app.controller.GamepadAction
import com.savestate.app.data.BackupInfo
import com.savestate.app.data.SaveJobs
import com.savestate.app.data.model.GameProfile
import com.savestate.app.ui.dialogs.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class MainUiStateTest {

    private fun profile(id: String, favorite: Boolean = false) =
        GameProfile(id, id, "PPSSPP", "/$id", isFavorite = favorite)

    private val list = MainUiState(profiles = List(8) { profile("p$it") })

    private fun ended(kind: SaveJobs.Kind, success: Boolean) =
        SaveJobs.State(result = SaveJobs.Result(kind, "p0", SaveJobs.Outcome(success, "")))

    @Test
    fun `the list is on top only when nothing is open`() {
        assertTrue(list.isListOnTop)
        val open = listOf(
            list.copy(openScreen = Screen.SETTINGS),
            list.copy(openScreen = Screen.CONTROLLER_SETTINGS),
            list.copy(openScreen = Screen.EDIT_PROFILE, editingProfileId = "p1"),
            list.copy(dialog = MainDialog.SelectEmulator()),
            list.copy(dialog = MainDialog.Restore(profile("p1"), emptyList())),
            list.copy(dialog = MainDialog.ManageBackups(profile("p1"), emptyList())),
            list.copy(dialog = MainDialog.DeleteProfile(profile("p1"))),
            list.copy(problem = Problem("", "")),
            list.copy(notice = ""),
            list.copy(storageProblem = ""),
            list.copy(jobs = ended(SaveJobs.Kind.BACKUP, success = false)),
            list.copy(jobs = ended(SaveJobs.Kind.RESTORE, success = false))
        )
        open.forEach { assertFalse("$it", it.isListOnTop) }
    }

    @Test
    fun `a running or finished backup leaves the list usable`() {
        assertTrue(list.copy(jobs = SaveJobs.State(running = SaveJobs.Kind.BACKUP)).isListOnTop)
        assertTrue(list.copy(jobs = ended(SaveJobs.Kind.BACKUP, success = true)).isListOnTop)
    }

    @Test
    fun `a failure stays also when the user opens something else`() {
        val failed = list.copy(jobs = ended(SaveJobs.Kind.BACKUP, success = false))
        assertNotNull(failed.copy(openScreen = Screen.SETTINGS).failedJob)
    }

    @Test
    fun `the open list of backups gets the ones made by an interrupted restore`() {
        val old = BackupInfo("old.zip", "/old.zip", Date(1), 1)
        val rescued = BackupInfo("rescued.zip", "/rescued.zip", Date(2), 1)
        val restore = list.copy(dialog = MainDialog.Restore(profile("p1"), listOf(old)))
        val manage = list.copy(dialog = MainDialog.ManageBackups(profile("p1"), listOf(old)))

        val now = listOf(rescued, old)
        assertEquals(MainDialog.Restore(profile("p1"), now), restore.withBackups("p1", now).dialog)
        assertEquals(MainDialog.ManageBackups(profile("p1"), now), manage.withBackups("p1", now).dialog)
        assertEquals(restore, restore.withBackups("p2", now))
        assertNull(list.withBackups("p1", now).dialog)
    }

    @Test
    fun `without the profile to edit the main screen is shown`() {
        // After a stop of the process the profiles are read later, or not at all
        val state = MainUiState(openScreen = Screen.EDIT_PROFILE, editingProfileId = "p1")
        assertEquals(Screen.MAIN, state.screen)
        assertTrue(state.isListOnTop)
        assertEquals(Screen.EDIT_PROFILE, state.copy(profiles = list.profiles).screen)
    }

    @Test
    fun `the gamepad moves in the order of the screen`() {
        val state = MainUiState(profiles = listOf(profile("a"), profile("b", favorite = true), profile("c")))
        assertEquals("b", state.profileAfter(GamepadAction.NAV_DOWN))
        assertEquals("a", state.copy(selectedProfileId = "b").profileAfter(GamepadAction.NAV_DOWN))
        assertEquals("b", state.copy(selectedProfileId = "c").profileAfter(GamepadAction.NAV_DOWN))
        assertEquals("c", state.copy(selectedProfileId = "b").profileAfter(GamepadAction.NAV_UP))
    }

    @Test
    fun `a page is five profiles and stops at the ends`() {
        fun after(id: String?, action: GamepadAction) = list.copy(selectedProfileId = id).profileAfter(action)
        assertEquals("p0", after(null, GamepadAction.PAGE_DOWN))
        assertEquals("p5", after("p0", GamepadAction.PAGE_DOWN))
        assertEquals("p7", after("p5", GamepadAction.PAGE_DOWN))
        assertEquals("p0", after("p7", GamepadAction.PAGE_DOWN))
        assertEquals("p0", after("p3", GamepadAction.PAGE_UP))
        assertEquals("p7", after("p0", GamepadAction.PAGE_UP))
    }

    @Test
    fun `an empty list has nothing to select`() {
        for (action in GamepadAction.entries) assertNull(MainUiState().profileAfter(action))
    }
}
