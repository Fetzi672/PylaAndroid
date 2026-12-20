package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.DataInputStream

class BlingRevealTest {
    @Test fun rejectUnstructuredAndWrongSizedImages() {
        assertFalse(BlingReveal.matches(ByteArray(43200)))
        assertFalse(BlingReveal.matches(ByteArray(0)))
    }
    @Test fun privateReplay() {
        val file = File("../.git/integration/reveal32.hsv")
        org.junit.Assume.assumeTrue(file.exists())
        var hits = 0; var controls = 0
        DataInputStream(file.inputStream().buffered()).use { stream ->
            val pixels = ByteArray(43200)
            while (true) {
                val positive = stream.read()
                if (positive < 0) break
                stream.readFully(pixels)
                if (positive == 0) { controls++; assertFalse(BlingReveal.matches(pixels)) }
                else {
                    assertTrue("miss $hits", BlingReveal.matches(pixels)); hits++
                    for (rows in listOf(0..8, 10..20, 31..63, 66..78, 80..89)) {
                        val changed = pixels.copyOf()
                        changed.fill(0, rows.first * 480, (rows.last + 1) * 480)
                        assertFalse(BlingReveal.matches(changed))
                    }
                }
            }
        }
        println("hits=$hits controls=$controls")
        assertTrue(hits > 0 && controls > 0)
    }
}
