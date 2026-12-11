package com.duzui.sharetoobsi.domain

/**
 * Pure keyword/substring matcher for settings quick-jump search.
 * Splits the query into whitespace-separated tokens and requires every token to appear
 * in at least one searchable field (title, summary, or keywords) case-insensitively.
 */
object SettingsSearch {

    fun matches(query: String, vararg fields: String): Boolean {
        val tokens = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        return tokens.all { token ->
            fields.any { field -> field.contains(token, ignoreCase = true) }
        }
    }
}
