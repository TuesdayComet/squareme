package com.morvel.squareme

import android.app.ActivityOptions
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.delay
import kotlin.math.abs

private const val DIRECTION = -1f // Set to 1f if the rotation direction looks reversed.

// Animation durations (milliseconds)
private const val TILE_EXIT_MS = 450 // exit rotation of one tile
private const val TILE_ENTER_MS = 500 // enter rotation of one tile
private const val TAPPED_DELAY_MS = 150L // how long the tapped tile waits before leaving
private const val LAUNCH_DELAY_MS = TAPPED_DELAY_MS + TILE_EXIT_MS // when the app is launched

internal enum class TurnstilePhase { IDLE, EXIT, ENTER }

internal object Turnstile {
    var phase by mutableStateOf(TurnstilePhase.IDLE)
    var selected: String? = null
        private set
    private var pending: Intent? = null

    /** Animates the tiles out, then launches the app. */
    fun open(id: String, intent: Intent) {
        if (phase == TurnstilePhase.EXIT) return
        selected = id
        pending = intent
        phase = TurnstilePhase.EXIT
    }

    fun onResume() {
        if (phase == TurnstilePhase.EXIT && pending == null) phase = TurnstilePhase.ENTER
    }

    fun takePending(): Intent? = pending.also { pending = null }
}

/** Call once on the home screen: handles the launch and phase changes. */
@Composable
internal fun TurnstileEffect() {
    val context = LocalContext.current
    LaunchedEffect(Turnstile.phase) {
        when (Turnstile.phase) {
            TurnstilePhase.EXIT -> {
                delay(LAUNCH_DELAY_MS)
                Turnstile.takePending()?.let { intent ->
                    val options = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
                    context.launchSafely(intent, options = options)
                }
                // Don't leave the tiles invisible if the app didn't open.
                delay(1500)
                val lifecycle = (context as? ComponentActivity)?.lifecycle
                if (lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != false) {
                    Turnstile.phase = TurnstilePhase.ENTER
                }
            }
            TurnstilePhase.ENTER -> {
                delay(TILE_ENTER_MS + 220L)
                Turnstile.phase = TurnstilePhase.IDLE
            }
            TurnstilePhase.IDLE -> Unit
        }
    }
}

@Composable
internal fun Modifier.turnstile(id: String): Modifier {
    val progress = remember { Animatable(0f) } // 0: in place
    val position = remember { mutableStateOf(Offset.Zero) }
    val metrics = LocalContext.current.resources.displayMetrics

    LaunchedEffect(Turnstile.phase) {
        val x = (position.value.x / metrics.widthPixels).coerceIn(0f, 1f)
        val y = (position.value.y / metrics.heightPixels).coerceIn(0f, 1f)
        val order = ((1f - x) * 100 + (1f - y) * 80).toLong()
        when (Turnstile.phase) {
            TurnstilePhase.EXIT -> {
                delay(if (Turnstile.selected == id) TAPPED_DELAY_MS else order / 2)
                progress.animateTo(1f, tween(TILE_EXIT_MS, easing = FastOutLinearInEasing))
            }
            TurnstilePhase.ENTER -> {
                progress.snapTo(-1f)
                delay(order)
                progress.animateTo(0f, tween(TILE_ENTER_MS, easing = LinearOutSlowInEasing))
            }
            TurnstilePhase.IDLE -> progress.snapTo(0f)
        }
    }

    return this
        .onGloballyPositioned { position.value = it.positionInWindow() }
        .graphicsLayer {
            val width = size.width.coerceAtLeast(1f)
            transformOrigin = TransformOrigin(-position.value.x / width, 0.5f)
            cameraDistance = 12f * density
            rotationY = progress.value * 80f * DIRECTION
            alpha = 1f - abs(progress.value)
        }
}
