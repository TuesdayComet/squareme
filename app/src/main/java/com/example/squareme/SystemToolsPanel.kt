package com.example.squareme

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import java.util.Locale

private data class SystemTool(val title: String, val app: LaunchableApp)

private fun findSystemTools(apps: List<LaunchableApp>): List<SystemTool> = listOf(
    "Calculator" to listOf("hesap makinesi", "calculator", "kalkulator"),
    "Files" to listOf("dosyalar", "dosyalarım", "files", "file manager", "documentsui"),
    "Clock" to listOf("saat", "clock", "deskclock"),
    "Calendar" to listOf("takvim", "calendar"),
    "Camera" to listOf("kamera", "camera"),
    "Settings" to listOf("ayarlar", "settings")
).mapNotNull { (title, terms) ->
    apps.firstOrNull { app ->
        val label = app.label.lowercase(Locale.ROOT)
        val packageName = app.packageName.lowercase(Locale.ROOT)
        terms.any { term -> label.contains(term) || packageName.contains(term) }
    }?.let { SystemTool(title, it) }
}

@Composable
internal fun SystemToolsRail(
    apps: List<LaunchableApp>,
    tileBackground: TileBackgroundOption,
    progress: Float,
    onDismiss: () -> Unit,
    onLaunch: (LaunchableApp) -> Unit
) {
    val tools = remember(apps) { findSystemTools(apps) }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.50f * progress))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
    ) {
        val gridCell = ((maxWidth - 36.dp - 40.dp) / 6).coerceAtLeast(1.dp)
        val desiredTileSize = gridCell * 2 + 8.dp
        val fitTileSize = ((maxHeight - 56.dp - 8.dp * (tools.size - 1).coerceAtLeast(0)) / tools.size.coerceAtLeast(1)).coerceAtLeast(0.dp)
        val tileSize = minOf(desiredTileSize, fitTileSize)
        Column(
            Modifier.align(Alignment.CenterEnd).offset(x = tileSize * (1f - progress))
                .padding(end = 18.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            tools.forEach { tool ->
                val bitmap = remember(tool.app.packageName, tool.app.icon) { tool.app.icon.toBitmap(72, 72).asImageBitmap() }
                Box(
                    Modifier.size(tileSize).clip(RoundedCornerShape(3.dp)).background(tileBackground.brush)
                        .clickable { onLaunch(tool.app) },
                    contentAlignment = Alignment.Center
                ) {
                    Image(bitmap, contentDescription = tool.title, modifier = Modifier.size(tileSize * 0.42f), contentScale = ContentScale.Fit)
                }
            }
        }
    }
}

@Composable
internal fun WebSearchOverlay(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    val search = {
        val text = query.trim()
        if (text.isNotEmpty()) {
            try {
                context.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text))
                keyboardController?.hide()
                onDismiss()
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "No web search app found", Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(120)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.fillMaxWidth(0.92f).height(76.dp)
                    .clickable { focusRequester.requestFocus(); keyboardController?.show() }
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) androidx.compose.material3.Text("Search the web", color = Color.LightGray, fontSize = 30.sp)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    textStyle = TextStyle(color = Color.White, fontSize = 30.sp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() })
                )
            }
        }
    }
}
