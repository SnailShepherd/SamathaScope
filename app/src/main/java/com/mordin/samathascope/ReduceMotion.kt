package com.mordin.samathascope

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * True while the system's "remove animations" is on. Read from the animator and transition duration
 * scales (both 0 when the toggle is set); re-read on resume so flipping the system setting mid-app
 * takes effect. Scenes hold still under it (8 December 2026, better-interface review).
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

internal fun readReduceMotion(context: Context): Boolean {
  val resolver = context.contentResolver
  fun scale(name: String) = Settings.Global.getFloat(resolver, name, 1f)
  return scale(Settings.Global.ANIMATOR_DURATION_SCALE) == 0f ||
    scale(Settings.Global.TRANSITION_ANIMATION_SCALE) == 0f
}

@Composable
fun ReduceMotionProvider(content: @Composable () -> Unit) {
  val context = LocalContext.current
  var reduceMotion by remember { mutableStateOf(readReduceMotion(context)) }
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) reduceMotion = readReduceMotion(context)
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
  CompositionLocalProvider(LocalReduceMotion provides reduceMotion, content = content)
}
