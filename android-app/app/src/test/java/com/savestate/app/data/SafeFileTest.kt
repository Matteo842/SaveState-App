package com.savestate.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SafeFileTest {

    // Healthy = starts and ends with a bracket
    private val file = SafeFile("list.json") { it.startsWith("[") && it.endsWith("]") }

    private fun recovered(folder: DataFolder): String? =
        file.read(folder).let { if (it.isHealthy) it.main else it.spare }

    @Test
    fun killedAtAnyWriteOneCompleteCopyIsLeft() {
        for (damaged in listOf(false, true)) for (kill in 1..3) {
            val folder = TestDataFolder("list.json" to "[old content]", "list.json.bak" to "[old content]")
            if (damaged) folder.files["list.json"] = "[old con".toByteArray()
            folder.killAtWrite = kill
            try {
                file.write(folder, "[new content]")
            } catch (e: TestDataFolder.Killed) {
                // As expected
            }
            val found = recovered(folder)
            assertTrue("$damaged $kill $found", found == "[old content]" || found == "[new content]")
        }
    }

    @Test
    fun aDamagedFileIsKeptOnceBeforeItIsReplaced() {
        val folder = TestDataFolder("list.json" to "[dam")
        val copy = file.keepDamaged(folder)!!
        file.write(folder, "[new]")
        assertEquals("[dam", folder.text(copy))
        assertEquals("[new]", folder.text("list.json"))
        assertEquals("[new]", folder.text("list.json.bak"))
        assertEquals(3, folder.files.size)
        assertNull(file.keepDamaged(folder))
    }

    @Test
    fun aWriteThatDoesNotArriveIsAnErrorAndTheOldFileStays() {
        assertThrows(IOException::class.java) { file.write(FullFolder(), "[new]") }

        val folder = object : DataFolder {
            val inner = TestDataFolder("list.json" to "[old]")
            override fun read(name: String) = inner.read(name)
            override fun write(name: String, content: ByteArray) = inner.write(name, content.copyOf(2))
        }
        assertThrows(IOException::class.java) { file.write(folder, "[new]") }
        assertEquals("[old]", folder.inner.text("list.json"))
    }

    @Test
    fun aBadReadIsNotTakenForADamagedFile() {
        val folder = object : DataFolder {
            var reads = 0
            override fun read(name: String) = (if (++reads == 1) "[ol" else "[old]").toByteArray()
            override fun write(name: String, content: ByteArray) = throw AssertionError()
        }
        assertThrows(IOException::class.java) { file.read(folder) }
    }
}
