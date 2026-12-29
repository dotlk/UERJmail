package com.uerjmail.ui


internal val sogoPlainContentWrapperPattern = Regex(
    "(?is)^\\s*<div\\b[^>]*\\bclass\\s*=\\s*['\"][^'\"]*\\bmailer_plaincontent\\b[^'\"]*['\"][^>]*>.*</div\\s*>\\s*$"
)

internal fun composerBodyAsPlainText(body: String, isHtml: Boolean = false): String {
    if (!isHtml && !sogoPlainContentWrapperPattern.containsMatchIn(body)) return body

    val withoutTags = body
        .replace(Regex("(?is)<(script|style)\\b[^>]*>.*?</\\1\\s*>"), "")
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)<li\\b[^>]*>"), "- ")
        .replace(Regex("(?i)</(div|p|li|tr|h[1-6])\\s*>"), "\n")
        .replace(Regex("<[^>]*>"), "")

    val entityPattern = Regex("&(#x[0-9a-f]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp);", RegexOption.IGNORE_CASE)
    return entityPattern.replace(withoutTags) { match ->
        val entity = match.groupValues[1]
        when (entity.lowercase()) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> decodeNumericHtmlEntity(entity) ?: match.value
        }
    }
        .replace("\r\n", "\n")
        .replace(Regex("[\\t ]+\n"), "\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

internal data class ComposerReplyContent(
    val editableText: String,
    val quotedHtml: String?
)

internal fun splitReplyContent(body: String, isHtml: Boolean): ComposerReplyContent {
    if (body.isBlank()) return ComposerReplyContent("", null)

    if (isHtml) {
        findQuotedHtmlElement(body)?.let { range ->
            val quoteStart = includeReplyHeaderBefore(body, range)
            val quote = body.substring(quoteStart, range.last + 1)
            val editable = composerBodyAsPlainText(
                body.removeRange(quoteStart, range.last + 1),
                isHtml = true
            )
            return ComposerReplyContent(editable, quote)
        }
    }

    val plainBody = composerBodyAsPlainText(body, isHtml)
    val headerStart = replyHeaderLineRegex.find(plainBody)?.range?.first
    val quoteStart = headerStart
        ?: Regex("(?m)^>[ \\t]?.*$").find(plainBody)?.range?.first
        ?: return ComposerReplyContent(plainBody, null)

    val editable = plainBody.substring(0, quoteStart).trimEnd()
    val quotedText = plainBody.substring(quoteStart).trim()
    if (quotedText.isBlank()) return ComposerReplyContent(plainBody, null)
    val quotedHtml = "<blockquote type=\"cite\">${plainTextAsHtml(quotedText)}</blockquote>"
    return ComposerReplyContent(editable, quotedHtml)
}

private fun includeReplyHeaderBefore(html: String, quoteRange: IntRange): Int {
    if (quoteRange.first <= 0) return quoteRange.first
    val prefix = html.substring(0, quoteRange.first)
    val prefixWithoutTrailingBreaks = prefix.replace(
        Regex("(?is)(?:\\s*<br\\b[^>]*>\\s*)+$"),
        ""
    )
    val trailingBlock = Regex("(?is)<(div|p|span)\\b[^>]*>.*?</\\1\\s*>\\s*$")
        .find(prefixWithoutTrailingBreaks)
    if (trailingBlock != null) {
        val headerText = composerBodyAsPlainText(trailingBlock.value, isHtml = true).trim()
        if (isReplyHeaderLine(headerText)) return trailingBlock.range.first
    }

    val plainPrefix = composerBodyAsPlainText(prefixWithoutTrailingBreaks, isHtml = true)
    val headerMatch = replyHeaderLineRegex.findAll(plainPrefix).lastOrNull()
        ?: return quoteRange.first
    if (plainPrefix.substring(headerMatch.range.last + 1).isNotBlank()) return quoteRange.first

    val lastBreak = Regex("(?is)<br\\b[^>]*>").findAll(prefixWithoutTrailingBreaks).lastOrNull()
    val rawStartAfterBreak = lastBreak?.range?.last?.plus(1) ?: 0
    val rawLineStart = maxOf(rawStartAfterBreak, prefixWithoutTrailingBreaks.lastIndexOf('\n') + 1)
    val rawHeaderCandidate = prefixWithoutTrailingBreaks.substring(rawLineStart)
    val rawHeaderText = composerBodyAsPlainText(rawHeaderCandidate, isHtml = true).trim()
    return if (isReplyHeaderLine(rawHeaderText)) rawLineStart else quoteRange.first
}

private val replyHeaderLineRegex = Regex(
    "(?im)^(?:.{1,400}\\b(?:wrote|escreveu):|[- ]{5,}Mensagem original[- ]{5,})[ \\t]*$"
)

private fun isReplyHeaderLine(text: String): Boolean =
    replyHeaderLineRegex.matches(text.trim())

private fun findQuotedHtmlElement(html: String): IntRange? {
    val openingTag = Regex("(?is)<(blockquote|div)\\b([^>]*)>")
    val quoteCandidates = mutableListOf<Pair<Int, IntRange>>()
    for (opening in openingTag.findAll(html)) {
        val tagName = opening.groupValues[1].lowercase()
        val attributes = opening.groupValues[2]
        val wrapperClass = htmlClassTokens(attributes).any { token ->
            token in setOf("gmail_quote", "yahoo_quoted", "protonmail_quote")
        }
        val citeBlockquote = tagName == "blockquote" && Regex(
            "(?i)\\btype\\s*=\\s*(?:\"cite\"|'cite'|cite(?:\\s|$))"
        ).containsMatchIn(attributes)
        val priority = when {
            wrapperClass -> 0
            citeBlockquote -> 1
            else -> continue
        }

        val tagPattern = Regex("(?is)</?$tagName\\b[^>]*>")
        var depth = 0
        for (tag in tagPattern.findAll(html, opening.range.first)) {
            val closing = tag.value.startsWith("</")
            val selfClosing = tag.value.endsWith("/>")
            if (closing) depth-- else if (!selfClosing) depth++
            if (depth == 0) {
                quoteCandidates += priority to (opening.range.first..tag.range.last)
                break
            }
        }
    }
    return quoteCandidates.minWithOrNull(
        compareBy<Pair<Int, IntRange>> { it.first }.thenBy { it.second.first }
    )?.second
}

private fun htmlClassTokens(attributes: String): List<String> {
    val classValue = Regex("(?is)\\bclass\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))")
        .find(attributes)
        ?.groupValues
        ?.drop(1)
        ?.firstOrNull(String::isNotBlank)
        .orEmpty()
    return classValue.split(Regex("\\s+")).filter(String::isNotBlank)
}

internal fun plainTextAsHtml(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&#39;")
    .replace("\r\n", "\n")
    .replace("\r", "\n")
    .replace("\n", "<br>")

private fun decodeNumericHtmlEntity(entity: String): String? {
    val codePoint = (if (entity.startsWith("#x", ignoreCase = true)) {
        entity.drop(2).toIntOrNull(16)
    } else if (entity.startsWith('#')) {
        entity.drop(1).toIntOrNull()
    } else {
        null
    }) ?: return null

    if (codePoint !in 0..0x10FFFF || codePoint in 0xD800..0xDFFF) return null
    if (codePoint <= 0xFFFF) return codePoint.toChar().toString()

    val adjusted = codePoint - 0x10000
    return buildString {
        append((0xD800 + (adjusted shr 10)).toChar())
        append((0xDC00 + (adjusted and 0x3FF)).toChar())
    }
}
