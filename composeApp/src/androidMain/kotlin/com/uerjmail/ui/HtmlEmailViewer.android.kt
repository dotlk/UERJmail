
package com.uerjmail.ui

import android.content.Context
import android.graphics.Color
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private class FullHeightWebView(
    context: Context
) : WebView(context) {

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int
    ) {
        val contentHeightPx = (contentHeight * scale).toInt()

        if (contentHeightPx > 0) {
            super.onMeasure(
                widthMeasureSpec,
                MeasureSpec.makeMeasureSpec(
                    contentHeightPx,
                    MeasureSpec.EXACTLY
                )
            )
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(false)
        return false
    }

    fun refreshContentMeasurement() {
        post {
            requestLayout()
            invalidate()
        }
    }
}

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
        html.replaceRange(
            headMatch.range,
            headMatch.value + responsiveCss
        )
    } else {
        "<html><head>$responsiveCss</head><body>$html</body></html>"
    }
}

@Composable
actual fun HtmlEmailViewer(
    html: String,
    modifier: Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            FullHeightWebView(context).apply {
                setBackgroundColor(Color.TRANSPARENT)

                settings.apply {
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

                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        return true
                    }

                    override fun onPageFinished(
                        view: WebView?,
                        url: String?
                    ) {
                        super.onPageFinished(view, url)

                        val webView = view as? FullHeightWebView
                            ?: return

                        webView.refreshContentMeasurement()

                        webView.postDelayed({
                            webView.refreshContentMeasurement()
                        }, 300)

                        webView.postDelayed({
                            webView.refreshContentMeasurement()
                        }, 1000)
                    }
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
