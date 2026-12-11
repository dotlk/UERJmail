package com.uerjmail.ui

internal object ExternalImageLoader {

    fun enableExternalImages(html: String): String {
        val imageRegex = Regex(
            """(<img\b[^>]*?)\sunsafe-src\s*=""",
            RegexOption.IGNORE_CASE
        )

        return imageRegex.replace(html) { match ->
            "${match.groupValues[1]} src="
        }
    }
}