
package com.uerjmail.data.parser

import com.uerjmail.domain.model.EmailAddress
import com.uerjmail.domain.model.EmailDetails
import com.uerjmail.domain.model.EmailPart
import kotlinx.serialization.json.*

object SOGoEmailParser {

    fun parse(json: String): EmailDetails {
        val root = Json.parseToJsonElement(json).jsonObject

        return EmailDetails(
            from = parseAddresses(root["from"]),
            to = parseAddresses(root["to"]),
            replyTo = parseAddresses(root["reply-to"]),
            subject = root.stringValue("subject"),
            date = root.stringValue("date"),
            isRead = root.intValue("isRead") == 1,
            isDraft = root.intValue("isDraft") == 1,
            shouldAskReceipt = root.intValue("shouldAskReceipt") == 1,
            parts = parseParts(root["parts"])
        )
    }

    private fun parseAddresses(element: JsonElement?): List<EmailAddress> {
        val array = element as? JsonArray ?: return emptyList()

        return array.mapNotNull { item ->
            val address = item as? JsonObject ?: return@mapNotNull null
            val email = address.stringValue("email")

            if (email.isBlank()) {
                return@mapNotNull null
            }

            EmailAddress(
                name = address["name"]?.jsonPrimitive?.contentOrNull,
                email = email
            )
        }
    }

    private fun parseParts(element: JsonElement?): EmailPart? {
        return when (element) {
            is JsonArray -> EmailPart(
                children = element.map { parsePart(it) }
            )

            is JsonObject -> parsePart(element)

            else -> null
        }
    }

    private fun parsePart(element: JsonElement): EmailPart {
        val obj = element as? JsonObject
            ?: return EmailPart()

        val contentElement = obj["content"]

        val children = (contentElement as? JsonArray)?.map {
            parsePart(it)
        } ?: emptyList()

        val textContent = if (
            contentElement is JsonPrimitive &&
            contentElement.isString
        ) {
            contentElement.content
        } else {
            null
        }

        return EmailPart(
            contentType = obj.stringValue("contentType")
                .ifBlank { null },
            type = obj.stringValue("type")
                .ifBlank { null },
            content = textContent,
            filename = obj.stringValue("filename")
                .ifBlank { null },
            size = obj.stringValue("size")
                .ifBlank { null },
            extension = obj.stringValue("extension")
                .ifBlank { null },
            downloadUrl = obj.stringValue("downloadURL")
                .ifBlank { null },
            viewUrl = obj.stringValue("viewURL")
                .ifBlank { null },
            preferredPart = obj.stringValue("preferredPart")
                .ifBlank { null },
            children = children
        )
    }

    private fun JsonObject.stringValue(key: String): String {
        return this[key]?.jsonPrimitive?.contentOrNull ?: ""
    }

    private fun JsonObject.intValue(key: String): Int {
        return this[key]?.jsonPrimitive?.intOrNull ?: 0
    }
}
