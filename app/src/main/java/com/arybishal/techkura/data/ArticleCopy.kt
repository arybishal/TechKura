package com.arybishal.techkura.data

/** Plain-text form of an article for the reader Copy button:
 *  headline, body paragraphs, then source name + original link.
 *  Blank parts are dropped so copying a summary-only/offline story
 *  never produces empty gaps. */
object ArticleCopy {
    fun build(title: String, paragraphs: List<String>,
              sourceName: String, link: String): String {
        val parts = mutableListOf<String>()
        if (title.isNotBlank()) parts += title.trim()
        paragraphs.map { it.trim().removePrefix("## ") }
            .filter { it.isNotEmpty() && !it.startsWith("[img]") }
            .forEach { parts += it }
        val source = when {
            sourceName.isNotBlank() && link.isNotBlank() ->
                "Source: ${sourceName.trim()}\n${link.trim()}"
            link.isNotBlank() -> link.trim()
            sourceName.isNotBlank() -> "Source: ${sourceName.trim()}"
            else -> ""
        }
        if (source.isNotEmpty()) parts += source
        return parts.joinToString("\n\n")
    }
}
