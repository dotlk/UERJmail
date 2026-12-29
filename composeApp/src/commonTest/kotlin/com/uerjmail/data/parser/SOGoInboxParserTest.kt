package com.uerjmail.data.parser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SOGoInboxParserTest {
    @Test
    fun parseOrdersMessagesByFlatUidList() {
        val inbox = SOGoInboxParser.parse(
            folderJson(
                rows = listOf(row(uid = 101, subject = "Primeira"), row(uid = 102, subject = "Segunda")),
                uids = "[102, 101]"
            )
        )

        assertEquals(listOf(102L, 101L), inbox.uids)
        assertEquals(listOf("Segunda", "Primeira"), inbox.messages.map { it.subject })
    }

    @Test
    fun parseUnwrapsThreadedUidRows() {
        val inbox = SOGoInboxParser.parse(
            folderJson(
                rows = listOf(row(uid = 101), row(uid = 102)),
                uids = "[[102, 0, 1], [101, 1, 0]]",
                threaded = 1
            )
        )

        assertEquals(listOf(102L, 101L), inbox.uids)
        assertEquals(listOf(102L, 101L), inbox.messages.map { it.uid })
        assertEquals(true, inbox.threaded)
    }

    @Test
    fun parsePreservesReadFlagsAddressesAndDateColumn() {
        val inbox = SOGoInboxParser.parse(
            folderJson(
                rows = listOf(
                    row(
                        uid = 501,
                        subject = "Teste",
                        date = "20-Dez-26",
                        readValue = 0,
                        recipients = "[{\"name\":\"Destino\",\"email\":\"destino@example.org\"}]",
                        senders = "[{\"name\":\"Remetente\",\"email\":\"remetente@example.org\"}]"
                    )
                ),
                uids = "[501]",
                unseenCount = 1
            )
        )
        val message = inbox.messages.single()

        assertEquals(1, inbox.unseenCount)
        assertEquals(false, message.isRead)
        assertEquals("20-Dez-26", message.receivedAt)
        assertEquals("destino@example.org", message.recipients.single().email)
        assertEquals("Remetente", message.senders.single().name)
    }

    @Test
    fun parseReturnsEmptyFolderForEmptyHeaders() {
        val inbox = SOGoInboxParser.parse(
            """{"headers":[],"uids":[],"unseenCount":0,"threaded":0}"""
        )

        assertEquals(emptyList(), inbox.messages)
        assertEquals(emptyList(), inbox.uids)
        assertEquals(0, inbox.unseenCount)
    }

    @Test
    fun parseRejectsTruncatedNonEmptyHeaderRow() {
        assertFailsWith<IllegalArgumentException> {
            SOGoInboxParser.parse("""{"headers":[["uid"],[101]]}""")
        }
    }

    @Test
    fun parseAllowsMessagesWithoutASeparateDateColumn() {
        val inbox = SOGoInboxParser.parse(
            """{"headers":[["to","attachment","flagged","subject","from","unread","priority","relative","size","flags","uid","answered","forwarded"],[[],0,0,"Sem data",[],1,null,"Hoje","1 KB",[],88,0,0]],"uids":[88]}"""
        )

        assertNull(inbox.messages.single().receivedAt)
        assertEquals("Hoje", inbox.messages.single().relativeDate)
    }

    private fun folderJson(
        rows: List<String>,
        uids: String,
        threaded: Int = 0,
        unseenCount: Int = 0
    ): String = buildString {
        append("{\"headers\":[")
        append("[\"to\",\"attachment\",\"flagged\",\"subject\",\"from\",\"unread\",\"priority\",\"date\",\"size\",\"flags\",\"uid\",\"answered\",\"forwarded\"]")
        rows.forEach { append(',').append(it) }
        append("],\"uids\":").append(uids)
        append(",\"threaded\":").append(threaded)
        append(",\"unseenCount\":").append(unseenCount).append('}')
    }

    private fun row(
        uid: Long,
        subject: String = "Assunto $uid",
        date: String = "",
        readValue: Int = 0,
        recipients: String = "[]",
        senders: String = "[]"
    ): String = """[$recipients,0,0,"$subject",$senders,$readValue,null,"$date","1 KB",[],${uid},0,0]"""
}
