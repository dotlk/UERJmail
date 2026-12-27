
package com.uerjmail.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URI

private fun prepareEmailHtml(
    html: String,
    darkTheme: Boolean,
    relativeResourceBaseUrl: String?
): String {
    val colorScheme = if (darkTheme) "dark" else "light"
    val backgroundColor = if (darkTheme) "#182230" else "#FFFFFF"
    val textColor = if (darkTheme) "#E8EDF4" else "#182230"
    val linkColor = if (darkTheme) "#91BEF5" else "#1557A0"
    val quoteBorderColor = if (darkTheme) "#4B92D0" else "#B4C7DB"
    val quoteBackgroundColor = if (darkTheme) "#202D3B" else "#F5F7FB"
    val quoteTextColor = if (darkTheme) "#B6C2D0" else "#526173"
    val lightBackgroundTextRule = lightBackgroundTextRule(html)
    val responsiveCss = """
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>
            :root {
                color-scheme: $colorScheme;
            }
            html, body {
                width: 100% !important;
                max-width: 100% !important;
                margin: 0 !important;
                padding: 0 !important;
                box-sizing: border-box !important;
                overflow-x: hidden !important;
                background-color: $backgroundColor;
                color: $textColor;
            }
            a {
                color: $linkColor;
            }
            ${if (darkTheme) """
            body, body * {
                color: $textColor !important;
            }
            a, a * {
                color: $linkColor !important;
            }
            """.trimIndent() else ""}
            blockquote,
            blockquote[type="cite"],
            .gmail_quote,
            .yahoo_quoted,
            .protonmail_quote {
                border-left: 3px solid $quoteBorderColor;
                margin: 16px 0;
                padding: 8px 0 8px 14px;
                background-color: $quoteBackgroundColor;
                color: $quoteTextColor !important;
            }
            blockquote *,
            blockquote[type="cite"] *,
            .gmail_quote *,
            .yahoo_quoted *,
            .protonmail_quote * {
                color: $quoteTextColor !important;
            }
            $lightBackgroundTextRule
            img {
                max-width: 100% !important;
                height: auto !important;
                object-fit: contain !important;
                vertical-align: bottom !important;
            }
            table {
                max-width: 100% !important;
                width: 100% !important;
                table-layout: fixed !important;
            }
            th, td {
                max-width: 100% !important;
                overflow-wrap: anywhere !important;
                word-break: break-word !important;
            }
            pre, code {
                white-space: pre-wrap !important;
                overflow-wrap: anywhere !important;
            }
            iframe, video {
                max-width: 100% !important;
            }
        </style>
    """.trimIndent()

    val htmlWithResolvedImages = resolveRelativeImageUrls(
        html = html,
        baseUrl = relativeResourceBaseUrl
    )

    val headRegex = Regex("<head[^>]*>", RegexOption.IGNORE_CASE)
    val headMatch = headRegex.find(htmlWithResolvedImages)

    return if (headMatch != null) {
        htmlWithResolvedImages.replaceRange(
            headMatch.range,
            headMatch.value + responsiveCss
        )
    } else {
        "<html><head>$responsiveCss</head><body>$htmlWithResolvedImages</body></html>"
    }
}

private fun lightBackgroundTextRule(html: String): String {
    val lightColors = linkedSetOf<String>()
    val backgroundColorRegex = Regex(
        """(?i)#(?:[0-9a-f]{8}|[0-9a-f]{6}|[0-9a-f]{4}|[0-9a-f]{3})\b|rgba?\([^)]*\)|\b(?:white|snow|ivory|floralwhite|whitesmoke|lightyellow|lightgray|lightgrey)\b"""
    )
    val attributeRegex = Regex(
        """(?is)\b(?:bgcolor|style)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))"""
    )
    val backgroundPropertyRegex = Regex(
        """(?i)\bbackground(?:-color)?\s*:\s*([^;]+)"""
    )

    for (attributeMatch in attributeRegex.findAll(html)) {
        val attributeValue = attributeMatch.groupValues
            .drop(1)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()

        val candidates = if (attributeMatch.value.contains("style", ignoreCase = true)) {
            backgroundPropertyRegex.findAll(attributeValue)
                .flatMap { backgroundColorRegex.findAll(it.groupValues[1]) }
                .map { it.value }
                .toList()
        } else {
            backgroundColorRegex.findAll(attributeValue).map { it.value }.toList()
        }

        candidates.forEach { colorValue ->
            if (isLightBackgroundColor(colorValue)) {
                lightColors += colorValue.lowercase()
            }
        }
    }

    if (lightColors.isEmpty()) return ""

    val selectors = lightColors.flatMap { color ->
        listOf(
            "[bgcolor=\"$color\" i]",
            "[style*=\"background-color:$color\" i]",
            "[style*=\"background-color: $color\" i]",
            "[style*=\"background:$color\" i]",
            "[style*=\"background: $color\" i]"
        )
    }.joinToString(",\n")

    return "$selectors, $selectors * { color: #182230 !important; }"
}

private fun isLightBackgroundColor(value: String): Boolean {
    val rgbMatch = Regex(
        """(?i)rgba?\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})(?:\s*,\s*([\d.]+))?\s*\)"""
    ).matchEntire(value)

    val color = if (rgbMatch != null) {
        val alpha = rgbMatch.groupValues[4].toFloatOrNull() ?: 1f
        if (alpha < 0.85f) return false

        runCatching {
            Color.rgb(
                rgbMatch.groupValues[1].toInt(),
                rgbMatch.groupValues[2].toInt(),
                rgbMatch.groupValues[3].toInt()
            )
        }.getOrNull() ?: return false
    } else {
        runCatching { Color.parseColor(value) }.getOrNull() ?: return false
    }

    val luminance =
        (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
    return Color.alpha(color) >= 220 && luminance >= 180
}

private fun resolveRelativeImageUrls(html: String, baseUrl: String?): String {
    if (baseUrl.isNullOrBlank()) return html

    val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return html
    val imageTagRegex = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE)
    val sourceAttributeRegex = Regex(
        """(?i)(\b(?:src|unsafe-src)\s*=\s*)(['"])(.*?)\2"""
    )

    return imageTagRegex.replace(html) { imageMatch ->
        sourceAttributeRegex.replace(imageMatch.value) { sourceMatch ->
            val source = sourceMatch.groupValues[3].trim()
            val resolved = runCatching {
                baseUri.resolve(source).toString()
            }.getOrNull() ?: return@replace sourceMatch.value
            val scheme = runCatching { URI(resolved).scheme?.lowercase() }.getOrNull()

            if (scheme !in setOf("http", "https", "data", "cid")) {
                sourceMatch.value
            } else {
                sourceMatch.groupValues[1] +
                    sourceMatch.groupValues[2] +
                    resolved +
                    sourceMatch.groupValues[2]
            }
        }
    }
}

private fun configureWebView(webView: WebView) {
    webView.settings.apply {
        javaScriptEnabled = false
        domStorageEnabled = false
        allowFileAccess = false
        allowContentAccess = false
        blockNetworkLoads = false
        blockNetworkImage = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        loadsImagesAutomatically = true
        useWideViewPort = true
        loadWithOverviewMode = true
    }

    webView.isVerticalScrollBarEnabled = false
    webView.isHorizontalScrollBarEnabled = false
}

private const val EMAIL_HTML_BASE_URL = "https://webmail.uerj.br/"

private fun openExternalLink(context: Context, url: String?) {
    if (url.isNullOrBlank()) return

    val uri = Uri.parse(url)
    val scheme = uri.scheme?.lowercase()

    if (scheme !in setOf("http", "https", "mailto", "tel")) return

    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}

private fun isPreviewableImageUrl(url: String): Boolean {
    val uri = Uri.parse(url)
    return when (uri.scheme?.lowercase()) {
        "http", "https" -> true
        "data" -> url.startsWith("data:image/", ignoreCase = true)
        else -> false
    }
}

private fun requestImageUrl(webView: WebView, onImageSelected: (String) -> Unit) {
    val handler = Handler(Looper.getMainLooper()) { message ->
        message.data?.getString("url")
            ?.takeIf(::isPreviewableImageUrl)
            ?.let(onImageSelected)
        true
    }
    webView.requestImageRef(handler.obtainMessage())
}

@Composable
internal fun EmailWebView(
    html: String,
    darkTheme: Boolean,
    relativeResourceBaseUrl: String?,
    modifier: Modifier,
    onImageSelected: (String) -> Unit
) {
    val contentKey = Triple(html, darkTheme, relativeResourceBaseUrl)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(Color.TRANSPARENT)
                configureWebView(this)

                setOnLongClickListener { false }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        if (request?.isForMainFrame == false) return false

                        val url = request?.url ?: return true

                        openExternalLink(context, url.toString())
                        return true
                    }
                }

                setOnTouchListener { view, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        val webView = view as WebView
                        val hit = webView.hitTestResult

                        when (hit.type) {
                            WebView.HitTestResult.IMAGE_TYPE -> {
                                hit.extra
                                    ?.takeIf(::isPreviewableImageUrl)
                                    ?.let(onImageSelected)
                                return@setOnTouchListener true
                            }

                            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                                requestImageUrl(webView, onImageSelected)
                                return@setOnTouchListener true
                            }
                        }
                    }

                    false
                }

                tag = contentKey

                loadDataWithBaseURL(
                    EMAIL_HTML_BASE_URL,
                    prepareEmailHtml(html, darkTheme, relativeResourceBaseUrl),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        update = { webView ->
            if (webView.tag != contentKey) {
                webView.tag = contentKey

                webView.loadDataWithBaseURL(
                    EMAIL_HTML_BASE_URL,
                    prepareEmailHtml(html, darkTheme, relativeResourceBaseUrl),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }
    )
}
