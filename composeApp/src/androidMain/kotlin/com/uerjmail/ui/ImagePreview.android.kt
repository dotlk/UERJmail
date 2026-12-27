
package com.uerjmail.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebView
import android.util.Base64
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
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
import androidx.compose.material3.CircularProgressIndicator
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream
import kotlin.math.min

private fun getImageName(imageUrl: String): String {
    if (imageUrl.startsWith("data:")) return "Imagem"

    return Uri.parse(imageUrl).lastPathSegment
        ?.let(Uri::decode)
        ?.substringBefore('?')
        ?.takeIf { it.isNotBlank() }
        ?: "Imagem"
}

/**
 * Exibe a imagem centralizada, com zoom por pinça e movimentação.
 */
private class ZoomableImageView(
    context: android.content.Context,
    private val onTap: () -> Unit
) : ImageView(context) {

    private val imageMatrix = Matrix()
    private var baseScale = 1f
    private var currentScale = 1f
    private var displayedBitmap: android.graphics.Bitmap? = null
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val nextScale = (currentScale * detector.scaleFactor)
                    .coerceIn(baseScale, baseScale * 5f)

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
                clampImagePosition()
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
        if (displayedBitmap === bitmap) return
        displayedBitmap = bitmap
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

    private fun clampImagePosition() {
        val drawable = drawable ?: return
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f) return

        val values = FloatArray(9)
        imageMatrix.getValues(values)
        val scaledWidth = drawable.intrinsicWidth * values[Matrix.MSCALE_X]
        val scaledHeight = drawable.intrinsicHeight * values[Matrix.MSCALE_Y]

        values[Matrix.MTRANS_X] = if (scaledWidth <= viewWidth) {
            (viewWidth - scaledWidth) / 2f
        } else {
            values[Matrix.MTRANS_X].coerceIn(viewWidth - scaledWidth, 0f)
        }
        values[Matrix.MTRANS_Y] = if (scaledHeight <= viewHeight) {
            (viewHeight - scaledHeight) / 2f
        } else {
            values[Matrix.MTRANS_Y].coerceIn(viewHeight - scaledHeight, 0f)
        }
        imageMatrix.setValues(values)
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
                    clampImagePosition()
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
internal fun ImagePreviewDialog(
    imageUrl: String,
    onDismiss: () -> Unit
) {
    val controlsVisible = remember { mutableStateOf(false) }
    val previewImage = remember(imageUrl) { mutableStateOf<PreviewImage?>(null) }
    val isLoadingImage = remember(imageUrl) { mutableStateOf(true) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val imageName = remember(imageUrl) { getImageName(imageUrl) }

    LaunchedEffect(imageUrl) {
        previewImage.value = null
        isLoadingImage.value = true
        previewImage.value = withContext(Dispatchers.IO) {
            decodePreviewImage(context, imageUrl)
        }
        isLoadingImage.value = false
    }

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
                when (val loadedImage = previewImage.value) {
                    is PreviewImage.Raster -> AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { viewContext ->
                            ZoomableImageView(viewContext) {
                                controlsVisible.value = !controlsVisible.value
                            }.apply { setImageBitmapCentered(loadedImage.bitmap) }
                        },
                        update = { imageView ->
                            imageView.setImageBitmapCentered(loadedImage.bitmap)
                        }
                    )

                    is PreviewImage.Svg -> AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { viewContext ->
                            WebView(viewContext).apply {
                                setBackgroundColor(Color.BLACK)
                                settings.apply {
                                    javaScriptEnabled = false
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    blockNetworkLoads = true
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    setSupportZoom(true)
                                }
                                isVerticalScrollBarEnabled = false
                                isHorizontalScrollBarEnabled = false
                                var multiTouchGesture = false
                                val tapDetector = GestureDetector(
                                    viewContext,
                                    object : GestureDetector.SimpleOnGestureListener() {
                                        override fun onDown(event: MotionEvent): Boolean = true

                                        override fun onSingleTapUp(event: MotionEvent): Boolean {
                                            controlsVisible.value = !controlsVisible.value
                                            return true
                                        }
                                    }
                                )
                                setOnTouchListener { _, event ->
                                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                                        multiTouchGesture = false
                                    }
                                    if (
                                        event.pointerCount > 1 ||
                                        event.actionMasked == MotionEvent.ACTION_POINTER_DOWN
                                    ) {
                                        multiTouchGesture = true
                                    }

                                    val tapHandled = tapDetector.onTouchEvent(event)
                                    if (
                                        event.actionMasked == MotionEvent.ACTION_UP ||
                                        event.actionMasked == MotionEvent.ACTION_CANCEL
                                    ) {
                                        val consumeTap = tapHandled && !multiTouchGesture
                                        multiTouchGesture = false
                                        consumeTap
                                    } else {
                                        false
                                    }
                                }
                                loadDataWithBaseURL(
                                    null,
                                    svgPreviewHtml(loadedImage.markup),
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                            }
                        }
                    )

                    null -> Unit
                }

                if (isLoadingImage.value) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = ComposeColor.White
                    )
                } else if (previewImage.value == null) {
                    Text(
                        text = "Não foi possível carregar a imagem.",
                        color = ComposeColor.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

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

private sealed class PreviewImage {
    data class Raster(val bitmap: Bitmap) : PreviewImage()
    data class Svg(val markup: String) : PreviewImage()
}

private data class ImagePayload(
    val bytes: ByteArray,
    val contentType: String
)

private const val MAX_IMAGE_BYTES = 20 * 1024 * 1024
private const val MAX_IMAGE_REDIRECTS = 5
private const val MAX_DECODED_PIXELS = 12_000_000L

private fun decodePreviewImage(context: Context, imageUrl: String): PreviewImage? =
    runCatching {
        val payload = if (imageUrl.startsWith("data:image/", ignoreCase = true)) {
            decodeDataImageUrl(imageUrl)
        } else {
            fetchImagePayload(imageUrl)
        }

        val svgMarkup = payload.takeIf { isSvg(it.contentType, it.bytes) }
            ?.bytes
            ?.toString(Charsets.UTF_8)
        if (svgMarkup != null) return@runCatching PreviewImage.Svg(svgMarkup)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(payload.bytes, 0, payload.bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        val display = context.resources.displayMetrics
        val targetWidth = (display.widthPixels * 5).coerceAtLeast(1)
        val targetHeight = (display.heightPixels * 5).coerceAtLeast(1)
        var sampleSize = 1
        while (
            bounds.outWidth / sampleSize > targetWidth ||
            bounds.outHeight / sampleSize > targetHeight ||
            (bounds.outWidth.toLong() / sampleSize) *
                (bounds.outHeight.toLong() / sampleSize) > MAX_DECODED_PIXELS
        ) {
            require(sampleSize <= (1 shl 29)) { "Image dimensions are too large" }
            sampleSize *= 2
        }

        val bitmap = BitmapFactory.decodeByteArray(
            payload.bytes,
            0,
            payload.bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: return@runCatching null

        PreviewImage.Raster(bitmap)
    }.getOrNull()

private fun decodeDataImageUrl(imageUrl: String): ImagePayload {
    val commaIndex = imageUrl.indexOf(',')
    require(commaIndex >= 0) { "Malformed data image URL" }
    val metadata = imageUrl.substring(5, commaIndex)
    val encodedData = imageUrl.substring(commaIndex + 1)
    val isBase64 = metadata.contains(";base64", ignoreCase = true)
    val maxEncodedLength = if (isBase64) {
        (MAX_IMAGE_BYTES * 4L / 3L + 8L).toInt()
    } else {
        MAX_IMAGE_BYTES * 3
    }
    require(encodedData.length <= maxEncodedLength) { "Image is too large" }

    val bytes = if (isBase64) {
        Base64.decode(encodedData, Base64.DEFAULT)
    } else {
        Uri.decode(encodedData).toByteArray(Charsets.UTF_8)
    }
    require(bytes.size <= MAX_IMAGE_BYTES) { "Image is too large" }
    return ImagePayload(bytes, metadata.substringBefore(';').lowercase())
}

private fun fetchImagePayload(imageUrl: String): ImagePayload {
    var currentUrl = URL(imageUrl)
    val originalHost = currentUrl.host
    require(currentUrl.protocol == "http" || currentUrl.protocol == "https")

    repeat(MAX_IMAGE_REDIRECTS + 1) { redirectCount ->
        require(currentUrl.protocol == "http" || currentUrl.protocol == "https")
        val connection = currentUrl.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "image/*")
            if (currentUrl.host.equals(originalHost, ignoreCase = true)) {
                CookieManager.getInstance().getCookie(currentUrl.toString())
                    ?.takeIf { it.isNotBlank() }
                    ?.let { connection.setRequestProperty("Cookie", it) }
            }

            val statusCode = connection.responseCode
            if (statusCode in setOf(301, 302, 303, 307, 308)) {
                require(redirectCount < MAX_IMAGE_REDIRECTS) { "Too many image redirects" }
                val location = connection.getHeaderField("Location")
                    ?: error("Image redirect is missing a target")
                currentUrl = URL(currentUrl, location)
                return@repeat
            }

            require(statusCode in 200..299) { "Image request failed: HTTP $statusCode" }
            val contentLength = connection.contentLengthLong
            require(contentLength <= MAX_IMAGE_BYTES) { "Image is too large" }
            val contentType = connection.contentType.orEmpty()
                .substringBefore(';')
                .trim()
                .lowercase()
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var totalBytes = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    totalBytes += read
                    require(totalBytes <= MAX_IMAGE_BYTES) { "Image is too large" }
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            return ImagePayload(bytes, contentType)
        } finally {
            connection.disconnect()
        }
    }

    error("Too many image redirects")
}

private fun isSvg(contentType: String, bytes: ByteArray): Boolean {
    if (contentType.equals("image/svg+xml", ignoreCase = true)) return true
    val prefix = bytes.take(2048).toByteArray().toString(Charsets.UTF_8)
        .trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    return prefix.startsWith("<svg", ignoreCase = true) ||
        (prefix.startsWith("<?xml", ignoreCase = true) &&
            prefix.contains("<svg", ignoreCase = true))
}

private fun svgPreviewHtml(markup: String): String = """
    <!doctype html>
    <html>
      <head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes">
        <style>
          html, body { margin: 0; width: 100%; height: 100%; overflow: hidden; background: #000; }
          body { display: flex; align-items: center; justify-content: center; }
          svg { display: block; max-width: 100vw; max-height: 100vh; width: auto; height: auto; }
        </style>
      </head>
      <body>$markup</body>
    </html>
""".trimIndent()
