package com.pyla.ai.engine

import com.pyla.ai.config.NavigatorInstall
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class NavigatorInstallTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun addOnceOnlyAndNeverOverwriteAnImport() {
        val root = folder.newFolder()
        val dest = File(root, "playstyles/showdown_navigator.pyla")
        val bytes = "content".toByteArray()
        NavigatorInstall.add(root) { bytes.inputStream() }
        assertArrayEquals(bytes, dest.readBytes())
        dest.writeText("user import")
        NavigatorInstall.add(root) { error("should not read/copy") }
        assertEquals("user import", dest.readText())
        assertEquals(1, dest.parentFile!!.list()!!.size)
    }

    @Test fun symbolicPlaystylesDirectoryFailsClosed() {
        val root = folder.newFolder()
        val outside = folder.newFolder()
        Files.createSymbolicLink(File(root, "playstyles").toPath(), outside.toPath())
        NavigatorInstall.add(root) { error("should not follow link") }
        assertTrue(outside.list()!!.isEmpty())
    }

    @Test fun importAppearingDuringStagingWinsEvenWithDifferentCase() {
        val root = folder.newFolder()
        val dir = File(root, "playstyles")
        val imported = File(dir, "Showdown_Navigator.pyla")
        NavigatorInstall.add(root) {
            imported.writeText("user content")
            "bundled".byteInputStream()
        }
        assertEquals("user content", imported.readText())
        assertEquals(listOf(imported.name), dir.list()!!.toList())
    }

    @Test fun failedReadLeavesNoPartialScript() {
        val root = folder.newFolder()
        val failed = runCatching { NavigatorInstall.add(root) { error("test read failure") } }
        assertTrue(failed.isFailure)
        assertTrue(File(root, "playstyles").list()!!.isEmpty())
    }
}
