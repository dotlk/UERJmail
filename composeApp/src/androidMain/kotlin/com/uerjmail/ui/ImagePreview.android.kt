
package com.uerjmail.ui

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.webkit.WebView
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
internal fun ImagePreviewDialog(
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
