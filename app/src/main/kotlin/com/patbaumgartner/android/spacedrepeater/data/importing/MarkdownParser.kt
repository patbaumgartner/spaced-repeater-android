package com.patbaumgartner.android.spacedrepeater.data.importing

data class ParsedCard(
    val front: String,
    val back: String,
    val tags: List<String> = emptyList(),
)

/**
 * Splits a markdown card into front/back. The grammar is deliberately small and
 * documented (ADR-0006): a `---` separator at column zero, optionally wrapped in
 * `# Question` / `# Answer` headings.
 *
 * Blank fronts are rejected; blank backs are allowed.
 */
class MarkdownParser {
    fun parse(raw: String): ParsedCard {
        val normalized = raw.replace("\r\n", "\n").trim()
        require(normalized.isNotBlank()) { "Card is empty" }
        val parts = normalized.split(Regex("(?m)^---\\s*$"), limit = 2)
        val front = if (parts.size == 1) {
            stripHeading(normalized, "Question")
        } else {
            stripHeading(parts[0], "Question")
        }
        require(front.isNotBlank()) { "Card front is empty" }
        return when (parts.size) {
            1 -> ParsedCard(front = front, back = "")
            else -> ParsedCard(
                front = front,
                back = stripHeading(parts.drop(1).joinToString("\n"), "Answer"),
            )
        }
    }

    private fun stripHeading(text: String, heading: String): String =
        text.replace(Regex("^#\\s*$heading\\s*$", RegexOption.MULTILINE), "")
            .trim()
}
