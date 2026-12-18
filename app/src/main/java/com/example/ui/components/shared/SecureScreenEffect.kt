package com.example.ui.components.shared

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

private object SecureWindowFlagRegistry {
    private val activeConsumersByWindow = WeakHashMap<Window, Int>()

    fun acquire(activity: Activity?, window: Window?) {
        if (window == null) return
        val nextCount = synchronized(activeConsumersByWindow) {
            val prev = activeConsumersByWindow[window] ?: 0
            val next = prev + 1
            activeConsumersByWindow[window] = next
            next
        }
        if (nextCount >= 1) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity?.setRecentsScreenshotEnabled(false)
            }
        }
    }

    fun release(activity: Activity?, window: Window?) {
        if (window == null) return
        val remaining = synchronized(activeConsumersByWindow) {
            val prev = activeConsumersByWindow[window] ?: 0
            val next = (prev - 1).coerceAtLeast(0)
            if (next == 0) {
                activeConsumersByWindow.remove(window)
            } else {
                activeConsumersByWindow[window] = next
            }
            next
        }
        if (remaining == 0) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity?.setRecentsScreenshotEnabled(true)
            }
        }
    }
}

private tailrec fun Context.findSecureHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findSecureHostActivity()
    else -> null
}

@Composable
fun SecureScreenEffect(enabled: Boolean = true) {
    val context = LocalContext.current
    val activity = remember(context) { context.findSecureHostActivity() }
    val window = activity?.window

    DisposableEffect(activity, window, enabled) {
        if (enabled) {
            SecureWindowFlagRegistry.acquire(activity, window)
        }
        onDispose {
            if (enabled) {
                SecureWindowFlagRegistry.release(activity, window)
            }
        }
    }
}
