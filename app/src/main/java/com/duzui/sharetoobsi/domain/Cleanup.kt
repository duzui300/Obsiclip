package com.duzui.sharetoobsi.domain

/** Which pipeline stages to run. Every stage is independently switchable from settings. */
data class CleanupOptions(
    val normalize: Boolean = true,
    val stripBoilerplate: Boolean = true,
    val stripLoneUrlLines: Boolean = true,
    /** Drops footers shaped like `開始免費閱讀這本書：https://…` — a short label ending in a link. */
    val dropLinkFooterLines: Boolean = true,
    val unwrapLines: Boolean = true,
    val collapseBlankLines: Boolean = true,
    val wrapHighlight: Boolean = false,
    val wrapQuote: Boolean = true,
)

/**
 * Turns whatever an app handed us into clean quote text.
 *
 * The stages are ordered so that each one sees the output of the last:
 * line endings are normalised before anything line-based, boilerplate is gone before
 * lines get joined (otherwise a dangling attribution line gets welded onto the quote),
 * and markdown wrapping is applied last.
 *
 * The risky stage is [unwrapLines]: a hard-wrapped paragraph and a deliberate line
 * break look identical from here, so it stays behind a switch and bails out of
 * anything that resembles a list or a heading.
 */
enum class LineDisposition {
    Kept,
    Edited,
    DroppedByRule,
    DroppedLoneUrl,
    DroppedLinkFooter,
}

data class LineInspection(
    val original: String,
    val result: String,
    val disposition: LineDisposition,
)

data class CleanupInspection(
    val lines: List<LineInspection>,
    val output: String,
)

object Cleanup {

    private val CJK = Regex(
        "[\\u3000-\\u303F\\u3040-\\u30FF\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uF900-\\uFAFF\\uFF00-\\uFFEF]"
    )

    /** Ends a sentence, so the next line is a new sentence rather than a wrapped continuation. */
    private val SENTENCE_END = Regex("[。！？；：…!?;:.。」』）》】〕”’\"']$")

    private val LIST_OR_HEADING_START = Regex("^\\s*(-|\\*|\\+|>|#{1,6}\\s|\\d+[.)]|•)\\s*")

    private val LONE_URL_LINE = Regex("^<?https?://\\S+>?$")

    /**
     * A line that ends in a link, capturing whatever label precedes it.
     *
     * The separator is required: `開始免費閱讀這本書：https://…` is share chrome, whereas
     * `引用内容 https://…` is a quote that happens to end in a link, and dropping that
     * would silently lose the highlight.
     */
    private val LINK_FOOTER = Regex("""^(.*?)\s*[：:，,、—–\-]+\s*<?https?://\S+>?\s*$""")

    /** Longest label that still counts as a footer rather than part of the quote. */
    private const val LINK_FOOTER_MAX = 40

    private val ZERO_WIDTH = Regex("[\\u200B-\\u200D\\uFEFF\\u2060]")

    private val TRAILING_WHITESPACE = Regex("[ \\t]+$")

    private val BLANK_RUN = Regex("\n{3,}")

    fun clean(
        raw: String,
        profile: SourceProfile,
        options: CleanupOptions = CleanupOptions(),
        extraLineRules: List<Regex> = emptyList(),
    ): String = inspect(raw, profile, options, extraLineRules).output

    /**
     * Runs the exact same pipeline as [clean] while recording what happened to each input
     * line during boilerplate stripping, so the rule editor can preview rules live.
     */
    fun inspect(
        raw: String,
        profile: SourceProfile,
        options: CleanupOptions = CleanupOptions(),
        extraLineRules: List<Regex> = emptyList(),
    ): CleanupInspection {
        var text = raw
        if (options.normalize) text = normalize(text)
        val inspectedLines = if (
            options.stripBoilerplate || options.stripLoneUrlLines || options.dropLinkFooterLines
        ) {
            inspectBoilerplate(
                text = text,
                profile = profile,
                extraLineRules = extraLineRules,
                stripProfileRules = options.stripBoilerplate,
                dropLoneUrls = options.stripLoneUrlLines,
                dropLinkFooters = options.dropLinkFooterLines,
            )
        } else {
            text.lines().map { LineInspection(it, it, LineDisposition.Kept) }
        }
        text = inspectedLines
            .filter { it.disposition == LineDisposition.Kept || it.disposition == LineDisposition.Edited }
            .joinToString("\n") { it.result }
        if (options.unwrapLines) text = unwrapLines(text)
        if (options.collapseBlankLines) text = collapseBlankLines(text)
        text = trimLines(text)
        // Trim before markdown wrapping: dropping boilerplate can leave a trailing blank
        // line, which wrapQuote would otherwise turn into a dangling `>`.
        text = text.trim()
        if (options.wrapHighlight) text = wrapHighlight(text)
        if (options.wrapQuote) text = wrapQuote(text)
        return CleanupInspection(lines = inspectedLines, output = text.trim())
    }

    private fun normalize(text: String): String = text
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace('\u00A0', ' ')
        .replace(ZERO_WIDTH, "")

    /**
     * Classifies and transforms each line: bare links, `label + link` footers, plus
     * whatever the source profile and the user's own rules reject. Inline patterns edit
     * within a line instead, so `quote https://t.co/x` keeps the quote.
     *
     * Lines are classified *before* the inline patterns run, because once the URLs are
     * gone a footer like `開始免費閱讀這本書：https://…` is indistinguishable from a short
     * line of the quote.
     */
    private fun inspectBoilerplate(
        text: String,
        profile: SourceProfile,
        extraLineRules: List<Regex>,
        stripProfileRules: Boolean,
        dropLoneUrls: Boolean,
        dropLinkFooters: Boolean,
    ): List<LineInspection> {
        val profileRules = if (stripProfileRules) profile.linePatterns + extraLineRules else emptyList()
        val inlineRules = if (stripProfileRules) profile.inlinePatterns else emptyList()

        return text.lines().map { line ->
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> LineInspection(line, line, LineDisposition.Kept)
                dropLoneUrls && LONE_URL_LINE.matches(trimmed) ->
                    LineInspection(line, "", LineDisposition.DroppedLoneUrl)
                profileRules.any { it.matches(trimmed) } ->
                    LineInspection(line, "", LineDisposition.DroppedByRule)
                dropLinkFooters && isLinkFooter(trimmed) ->
                    LineInspection(line, "", LineDisposition.DroppedLinkFooter)
                else -> {
                    val edited = inlineRules.fold(line) { acc, pattern -> pattern.replace(acc, "") }
                    val disposition = if (edited != line) LineDisposition.Edited else LineDisposition.Kept
                    LineInspection(line, edited, disposition)
                }
            }
        }
    }

    /** `開始免費閱讀這本書：https://…` — a short label whose line ends in a link. */
    private fun isLinkFooter(line: String): Boolean {
        val match = LINK_FOOTER.find(line) ?: return false
        val label = match.groupValues[1].trim()
        return label.isNotEmpty() &&
            label.length <= LINK_FOOTER_MAX &&
            !SENTENCE_END.containsMatchIn(label)
    }

    private fun unwrapLines(text: String): String =
        text.split(Regex("\n[ \\t]*\n")).joinToString("\n\n") { unwrapParagraph(it) }

    private fun unwrapParagraph(paragraph: String): String {
        val lines = paragraph.lines()
        if (lines.size < 2) return paragraph
        if (lines.any { LIST_OR_HEADING_START.containsMatchIn(it) }) return paragraph

        val out = StringBuilder()
        var accumulated = lines.first().trimEnd()
        for (i in 1 until lines.size) {
            val next = lines[i]
            if (shouldJoin(lines[i - 1], next)) {
                accumulated = joinPair(accumulated, next)
            } else {
                out.append(accumulated).append('\n')
                accumulated = next.trimEnd()
            }
        }
        return out.append(accumulated).toString()
    }

    private fun shouldJoin(previous: String, next: String): Boolean {
        val end = previous.trimEnd()
        val start = next.trimStart()
        if (end.isEmpty() || start.isEmpty()) return false
        if (LIST_OR_HEADING_START.containsMatchIn(start)) return false
        return !SENTENCE_END.containsMatchIn(end)
    }

    private fun joinPair(accumulated: String, next: String): String {
        val joined = next.trim()
        // English line break inside a word: "architec-" + "ture" -> "architecture".
        if (accumulated.endsWith("-") && !accumulated.endsWith("--") &&
            joined.isNotEmpty() && joined.first().isLowerCase()
        ) {
            return accumulated.dropLast(1) + joined
        }
        val cjk = CJK.containsMatchIn(accumulated.takeLast(1)) || CJK.containsMatchIn(joined.take(1))
        return if (cjk) accumulated + joined else "$accumulated $joined"
    }

    private fun collapseBlankLines(text: String): String = BLANK_RUN.replace(text, "\n\n")

    private fun trimLines(text: String): String =
        text.lines().joinToString("\n") { TRAILING_WHITESPACE.replace(it, "") }

    private fun wrapQuote(text: String): String =
        text.lines().joinToString("\n") { if (it.isBlank()) ">" else "> $it" }

    private fun wrapHighlight(text: String): String =
        text.split(Regex("\n[ \\t]*\n")).joinToString("\n\n") { block ->
            val trimmed = block.trim()
            if (trimmed.isEmpty()) block else "==$trimmed=="
        }
}
