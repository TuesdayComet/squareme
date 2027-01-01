package com.morvel.squareme

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opens the existing wallpaper choices directly over the home screen. */
@Composable
internal fun HomeWallpaperPicker(
    visible: Boolean,
    appearance: AppearanceState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wallpaperFileName = if (appearance.isLiquidGlass) "liquid_glass_background.jpg" else "launcher_background.jpg"
    var hasCustomPhoto by remember(appearance.mode) { mutableStateOf(false) }
    var pendingWallpaperUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(appearance.photoVersion, appearance.mode) {
        hasCustomPhoto = withContext(Dispatchers.IO) {
            LauncherPhoto.hasCustomPhoto(context, wallpaperFileName)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingWallpaperUri = uri
    }

    if (visible) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth(0.90f)
                        .widthIn(max = 560.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF17191F))
                        .clickable(onClick = {})
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        stringResource(R.string.photo_choose),
                        color = Color.White,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        stringResource(R.string.photo_choose_description),
                        color = Color.LightGray,
                        fontSize = 13.sp
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(builtInWallpapers, key = { it.key }) { wallpaper ->
                            val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                                initialValue = null,
                                key1 = wallpaper.assetName
                            ) {
                                value = LauncherPhoto.loadThumbnail(context, wallpaper.assetName)
                            }
                            val active = !hasCustomPhoto && appearance.activeWallpaperKey == wallpaper.key
                            Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF252A34))
                                    .border(
                                        if (active) 2.dp else 1.dp,
                                        if (active) Color(0xFF55B9FF) else Color.White.copy(alpha = 0.12f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        LauncherPhoto.remove(context, wallpaperFileName)
                                        hasCustomPhoto = false
                                        if (appearance.isLiquidGlass) {
                                            appearance.selectLiquidGlassWallpaper(wallpaper.key)
                                        } else {
                                            appearance.selectBuiltInWallpaper(wallpaper.key)
                                        }
                                        onDismiss()
                                    }
                                    .padding(6.dp)
                            ) {
                                val previewBitmap = bitmap
                                if (previewBitmap != null) {
                                    Image(
                                        previewBitmap,
                                        contentDescription = context.getString(wallpaper.titleRes),
                                        modifier = Modifier.fillMaxWidth().height(112.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        Modifier.fillMaxWidth().height(112.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF1C2028))
                                    )
                                }
                                Text(
                                    stringResource(wallpaper.titleRes),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 7.dp, start = 3.dp, bottom = 3.dp)
                                )
                                if (active) {
                                    Text(
                                        stringResource(R.string.selected),
                                        color = Color(0xFF55B9FF),
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(start = 3.dp, bottom = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF252A34))
                            .clickable {
                                onDismiss()
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(stringResource(R.string.upload_from_gallery), color = Color.White, fontSize = 15.sp)
                        Spacer(Modifier.height(3.dp))
                        Text(stringResource(R.string.choose_own_photo), color = Color.LightGray, fontSize = 12.sp)
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(R.string.close), color = Color.White)
                    }
                }
            }
        }
    }

    pendingWallpaperUri?.let { uri ->
        WallpaperCropDialog(
            uri = uri,
            onDismiss = { pendingWallpaperUri = null },
            panoramic = false,
            onConfirm = { left, top, right, bottom ->
                pendingWallpaperUri = null
                scope.launch {
                    val ok = LauncherPhoto.importCropped(
                        context, uri, left, top, right, bottom, wallpaperFileName
                    )
                    if (ok) {
                        appearance.reloadPhoto()
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.photo_upload_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        )
    }
}
