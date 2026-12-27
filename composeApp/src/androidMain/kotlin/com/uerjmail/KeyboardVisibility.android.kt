package com.uerjmail

import android.graphics.Rect
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView

@Composable
actual fun rememberKeyboardVisible(): Boolean {
    val view = LocalView.current
    var keyboardVisible by remember(view) { mutableStateOf(false) }

    DisposableEffect(view) {
        val visibleFrame = Rect()
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            view.getWindowVisibleDisplayFrame(visibleFrame)
            val screenHeight = view.resources.displayMetrics.heightPixels
            if (screenHeight > 0 && visibleFrame.bottom > 0) {
                val obscuredHeight = screenHeight - visibleFrame.bottom
                keyboardVisible = obscuredHeight > screenHeight * 0.18f
            }
        }

        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        listener.onGlobalLayout()

        onDispose {
            val observer = view.viewTreeObserver
            if (observer.isAlive) observer.removeOnGlobalLayoutListener(listener)
        }
    }

    return keyboardVisible
}
