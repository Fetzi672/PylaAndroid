package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Pure JVM regression tests for the StateFinder template-probe fast path and the
 * PhoneVisualCues ROI grayscale fast path. No OpenCV/Android/device execution is implied.
 */
class StateFinderFastPathTest {
    @Test fun malformedProbeCannotReadPastPixelsOrSeedPaddedEntry() {
        val memo = TemplateProbeCache()
        memo.put("a", byteArrayOf(1,2), 2, TemplateProbeCache.Score(.9, true))
        assertNull(memo.get("a", byteArrayOf(1), 2))
        memo.put("b", byteArrayOf(1), 2, TemplateProbeCache.Score(.9, true))
        assertNull(memo.get("b", byteArrayOf(1,0), 2))
    }


    private fun source(name: String): String = listOf(
        File("src/main/java/com/pyla/ai/engine/$name.kt"),
        File("app/src/main/java/com/pyla/ai/engine/$name.kt"),
    ).first { it.isFile }.readText()

    // ---------------------------------------------------------------------------------------
    // TemplateProbeCache equivalence and bounds
    // ---------------------------------------------------------------------------------------

    @Test fun cachedScoreRequiresIdenticalPixelsAndKey() {
        val cache = TemplateProbeCache()
        val pixels = byteArrayOf(1, 2, 3, 4)
        cache.put("lobby_menu|1136|640|10x8x3|16", pixels, pixels.size, TemplateProbeCache.Score(0.42, true))
        assertEquals(0.42, cache.get("lobby_menu|1136|640|10x8x3|16", pixels, pixels.size)?.score)

        // Same key, one changed pixel: must be a miss, never a stale score.
        val changed = pixels.copyOf().also { it[2] = 9 }
        assertNull(cache.get("lobby_menu|1136|640|10x8x3|16", changed, changed.size))

        // Different template/geometry key: must be a miss even with identical bytes.
        assertNull(cache.get("exit_match_making|1136|640|10x8x3|16", pixels, pixels.size))

        // Only the declared prefix length is compared/stored.
        val longer = byteArrayOf(1, 2, 3, 4, 99)
        assertEquals(0.42, cache.get("lobby_menu|1136|640|10x8x3|16", longer, 4)?.score)
    }

    @Test fun cachedUnusableProbeStaysUnusable() {
        val cache = TemplateProbeCache()
        val pixels = byteArrayOf(7, 8)
        cache.put("missing", pixels, pixels.size, TemplateProbeCache.Score(Double.NEGATIVE_INFINITY, false))
        val hit = cache.get("missing", pixels, pixels.size)
        assertNotNull(hit)
        assertFalse(hit!!.usable)
    }

    @Test fun cacheIsBoundedByEntriesAndBytes() {
        val byEntries = TemplateProbeCache(maxEntries = 2, maxBytes = 1024)
        repeat(3) { i ->
            val bytes = byteArrayOf(i.toByte(), i.toByte())
            byEntries.put("k$i", bytes, bytes.size, TemplateProbeCache.Score(i.toDouble(), true))
        }
        assertEquals(2, byEntries.entryCount)
        assertEquals(4L, byEntries.storedBytes)
        // Oldest entry evicted; newest two remain exact.
        assertNull(byEntries.get("k0", byteArrayOf(0, 0), 2))
        assertEquals(1.0, byEntries.get("k1", byteArrayOf(1, 1), 2)?.score)

        val byBytes = TemplateProbeCache(maxEntries = 10, maxBytes = 4)
        byBytes.put("a", byteArrayOf(1, 2, 3), 3, TemplateProbeCache.Score(0.1, true))
        byBytes.put("b", byteArrayOf(4, 5, 6), 3, TemplateProbeCache.Score(0.2, true))
        assertTrue(byBytes.storedBytes <= 4L)
        assertEquals(1, byBytes.entryCount)
        assertEquals(0.2, byBytes.get("b", byteArrayOf(4, 5, 6), 3)?.score)

        // An oversized payload is simply not cached.
        val oversized = TemplateProbeCache(maxEntries = 10, maxBytes = 2)
        oversized.put("big", byteArrayOf(1, 2, 3), 3, TemplateProbeCache.Score(0.9, true))
        assertEquals(0, oversized.entryCount)
    }

    @Test fun replacingSameKeyDoesNotDoubleCountBytes() {
        val cache = TemplateProbeCache(maxEntries = 4, maxBytes = 1024)
        val first = byteArrayOf(1, 2, 3)
        val second = byteArrayOf(4, 5)
        cache.put("k", first, first.size, TemplateProbeCache.Score(0.1, true))
        cache.put("k", second, second.size, TemplateProbeCache.Score(0.9, true))
        assertEquals(1, cache.entryCount)
        assertEquals(2L, cache.storedBytes)
        assertEquals(0.9, cache.get("k", second, second.size)?.score)
        assertNull(cache.get("k", first, first.size))
    }

    // ---------------------------------------------------------------------------------------
    // Production wiring regression guards
    // ---------------------------------------------------------------------------------------

    @Test fun stateFinderChecksExactCropCacheBeforeMatchingAndKeepsEvidence() {
        val s = source("StateFinder")
        assertTrue(s.contains("TemplateProbeCache.Score(score, usable)"))
        assertTrue(s.contains("probeCache.get("))
        assertTrue(s.contains("probeCache.put("))
        // The cached value is only a shortcut: the real matching and thresholds stay.
        assertTrue(s.contains("Imgproc.matchTemplate(crop, template, result, Imgproc.TM_CCOEFF_NORMED)"))
        assertTrue(s.contains("private const val MENU_CONTROL_THRESHOLD = 0.90"))
        assertTrue(s.contains("internal const val REGION_SLACK_X = 130.0"))
        assertTrue(s.contains("private const val WHITE_FLOOR = 191.0"))
        assertTrue(s.contains("private const val WHITE_SHAPE_THRESHOLD = 0.50"))
        assertTrue(s.contains("private val LEGACY_TEMPLATE_SCALES = doubleArrayOf(1.0, 1.08, 1.04)"))
    }

    @Test fun allMenuStatesAndOrderingRemainReachable() {
        val s = source("StateFinder")
        val expected = listOf(
            "\"nano_noodles\"", "\"star_drop_\$it\"", "\"trophy_reward\"", "\"prestige_milestone\"",
            "\"lobby\"", "\"match_making\"", "\"brawler_selection\"", "\"shop\"", "\"popup\"",
            "\"present\"", "\"daily_wins\"", "\"buffie_machine\"", "\"buffie\"", "\"unknown\"",
        )
        for (token in expected) assertTrue("missing classifier output $token", s.contains(token))
        for (probe in listOf("inLobby", "inMatchMaking", "inBrawlerSelection", "inShop", "inOfferPopup",
                "inBrawlPass", "inStarRoad", "inPresent", "inDailyWins")) {
            assertTrue(s.contains("val ${probe}Hit by lazy(LazyThreadSafetyMode.NONE) { $probe(screenshot) }"))
        }
        val order = listOf("lanes.read(", "val gameResult = resultProbe", "rankedScreen?.let", "gameResult?.let",
            "video?.let", "if (rewardControl)", "if (chaosDrop)", "drop?.let",
            "if (inLobbyHit)", "if (inMatchMakingHit)", "if (inBrawlerSelectionHit)", "if (inShopHit)",
            "if (inOfferPopupHit)", "if (inBrawlPassHit || inStarRoadHit)", "if (inPresentHit)",
            "if (inDailyWinsHit)", "buff?.let")
        val positions = order.map { s.indexOf(it) }
        assertTrue("every menu probe must remain present", positions.all { it >= 0 })
        assertEquals("menu precedence order must be unchanged", positions.sorted(), positions)
    }

    @Test fun chaosDropRestrictsGrayscaleConversionToProbedRois() {
        val v = source("PhoneVisualCues")
        // isChaosDrop must not convert the whole frame before the cheap header rejection.
        val chaos = v.substring(v.indexOf("@Synchronized fun isChaosDrop("), v.indexOf("/**", v.indexOf("@Synchronized fun isChaosDrop(")))
        assertFalse(chaos.contains("Imgproc.cvtColor(image,gray"))
        assertTrue(v.contains("Imgproc.cvtColor(crop, gray, Imgproc.COLOR_RGB2GRAY)"))
        // Existing gate/continuation evidence strings remain intact.
        assertTrue(v.contains("chaosGeneration == null || chaosGate.arm(chaosGeneration, nowMs, size(image), capturedAtMs)"))
        assertTrue(v.contains("chaosGeneration != null && chaosGate.continues(chaosGeneration, nowMs, size(image), capturedAtMs)"))
        assertTrue(v.contains("header>0.90 && face>0.86"))
        assertTrue(v.contains("(title>0.90 && coin>0.90) || isRewardReveal(image)"))
    }
}