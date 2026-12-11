
package com.uerjmail.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.min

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

private fun getImageName(imageUrl: String): String {
    if (imageUrl.startsWith("data:")) return "Imagem"

    return Uri.parse(imageUrl).lastPathSegment
        ?.let(Uri::decode)
        ?.substringBefore('?')
        ?.takeIf { it.isNotBlank() }
        ?: "Imagem"
}

/**
 * ImageView centralizada, com ajuste automático e zoom por pinça.
 */
private class ZoomableImageView(
    context: Context,
    private val onTap: () -> Unit
) : ImageView(context) {

    private val imageMatrix = Matrix()
    private var baseScale = 1f
    private var currentScale = 1f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val nextScale = (currentScale * detector.scaleFactor)
                    .coerceIn(baseScale, baseScale * 5f)

                // Ao retornar ao zoom mínimo, restaura a posição central.
                if (nextScale <= baseScale + 0.001f) {
                    fitImage()
                    return true
                }

                val factor = nextScale / currentScale

                imageMatrix.postScale(
                    factor,
                    factor,
                    detector.focusX,
                    detector.focusY
                )

                currentScale = nextScale
                imageMatrixChanged()
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(event: MotionEvent): Boolean {
                onTap()
                return true
            }
        }
    )

    init {
        scaleType = ScaleType.MATRIX
        setBackgroundColor(Color.BLACK)
        setImageMatrix(imageMatrix)
    }

    fun setImageBitmapCentered(bitmap: android.graphics.Bitmap) {
        setImageBitmap(bitmap)
        post { fitImage() }
    }

    private fun fitImage() {
        val drawable = drawable ?: return
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()

        if (viewWidth <= 0f || viewHeight <= 0f) return

        val drawableWidth = drawable.intrinsicWidth.toFloat()
        val drawableHeight = drawable.intrinsicHeight.toFloat()

        if (drawableWidth <= 0f || drawableHeight <= 0f) return

        baseScale = min(
            viewWidth / drawableWidth,
            viewHeight / drawableHeight
        )

        currentScale = baseScale

        val left = (viewWidth - drawableWidth * baseScale) / 2f
        val top = (viewHeight - drawableHeight * baseScale) / 2f

        imageMatrix.reset()
        imageMatrix.setScale(baseScale, baseScale)
        imageMatrix.postTranslate(left, top)

        imageMatrixChanged()
    }

    private fun imageMatrixChanged() {
        setImageMatrix(imageMatrix)
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitImage()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                dragging = true
            }

            MotionEvent.ACTION_MOVE -> {
                if (dragging && currentScale > baseScale) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY

                    imageMatrix.postTranslate(dx, dy)
                    imageMatrixChanged()
                }

                lastX = event.x
                lastY = event.y
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
            }
        }

        return true
    }
}

@Composable
actual fun HtmlEmailViewer(
    html: String,
    modifier: Modifier
) {
    val selectedImage = remember { mutableStateOf<String?>(null) }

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
                            selectedImage.value = url.toString()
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
                                    selectedImage.value = imageUrl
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

    selectedImage.value?.let { imageUrl ->
        ImagePreviewDialog(
            imageUrl = imageUrl,
            onDismiss = { selectedImage.value = null }
        )
    }
}

@Composable
private fun ImagePreviewDialog(
    imageUrl: String,
    onDismiss: () -> Unit
) {
    val controlsVisible = remember { mutableStateOf(false) }
    val imageName = remember(imageUrl) { getImageName(imageUrl) }

    val localView = androidx.compose.ui.platform.LocalView.current
    val dialogWindow = (localView.parent as? DialogWindowProvider)?.window

    val insetsController = remember(dialogWindow) {
        dialogWindow?.let {
            WindowInsetsControllerCompat(it, it.decorView)
        }
    }

    DisposableEffect(dialogWindow) {
        dialogWindow?.let { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.statusBarColor = Color.BLACK
            window.navigationBarColor = Color.BLACK
            window.decorView.setBackgroundColor(Color.BLACK)
        }

        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(controlsVisible.value) {
        if (controlsVisible.value) {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ComposeColor.Black
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ComposeColor.Black)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        if (imageUrl.startsWith("data:image/")) {
                            val imageData = imageUrl.substringAfter(',')
                            val decoded = runCatching {
                                val bytes = Base64.decode(
                                    imageData,
                                    Base64.DEFAULT
                                )
                                BitmapFactory.decodeByteArray(
                                    bytes,
                                    0,
                                    bytes.size
                                )
                            }.getOrNull()

                            ZoomableImageView(context) {
                                controlsVisible.value = !controlsVisible.value
                            }.apply {
                                if (decoded != null) {
                                    setImageBitmapCentered(decoded)
                                }
                            }
                        } else {
                            WebView(context).apply {
                                setBackgroundColor(Color.BLACK)

                                settings.apply {
                                    javaScriptEnabled = false
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    loadsImagesAutomatically = true
                                    blockNetworkLoads = false
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    setSupportZoom(true)
                                }

                                isVerticalScrollBarEnabled = false
                                isHorizontalScrollBarEnabled = false

                                val detector = GestureDetector(
                                    context,
                                    object : GestureDetector.SimpleOnGestureListener() {
                                        override fun onSingleTapUp(
                                            event: MotionEvent
                                        ): Boolean {
                                            controlsVisible.value =
                                                !controlsVisible.value
                                            return true
                                        }
                                    }
                                )

                                setOnTouchListener { _, event ->
                                    detector.onTouchEvent(event)
                                    false
                                }

                                loadUrl(imageUrl)
                            }
                        }
                    }
                )

                AnimatedVisibility(
                    visible = controlsVisible.value,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                ComposeColor.Black.copy(alpha = 0.72f)
                            )
                            .statusBarsPadding()
                            .padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = AttachmentIcons.Back,
                                contentDescription = "Voltar",
                                tint = ComposeColor.White
                            )
                        }

                        Text(
                            text = imageName,
                            color = ComposeColor.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
