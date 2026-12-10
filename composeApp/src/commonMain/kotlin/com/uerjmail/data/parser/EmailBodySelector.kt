
package com.uerjmail.data.parser

import com.uerjmail.domain.model.EmailPart

object EmailBodySelector {

    data class EmailBody(
        val content: String,
        val contentType: String
    )

    fun select(parts: EmailPart?): EmailBody? {
        if (parts == null) return null

        val allParts = flatten(parts)

        val htmlParts = allParts.filter {
            it.contentType.equals("text/html", ignoreCase = true) &&
                !it.content.isNullOrBlank()
        }

        val plainParts = allParts.filter {
            it.contentType.equals("text/plain", ignoreCase = true) &&
                !it.content.isNullOrBlank()
        }

        val preferredType = findPreferredType(parts)

        val selected = when (preferredType) {
            "text/plain" -> plainParts.firstOrNull()
                ?: htmlParts.firstOrNull()

            else -> htmlParts.firstOrNull()
                ?: plainParts.firstOrNull()
        } ?: return null

        return EmailBody(
            content = selected.content!!,
            contentType = selected.contentType!!
        )
    }

    private fun flatten(part: EmailPart): List<EmailPart> {
        return listOf(part) + part.children.flatMap {
            flatten(it)
        }
    }

    private fun findPreferredType(part: EmailPart): String? {
        if (part.preferredPart != null) {
            return part.preferredPart
        }

        return part.children.firstNotNullOfOrNull {
            findPreferredType(it)
        }
    }
}
