package com.pyla.ai.engine

/** A run snapshot. The soft detail budget never authorizes input or overrides thermal limits. */
enum class PerformanceProfile(val entityThreads: Int?, val detailBudgetMs: Long) {
    AUTO(null, EntityModelVariants.BUDGET_MS),
    BALANCED(2, EntityModelVariants.BUDGET_MS),
    PERFORMANCE(3, 260L),
    ULTRA(4, 320L);

    // Terrain can run alongside entity inference, menu recognition and the game.
    val terrainThreads: Int? get() = if (this == AUTO) null else 2

    companion object {
        fun fromStored(value: String?): PerformanceProfile = entries.firstOrNull { it.name == value } ?: AUTO
    }
}
