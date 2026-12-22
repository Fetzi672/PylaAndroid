package com.pyla.ai.config

import java.io.File
import java.io.InputStream
import com.pyla.ai.pyla.PlaystyleImporter
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS

/** Additive migration: the version-8 catalog, selected style and user files stay intact. */
internal object NavigatorInstall {
    const val FILE = "showdown_navigator.pyla"
    fun add(root: File, source: () -> InputStream) {
        val dir = File(root, "playstyles")
        if (Files.isSymbolicLink(root.toPath()) || Files.isSymbolicLink(dir.toPath())) return
        check(dir.isDirectory || dir.mkdir() || dir.isDirectory)
        val dest = File(dir, FILE).toPath()
        if (Files.exists(dest, NOFOLLOW_LINKS)) return
        val tmp = File.createTempFile(".navigator-", ".pending", dir)
        try {
            source().use { input -> tmp.outputStream().use { out ->
                check(input.copyTo(out) > 0)
                out.fd.sync()
            } }
            PlaystyleImporter.publishMissingStyle(tmp, dest.toFile())
        } finally { tmp.delete() }
    }
}
