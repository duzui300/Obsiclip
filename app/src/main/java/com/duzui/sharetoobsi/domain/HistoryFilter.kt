package com.duzui.sharetoobsi.domain

enum class OutcomeFilter { All, Sent, Failed }

/**
 * Pure filtering and search over history entries so the UI stays thin and the behavior is
 * covered by JVM tests without Android or Room.
 */
object HistoryFilter {

    fun <T> filter(
        items: List<T>,
        query: String = "",
        targetPath: String? = null,
        outcome: OutcomeFilter = OutcomeFilter.All,
        pathOf: (T) -> String,
        headingOf: (T) -> String?,
        payloadOf: (T) -> String,
        outcomeOf: (T) -> String,
    ): List<T> {
        val needle = query.trim()
        return items.filter { item ->
            val path = pathOf(item)
            val status = outcomeOf(item)
            val matchesTarget = targetPath == null || path == targetPath
            val matchesOutcome = when (outcome) {
                OutcomeFilter.All -> true
                OutcomeFilter.Sent -> status == "Dispatched"
                OutcomeFilter.Failed -> status != "Dispatched"
            }
            val matchesQuery = needle.isEmpty() ||
                payloadOf(item).contains(needle, ignoreCase = true) ||
                path.contains(needle, ignoreCase = true) ||
                (headingOf(item)?.contains(needle, ignoreCase = true) == true)
            matchesTarget && matchesOutcome && matchesQuery
        }
    }

    /** Unique destinations ordered by most recent appearance. */
    fun <T> distinctTargets(items: List<T>, pathOf: (T) -> String): List<String> =
        items.map(pathOf).filter { it.isNotBlank() }.distinct()
}
