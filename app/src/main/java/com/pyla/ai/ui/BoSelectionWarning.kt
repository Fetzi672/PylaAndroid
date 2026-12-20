package com.pyla.ai.ui

/**
 * Android equivalent of upstream Pyla's Bo selection warning. Selecting Bo (any casing) or
 * pushing all brawlers can make the game pick Bonnie unless the brawler list is sorted by Name.
 */
object BoSelectionWarning {
    const val TITLE = "Before using Bo"
    const val MESSAGE = "Sort your brawlers by Name in Brawl Stars, or the bot will pick Bonnie instead."
    const val DISMISS_LABEL = "Dismiss Bo warning"

    fun isBo(brawler: String): Boolean = brawler.trim().equals("bo", ignoreCase = true)

    fun shouldShow(
        brawlers: Collection<String>,
        fromPushAll: Boolean = false,
        dismissed: Boolean = false,
    ): Boolean {
        if (dismissed) return false
        return fromPushAll || brawlers.any(::isBo)
    }
}
