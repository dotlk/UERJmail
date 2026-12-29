package com.uerjmail.data.parser

import com.uerjmail.domain.model.EmailPart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EmailBodySelectorTest {
    @Test
    fun prefersHtmlWhenNoExplicitPreferenceExists() {
        val result = EmailBodySelector.select(
            EmailPart(
                contentType = "multipart/alternative",
                children = listOf(
                    EmailPart(contentType = "text/plain", content = "Texto simples"),
                    EmailPart(contentType = "text/html", content = "<p>HTML</p>")
                )
            )
        )

        assertEquals("<p>HTML</p>", result?.content)
        assertEquals("text/html", result?.contentType)
    }

    @Test
    fun honorsPlainTextPreferenceAndUsesHtmlAsFallback() {
        val preferredPlain = EmailBodySelector.select(
            EmailPart(
                preferredPart = "text/plain",
                children = listOf(
                    EmailPart(contentType = "text/html", content = "<p>HTML</p>"),
                    EmailPart(contentType = "text/plain", content = "Texto simples")
                )
            )
        )
        val htmlFallback = EmailBodySelector.select(
            EmailPart(
                preferredPart = "text/plain",
                children = listOf(EmailPart(contentType = "text/html", content = "<p>HTML</p>"))
            )
        )

        assertEquals("Texto simples", preferredPlain?.content)
        assertEquals("text/plain", preferredPlain?.contentType)
        assertEquals("<p>HTML</p>", htmlFallback?.content)
    }

    @Test
    fun findsBodiesInNestedMultipartPartsCaseInsensitively() {
        val result = EmailBodySelector.select(
            EmailPart(
                contentType = "multipart/mixed",
                children = listOf(
                    EmailPart(
                        contentType = "multipart/alternative",
                        children = listOf(EmailPart(contentType = "TEXT/PLAIN", content = "Corpo aninhado"))
                    )
                )
            )
        )

        assertEquals("Corpo aninhado", result?.content)
    }

    @Test
    fun ignoresBlankPartsAndReturnsNullWhenThereIsNoTextBody() {
        assertNull(EmailBodySelector.select(null))
        assertNull(
            EmailBodySelector.select(
                EmailPart(
                    contentType = "multipart/mixed",
                    children = listOf(
                        EmailPart(contentType = "text/plain", content = "  "),
                        EmailPart(contentType = "image/jpeg", content = "binary")
                    )
                )
            )
        )
    }
}
