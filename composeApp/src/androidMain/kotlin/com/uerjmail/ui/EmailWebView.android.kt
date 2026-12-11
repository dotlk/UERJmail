
package com.uerjmail.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private fun prepareEmailHtml(html: String): String {
    val responsiveCss = """
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>
            html, body {
                width: 100% !important;
                max-width: 100% !important;
                margin: 0 !important;
                padding: 0 !important;
                box-sizing: border-box !important;
                overflow-x: hidden !important;
            }
            img {
                max-width: 100% !important;
                height: auto !important;
                object-fit: contain !important;
                vertical-align: bottom !important;
            }
            table {
                max-width: 100% !important;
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

    val headRegex = Regex("<head[^>]*>", RegexOption.IGNORE_CASE)
    val headMatch = headRegex.find(html)

    return if (headMatch != null) {
        html.replaceRange(headMatch.range, headMatch.value + responsiveCss)
    } else {
        "<html><head>$responsiveCss</head><body>$html</body></html>"
    }
}

private fun configureWebView(webView: WebView) {
    webView.settings.apply {
        javaScriptEnabled = false
        domStorageEnabled = false
        allowFileAccess = false
        allowContentAccess = false
        blockNetworkLoads = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        loadsImagesAutomatically = true
        useWideViewPort = true
        loadWithOverviewMode = true
    }

    webView.isVerticalScrollBarEnabled = false
    webView.isHorizontalScrollBarEnabled = false
}

private fun openExternalLink(context: Context, url: String?) {
    if (url.isNullOrBlank()) return

    val uri = Uri.parse(url)
    val scheme = uri.scheme?.lowercase()

    if (scheme !in setOf("http", "https", "mailto", "tel")) return

    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}

@Composable
internal fun EmailWebView(
    html: String,
    modifier: Modifier,
    onImageSelected: (String) -> Unit
) {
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
                        val url = request?.url ?: return true

                        if (
                            url.scheme == "data" &&
                            url.toString().startsWith("data:image/")
                        ) {
                            onImageSelected(url.toString())
                            return true
                        }

                        openExternalLink(context, url.toString())
                        return true
                    }
                }

                setOnTouchListener { view, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        val hit = (view as WebView).hitTestResult

                        if (
                            hit.type == WebView.HitTestResult.IMAGE_TYPE ||
                            hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE
                        ) {
                            hit.extra?.let { imageUrl ->
                                if (
                                    imageUrl.startsWith("http://") ||
                                    imageUrl.startsWith("https://") ||
                                    imageUrl.startsWith("data:image/")
                                ) {
                                    onImageSelected(imageUrl)
                                }
                            }
                        }
                    }

                    false
                }

                tag = html

                loadDataWithBaseURL(
                    null,
                    prepareEmailHtml(html),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        update = { webView ->
            if (webView.tag != html) {
                webView.tag = html

                webView.loadDataWithBaseURL(
                    null,
                    prepareEmailHtml(html),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }
    )
}
