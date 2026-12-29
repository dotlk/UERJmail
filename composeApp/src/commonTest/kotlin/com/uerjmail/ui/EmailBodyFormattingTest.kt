package com.uerjmail.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class EmailBodyFormattingTest {
    @Test
    fun separatesPlainReplyFromTheQuotedMessage() {
        val reply = splitReplyContent(
            "Minha resposta\n\nEm 20 de dezembro, Ana escreveu:\n> Mensagem original",
            isHtml = false
        )

        assertEquals("Minha resposta", reply.editableText)
        assertEquals(
            "<blockquote type=\"cite\">Em 20 de dezembro, Ana escreveu:<br>&gt; Mensagem original</blockquote>",
            reply.quotedHtml
        )
    }

    @Test
    fun unwrapsSogoPlainContentAndDecodesEntities() {
        val body = "<div class=\"mailer_plaincontent\">A &amp; B<br>Próxima linha</div>"

        assertEquals("A & B\nPróxima linha", composerBodyAsPlainText(body))
    }
}
