package com.pyla.ai.config

import com.pyla.ai.engine.EntityModelVariants.FACTORY_SHA256
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.security.MessageDigest

/** Additive migration. Never replace custom models, settings, or prior factory files.
 * Only an exact previous factory digest can redirect the canonical slot to v16. */
internal object V16Assets {
    private const val OLD = "e9e2394ab3b65c92b88334a4ecc6675c054ee717c5fea9f35ad8f111ba13a9a4"
    const val SLOT = "models/mainInGameModel.onnx"
    private const val UPGRADE = "models/.pose-$FACTORY_SHA256.onnx"
    private val images = mapOf(
        "images/states/daily_wins.png" to "abed54f47360a55d04df8576dc1574d764752fa713601f488bfe7d01a3ef20be",
        "images/states/buffie.png" to "9637e014b40ab0633ca67f44e58b02db39226a38bb9962c77d6ac3effdb60362",
        "images/states/buffie_claw.png" to "d4cbb19df0afa3d46df14bfad259c016992aed23fbc710872045fc92f7c805c9",
        "images/states/buffie_lever.png" to "f0077566faf0c4bbf556e44ca49d82ef9bfeda7da967c0069638ac1876a59e32",
        "images/states/buffie_tap_to_open.png" to "f7793cace6eb306a64a4775655f4575691b007f90ba4e0c4ab99af57ea34028f",
        "images/states/present_tree_star.png" to "8f88495405c38f900601040f089a3f79719a3a73fe2e5bb18018697d20ff1c42",
    )
    private val graphFiles = mapOf(
        "models/entity_variants/entity_448x256.onnx" to "37d79a921fe403943d93417387005bc84b6b3be18d7acab858df93257126b9a0",
        "models/entity_variants/entity_512x288.onnx" to "3f720100940c77da14160fe4139f928a4ec8cbc1786f23bbbeb0088561143595",
        "models/entity_variants/entity_640x384.onnx" to "8c5c4f930266fcb7928619b5ea40ef910600bcfd9116387fab2911c0925c7070",
        "models/entity_variants/entity_weights.bin" to "fdb6100c497a4868dd174af4e706c68dcc785928237d0fa9e86168f71b8a8497",
    )

    @Synchronized fun prepare(root: File, open: (String) -> InputStream) {
        val canonical = safe(root, SLOT)
        if (!canonical.exists() || digest(canonical) == OLD) {
            publish(root, SLOT, UPGRADE, FACTORY_SHA256, open)
        }
        for ((path, expected) in images) publish(root, path, path, expected, open)
    }

    fun factory(root: File, configured: File): File? {
        if (configured.absoluteFile != File(root, SLOT).absoluteFile) return null
        val canonical = safe(root, SLOT)
        val hash = if (canonical.exists()) digest(canonical) else null
        if (hash == FACTORY_SHA256) return canonical
        if (hash != null && hash != OLD) return null
        return safe(root, UPGRADE).also { check(digest(it) == FACTORY_SHA256) }
    }

    @Synchronized fun variants(root: File, open: (String) -> InputStream): File {
        val shipped = "models/entity_variants"
        if (graphFiles.all { (path, expected) ->
                val file = safe(root, path)
                file.isFile && digest(file) == expected
            }) return File(root, shipped)
        val dir = "models/.variants-$FACTORY_SHA256"
        for ((path, expected) in graphFiles) {
            publish(root, path, "$dir/${path.substringAfterLast('/')}", expected, open)
        }
        return File(root, dir)
    }

    private fun safe(root: File, path: String): File {
        check(Files.isDirectory(root.toPath(), NOFOLLOW_LINKS))
        var dir = root.toPath()
        for (part in path.substringBeforeLast('/').split('/')) {
            dir = dir.resolve(part)
            if (!Files.exists(dir, NOFOLLOW_LINKS)) Files.createDirectory(dir)
            check(Files.isDirectory(dir, NOFOLLOW_LINKS))
        }
        return dir.resolve(path.substringAfterLast('/')).also {
            check(!Files.exists(it, NOFOLLOW_LINKS) || Files.isRegularFile(it, NOFOLLOW_LINKS))
        }.toFile()
    }

    private fun publish(root: File, source: String, dest: String, hash: String, open: (String) -> InputStream) {
        val target = safe(root, dest)
        if (!target.exists()) {
            val tmp = Files.createTempFile(target.parentFile!!.toPath(), ".v16-", ".tmp")
            try {
                open(source).use { input -> FileOutputStream(tmp.toFile()).use { out ->
                    input.copyTo(out); out.fd.sync()
                } }
                check(digest(tmp.toFile()) == hash)
                // Atomic publication without replacing any pre-existing file.
                Files.createLink(target.toPath(), tmp)
            } finally { Files.deleteIfExists(tmp) }
        }
        check(digest(target) == hash) { "Bundled asset generation mismatch" }
    }

    private fun digest(file: File): String {
        check(file.length() in 1L..(64L * 1024 * 1024))
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                md.update(buffer, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
