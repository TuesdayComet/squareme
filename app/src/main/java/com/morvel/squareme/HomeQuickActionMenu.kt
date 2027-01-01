package com.morvel.squareme

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun HomeQuickActionMenu(
    visible: Boolean,
    layoutLocked: Boolean,
    accent: Brush,
    onToggleLock: () -> Unit,
    onWallpaper: () -> Unit,
    onSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(enabled = visible, onBack = onDismiss)
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (visible) 260 else 220),
        label = "home-quick-menu"
    )
    if (progress > 0f) {
        // Use a separate dialog window so the quick menu is always rendered above
        // every home-screen layer, with the platform dim applied behind it too.
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        translationY = size.height * (1f - progress)
                        alpha = progress
                    }
            ) {
                // A strong scrim makes the quick-action layer clearly distinct from the home.
                Box(
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f))
                        .clickable(onClick = onDismiss)
                )
                Column(
                    Modifier.fillMaxSize()
                        .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HomeQuickActionButton(
                            modifier = Modifier.weight(1f).aspectRatio(1f),
                            icon = if (layoutLocked) "🔒" else "▦",
                            label = stringResource(if (layoutLocked) R.string.home_menu_locked else R.string.home_menu_free),
                            accent = accent,
                            onClick = onToggleLock
                        )
                        HomeQuickActionButton(
                            modifier = Modifier.weight(1f).aspectRatio(1f),
                            icon = "▧",
                            label = stringResource(R.string.home_menu_wallpaper),
                            accent = accent,
                            onClick = onWallpaper
                        )
                        HomeQuickActionButton(
                            modifier = Modifier.weight(1f).aspectRatio(1f),
                            icon = "⚙",
                            label = stringResource(R.string.home_menu_settings),
                            accent = accent,
                            onClick = onSettings
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeQuickActionButton(
    modifier: Modifier,
    icon: String,
    label: String,
    accent: Brush,
    onClick: () -> Unit
) {
    Box(
        modifier.background(accent, RectangleShape)
            .border(1.dp, Color.White.copy(alpha = 0.58f), RectangleShape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(icon, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Normal)
            Spacer(Modifier.size(5.dp))
            Text(
                label,
                color = Color.White,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}
