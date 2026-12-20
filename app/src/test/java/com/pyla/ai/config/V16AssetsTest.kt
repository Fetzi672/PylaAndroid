package com.pyla.ai.config

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class V16AssetsTest {
    @get:Rule val folder = TemporaryFolder()
    private val source = listOf(File("src/main/assets/pyla"),File("app/src/main/assets/pyla")).first { it.isDirectory }
    private fun open(path: String) = File(source,path).inputStream()

    @Test fun missingSlotGetsVerifiedFactoryAndReusesSameGeneration() {
        val root = folder.newFolder()
        V16Assets.prepare(root, ::open)
        val factory = V16Assets.factory(root,File(root,V16Assets.SLOT))!!
        assertArrayEquals(File(source,V16Assets.SLOT).readBytes(),factory.readBytes())
        val variants = V16Assets.variants(root, ::open)
        V16Assets.prepare(root) { error("unnecessary write") }
        assertEquals(variants,V16Assets.variants(root) { error("unnecessary write") })
        File(variants,"entity_weights.bin").writeText("damaged")
        assertTrue(runCatching { V16Assets.variants(root,::open) }.isFailure)
    }

    @Test fun retainedCustomAndCanonicalFactoryAreDistinct() {
        val root = folder.newFolder()
        val slot = File(root,V16Assets.SLOT); slot.parentFile!!.mkdirs()
        slot.writeText("user")
        V16Assets.prepare(root,::open)
        assertNull(V16Assets.factory(root,slot)); assertEquals("user",slot.readText())
        File(source,V16Assets.SLOT).copyTo(slot,overwrite=true)
        V16Assets.prepare(root,::open)
        assertEquals(slot, V16Assets.factory(root,slot))
        assertNull(V16Assets.factory(root,File(root,"models/another.onnx")))
    }

    @Test fun symlinkAndDamagedSourceAreNotPublished() {
        val root = folder.newFolder()
        assertTrue(runCatching { V16Assets.prepare(root) { "bad".byteInputStream() } }.isFailure)
        assertTrue(File(root,"models").listFiles()!!.isEmpty())
        val other = folder.newFolder()
        Files.createSymbolicLink(File(root,"images").toPath(),other.toPath())
        assertTrue(runCatching { V16Assets.prepare(root,::open) }.isFailure)
        assertTrue(other.listFiles()!!.isEmpty())
    }

    @Test fun regionDefaultsDoNotOverrideRetainedPreferences() {
        val cfg = TomlLite.parse("[template_matching]\nbuffie=[1,2,3,4]\n").withRewardRegions()
        assertEquals(listOf(1,2,3,4),cfg.getIntArray("template_matching.buffie"))
        assertEquals(listOf(380,0,380,300),cfg.getIntArray("template_matching.present_tree_star"))
    }
}
