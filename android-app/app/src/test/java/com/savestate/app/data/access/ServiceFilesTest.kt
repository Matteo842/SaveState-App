package com.savestate.app.data.access

import android.os.DeadObjectException
import com.savestate.app.data.BackupArchive
import com.savestate.app.data.BackupProblem
import com.savestate.app.data.ExtractedFile
import com.savestate.app.data.RestoreInterrupted
import com.savestate.app.data.SaveFile
import com.savestate.app.data.SaveRestorer
import com.savestate.app.data.emulators.PpssppScanner
import com.savestate.app.data.emulators.ProtectedScanFolder
import com.savestate.app.data.fingerprintOf
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlin.random.Random

private const val SAVES = "/storage/emulated/0/Android/data/org.app/files/save"

/** The service in memory. It can be told to stop, like when the user closes Shevery. */
private class FakeService(vararg files: Pair<String, ByteArray>) : ISaveFileService {
    val files = LinkedHashMap<String, ByteArray>().apply { files.forEach { (path, bytes) -> put("$SAVES/$path", bytes) } }

    /** Answers left before the service stops, -1 for no limit. */
    var answersLeft = -1
    var notWritable: String? = null
    var calls = 0

    private fun answer() {
        calls++
        if (answersLeft == 0) throw DeadObjectException()
        if (answersLeft > 0) answersLeft--
    }

    override fun asBinder() = null
    override fun destroy() {}

    override fun list(folder: String, after: String): ByteArray {
        answer()
        val below = files.keys.filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") }
        // Small pages, to go through more than one.
        return FolderPage.encode(below.map { it.substringBefore('/') }.toSet(), after, maxBytes = 40) { name ->
            FolderEntry(name, below.any { it.startsWith("$name/") }, files["$folder/$name"]?.size?.toLong() ?: 0)
        }
    }

    override fun isFolder(path: String): Boolean {
        answer()
        return files.keys.any { it.startsWith("$path/") }
    }

    override fun lastModified(path: String) = 0L

    override fun read(path: String, offset: Long, count: Int): ByteArray {
        answer()
        val content = files[path] ?: throw IllegalStateException("cannot read \"$path\": it does not exist")
        return content.copyOfRange(minOf(offset.toInt(), content.size), minOf(offset.toInt() + count, content.size))
    }

    override fun firstNotWritable(paths: Array<String>): String? {
        answer()
        return paths.firstOrNull { it == notWritable }
    }

    override fun beginWrite(path: String) {
        answer()
        files[path] = ByteArray(0)
    }

    override fun write(path: String, offset: Long, content: ByteArray) {
        answer()
        assertEquals(files.getValue(path).size.toLong(), offset)
        files[path] = files.getValue(path) + content
    }

    override fun deleteFile(path: String) {
        answer()
        files.remove(path)
    }
}

class ServiceFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val safetyDir by lazy { File(temp.root, "safety") }

    private fun filesOf(service: FakeService) = ServiceFiles({ "Shevery" }) { service }
    private fun folderOf(service: FakeService) = PrivilegedSaveFolder(filesOf(service), SAVES, temp.root)

    private fun extracted(vararg files: Pair<String, ByteArray>) = files.map { (path, bytes) ->
        val file = temp.newFile().apply { writeBytes(bytes) }
        ExtractedFile(path, file, fingerprintOf(file.inputStream()))
    }

    private fun restore(service: FakeService, vararg files: Pair<String, ByteArray>) = SaveRestorer.replaceFiles(
        folderOf(service), extracted(*files),
        service.files.keys.map { it.removePrefix("$SAVES/") }, safetyDir, "{}"
    )

    // ── Normal work ─────────────────────────────────────────────────────

    @Test
    fun listsManyFilesAndSubfolders() {
        val names = (1..60).map { "file $it.sav" } + listOf("0/file0", "0/deep/ünï.bin")
        val service = FakeService(*names.map { it to ByteArray(3) }.toTypedArray())
        val files = filesOf(service)
        assertEquals(names.map { SaveFile(it, 3) }.toSet(), files.listFilesWithSize(SAVES, true).toSet())
        assertEquals(names.size, files.listFilesWithSize(SAVES, true).size)
        assertEquals(60, files.listFilesWithSize(SAVES, false).size)
        assertEquals(listOf("0"), files.listDirectories(SAVES))
        assertEquals(60, files.countFiles(SAVES))
        assertEquals(emptyList<SaveFile>(), files.listFilesWithSize("$SAVES/missing", true))
    }

    @Test
    fun bigFilesTravelInPieces() {
        val content = Random(1).nextBytes(SaveFileService.MAX_PIECE * 2 + 17)
        val service = FakeService("a" to content, "empty" to ByteArray(0), "exact" to content.copyOf(SaveFileService.MAX_PIECE))
        val folder = folderOf(service)
        assertArrayEquals(content, folder.open("a").use { it.readBytes() })
        assertEquals(0, folder.open("empty").use { it.readBytes() }.size)
        assertEquals(SaveFileService.MAX_PIECE, folder.open("exact").use { it.readBytes() }.size)
        // One byte at a time, with values over 127.
        assertEquals(content[0].toInt() and 0xFF, folder.open("a").use { it.read() })

        folder.write("new/b", temp.newFile().apply { writeBytes(content) })
        assertArrayEquals(content, service.files["$SAVES/new/b"])
    }

    @Test
    fun restoreThroughTheService() {
        val service = FakeService("a" to "old".toByteArray(), "z" to "other".toByteArray())
        restore(service, "a" to "new".toByteArray(), "sub/b" to "file".toByteArray())
        assertEquals(
            mapOf("$SAVES/a" to "new", "$SAVES/z" to "other", "$SAVES/sub/b" to "file"),
            service.files.mapValues { String(it.value) }
        )
        assertFalse(safetyDir.exists())
    }

    // ── The service stops ───────────────────────────────────────────────

    @Test
    fun aBackupIsNeverCompleteWhenTheServiceStops() {
        val content = Random(1).nextBytes(SaveFileService.MAX_PIECE * 2)
        fun service() = FakeService("a" to content, "b" to content)
        fun backUp(service: FakeService) {
            val folder = folderOf(service)
            BackupArchive.write(temp.newFile(), "{}", folder, folder.listFiles(true), "", 0)
        }
        val steps = service().also { backUp(it) }.calls
        for (step in 0 until steps) {
            val problem = assertThrows("step $step", BackupProblem::class.java) {
                backUp(service().apply { answersLeft = step })
            }
            assertTrue(problem.message, "connection to Shevery was lost" in problem.message!!)
        }
    }

    /** Whatever the moment, the old save is still there: in its place or in the safety copy. */
    @Test
    fun aRestoreNeverLosesTheOldSaveWhenTheServiceStops() {
        fun service() = FakeService("a" to "old a".toByteArray(), "b" to "old b".toByteArray())
        val new = arrayOf("a" to "new a".toByteArray(), "b" to "new b".toByteArray(), "c" to "new c".toByteArray())
        val steps = service().also { restore(it, *new) }.calls
        var beforeAnyChange = 0
        var interrupted = 0
        for (step in 0 until steps) {
            val service = service().apply { answersLeft = step }
            val before = service.files.mapValues { String(it.value) }
            val problem = assertThrows("step $step", Exception::class.java) { restore(service, *new) }
            assertTrue(problem.message, "connection to Shevery was lost" in problem.message!!)
            if (problem is RestoreInterrupted) {
                interrupted++
                assertFalse(problem.savesPutBack)
                assertEquals("old a", File(safetyDir, "files/a").readText())
                assertEquals("old b", File(safetyDir, "files/b").readText())
                safetyDir.deleteRecursively()
            } else {
                beforeAnyChange++
                assertEquals(before, service.files.mapValues { String(it.value) })
                assertFalse(safetyDir.exists())
            }
        }
        assertTrue(beforeAnyChange > 0 && interrupted > 0)
    }

    @Test
    fun aServiceStartedAgainPutsTheOldSavesBack() {
        val stopped = FakeService("a" to "old a".toByteArray()).apply { answersLeft = 4 }
        val again = FakeService()
        again.files.putAll(stopped.files)
        val files = ServiceFiles({ "Shevery" }) { if (stopped.answersLeft == 0 && stopped.calls > 4) again else stopped }
        val problem = assertThrows(RestoreInterrupted::class.java) {
            SaveRestorer.replaceFiles(
                PrivilegedSaveFolder(files, SAVES, temp.root), extracted("a" to "new a".toByteArray()),
                listOf("a"), safetyDir, "{}"
            )
        }
        assertTrue(problem.savesPutBack)
        assertEquals("old a", String(again.files.getValue("$SAVES/a")))
    }

    // ── Refused work ────────────────────────────────────────────────────

    @Test
    fun aFolderThatRefusesNewFilesIsNoticedBeforeAnyChange() {
        val service = FakeService("a" to "old".toByteArray()).apply { notWritable = "$SAVES/b" }
        val problem = assertThrows(BackupProblem::class.java) {
            restore(service, "a" to "new".toByteArray(), "b" to "new".toByteArray())
        }
        assertTrue(problem.message, "were not changed" in problem.message!! && "\"b\"" in problem.message!!)
        assertEquals("old", String(service.files.getValue("$SAVES/a")))
        assertFalse(safetyDir.exists())
    }

    /** Peanuts Native makes its files so that the others can only read them: saving once in the game does not help. */
    @Test
    fun aFileThatCanOnlyBeReadIsExplained() {
        val service = FakeService("a" to "old".toByteArray()).apply { notWritable = "$SAVES/a" }
        val problem = assertThrows(BackupProblem::class.java) { restore(service, "a" to "new".toByteArray()) }
        assertTrue(problem.message, "only read it" in problem.message!! && "were not changed" in problem.message!!)
        assertEquals("old", String(service.files.getValue("$SAVES/a")))
        assertFalse(safetyDir.exists())
    }

    @Test
    fun problemsKeepTheirReason() {
        val missing = assertThrows(IOException::class.java) { folderOf(FakeService()).open("a") }
        assertTrue("does not exist" in missing.message!!)

        val refused = ServiceFiles({ "Shevery" }) { throw BackupProblem("Shevery is installed but not running.") }
        val problem = assertThrows(BackupProblem::class.java) { refused.directoryExists(SAVES) }
        assertEquals("Shevery is installed but not running.", problem.message)
    }

    // ── PPSSPP ──────────────────────────────────────────────────────────

    @Test
    fun ppssppListsEverySaveFolder() {
        val service = FakeService(
            "UCUS98653DATA00/SECURE" to ByteArray(1), "UCUS98653DATA00/PARAM.SFO" to ByteArray(1),
            "UCUS98653PROFILE00/SECURE" to ByteArray(1), "ULUS10041/DATA.BIN" to ByteArray(1),
            "notes/a.txt" to ByteArray(1)
        )
        val games = PpssppScanner.scan(ProtectedScanFolder(filesOf(service), SAVES, temp.root))
        assertEquals(
            mapOf(
                "UCUS98653 (DATA00)" to "$SAVES/UCUS98653DATA00",
                "UCUS98653 (PROFILE00)" to "$SAVES/UCUS98653PROFILE00",
                "ULUS10041" to "$SAVES/ULUS10041"
            ),
            games.associate { it.gameName to it.savePath }
        )
    }

    @Test
    fun aScanIsNeverEmptyBecauseTheServiceStopped() {
        val service = FakeService("ULUS10041/DATA.BIN" to ByteArray(1)).apply { answersLeft = 0 }
        assertThrows(BackupProblem::class.java) {
            PpssppScanner.scan(ProtectedScanFolder(filesOf(service), SAVES, temp.root))
        }
    }
}
