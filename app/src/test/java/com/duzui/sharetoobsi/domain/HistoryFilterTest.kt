package com.duzui.sharetoobsi.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryFilterTest {

    private data class Entry(
        val id: Long,
        val path: String,
        val heading: String?,
        val payload: String,
        val outcome: String,
    )

    private val sample = listOf(
        Entry(1, "30-Reading/Book/本心.md", "Quotes worth keeping", "> 僕にはまだ", "Dispatched"),
        Entry(2, "00-Inbox/摘录.md", null, "> Stoic system", "NoObsidian"),
        Entry(3, "30-Reading/Book/本心.md", "Notes", "> Second quote", "Failed"),
        Entry(4, "00-Inbox/摘录.md", null, "> Another note", "Dispatched"),
    )

    private fun runFilter(
        query: String = "",
        targetPath: String? = null,
        outcome: OutcomeFilter = OutcomeFilter.All,
    ): List<Long> = HistoryFilter.filter(
        items = sample,
        query = query,
        targetPath = targetPath,
        outcome = outcome,
        pathOf = { it.path },
        headingOf = { it.heading },
        payloadOf = { it.payload },
        outcomeOf = { it.outcome },
    ).map { it.id }

    @Test
    fun `filters by destination path`() {
        assertEquals(listOf(1L, 3L), runFilter(targetPath = "30-Reading/Book/本心.md"))
    }

    @Test
    fun `filters by outcome bucket`() {
        assertEquals(listOf(1L, 4L), runFilter(outcome = OutcomeFilter.Sent))
        assertEquals(listOf(2L, 3L), runFilter(outcome = OutcomeFilter.Failed))
    }

    @Test
    fun `searches payload, path, and heading case insensitively`() {
        assertEquals(listOf(2L), runFilter(query = "stoic"))
        assertEquals(listOf(1L, 3L), runFilter(query = "本心"))
        assertEquals(listOf(3L), runFilter(query = "notes"))
    }

    @Test
    fun `combines query, target, and outcome filters`() {
        assertEquals(
            listOf(3L),
            runFilter(
                query = "quote",
                targetPath = "30-Reading/Book/本心.md",
                outcome = OutcomeFilter.Failed,
            ),
        )
    }

    @Test
    fun `distinctTargets preserves recency order without duplicates`() {
        assertEquals(
            listOf("30-Reading/Book/本心.md", "00-Inbox/摘录.md"),
            HistoryFilter.distinctTargets(sample) { it.path },
        )
    }
}
