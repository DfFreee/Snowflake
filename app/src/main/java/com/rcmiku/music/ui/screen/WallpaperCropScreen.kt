package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.WallpaperCropMath
import com.rcmiku.music.appearance.WallpaperRepository
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Interactive full-screen wallpaper cropper supporting landscape (16:9/21:9),
 * portrait, and square images with single-finger pan, pinch-to-zoom, and rule-of-thirds overlay.
 */
@Composable
fun WallpaperCropScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by AppearanceRepository.observe(context).collectAsState(initial = AppearanceSettings())

    var sourceBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var imageWidth by remember { mutableStateOf(0) }
    var imageHeight by remember { mutableStateOf(0) }
    var isApplying by remember { mutableStateOf(false) }

    var userZoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        val decoded = withContext(Dispatchers.IO) {
            val file = WallpaperRepository.sourceFile(context)
            if (file.isFile) BitmapFactory.decodeFile(file.absolutePath) else null
        }
        if (decoded == null) {
            Toast.makeText(context, "未找到待裁剪图片", Toast.LENGTH_SHORT).show()
            navController.navigateUp()
        } else {
            imageWidth = decoded.width
            imageHeight = decoded.height
            sourceBitmap = decoded.asImageBitmap()
        }
    }

    val config = LocalConfiguration.current
    val portraitRatio = remember(config) {
        val w = minOf(config.screenWidthDp, config.screenHeightDp).coerceAtLeast(1)
        val h = maxOf(config.screenWidthDp, config.screenHeightDp).coerceAtLeast(1)
        w.toFloat() / h.toFloat()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val bmp = sourceBitmap
        if (bmp == null || imageWidth <= 0 || imageHeight <= 0) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val containerW = with(density) { maxWidth.toPx() }
                val containerH = with(density) { maxHeight.toPx() }

                // Compute centered portrait crop frame matching device aspect ratio
                val maxFrameW = containerW * 0.86f
                val maxFrameH = containerH * 0.72f
                val (frameW, frameH) = remember(maxFrameW, maxFrameH, portraitRatio) {
                    if (maxFrameW / maxFrameH > portraitRatio) {
                        (maxFrameH * portraitRatio) to maxFrameH
                    } else {
                        maxFrameW to (maxFrameW / portraitRatio)
                    }
                }
                val frameLeft = (containerW - frameW) * 0.5f
                val frameTop = (containerH - frameH) * 0.46f

                val totalScale = WallpaperCropMath.baseCoverScale(
                    imageWidth.toFloat(),
                    imageHeight.toFloat(),
                    frameW,
                    frameH
                ) * WallpaperCropMath.clampUserZoom(userZoom)

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(imageWidth, imageHeight, frameW, frameH) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextZoom = WallpaperCropMath.clampUserZoom(userZoom * zoom)
                                val (clampedX, clampedY) = WallpaperCropMath.clampPan(
                                    offsetX = offsetX + pan.x,
                                    offsetY = offsetY + pan.y,
                                    imageWidth = imageWidth.toFloat(),
                                    imageHeight = imageHeight.toFloat(),
                                    frameWidth = frameW,
                                    frameHeight = frameH,
                                    userZoom = nextZoom
                                )
                                userZoom = nextZoom
                                offsetX = clampedX
                                offsetY = clampedY
                            }
                        }
                ) {
                    val drawnW = imageWidth * totalScale
                    val drawnH = imageHeight * totalScale
                    val frameCenterX = frameLeft + frameW * 0.5f
                    val frameCenterY = frameTop + frameH * 0.5f
                    val imgLeft = frameCenterX - drawnW * 0.5f + offsetX
                    val imgTop = frameCenterY - drawnH * 0.5f + offsetY

                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt()),
                        dstSize = IntSize(drawnW.roundToInt().coerceAtLeast(1), drawnH.roundToInt().coerceAtLeast(1))
                    )

                    // Dimmed mask outside crop box
                    val maskColor = Color.Black.copy(alpha = 0.62f)
                    drawRect(color = maskColor, size = Size(size.width, frameTop))
                    drawRect(
                        color = maskColor,
                        topLeft = Offset(0f, frameTop + frameH),
                        size = Size(size.width, (size.height - (frameTop + frameH)).coerceAtLeast(0f))
                    )
                    drawRect(
                        color = maskColor,
                        topLeft = Offset(0f, frameTop),
                        size = Size(frameLeft, frameH)
                    )
                    drawRect(
                        color = maskColor,
                        topLeft = Offset(frameLeft + frameW, frameTop),
                        size = Size((size.width - (frameLeft + frameW)).coerceAtLeast(0f), frameH)
                    )

                    // Rule-of-thirds grid inside frame
                    val gridColor = Color.White.copy(alpha = 0.35f)
                    for (i in 1..2) {
                        val gx = frameLeft + frameW * (i / 3f)
                        val gy = frameTop + frameH * (i / 3f)
                        drawLine(gridColor, Offset(gx, frameTop), Offset(gx, frameTop + frameH), strokeWidth = 1.dp.toPx())
                        drawLine(gridColor, Offset(frameLeft, gy), Offset(frameLeft + frameW, gy), strokeWidth = 1.dp.toPx())
                    }

                    // Crisp frame outline
                    val frameRect = Rect(frameLeft, frameTop, frameLeft + frameW, frameTop + frameH)
                    drawRect(
                        color = Color.White.copy(alpha = 0.9f),
                        topLeft = frameRect.topLeft,
                        size = frameRect.size,
                        style = Stroke(width = 1.5.dp.toPx()),
                        blendMode = BlendMode.SrcOver
                    )
                }

                // Top header hint
                SnowflakeGlassSurface(
                    shape = CircleShape,
                    tintColor = Color(0xFF0E1726),
                    opacityOverride = 0.45f,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 12.dp)
                ) {
                    Text(
                        text = "单指拖动取景 · 双指捏合缩放",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                // Bottom glass action bar
                SnowflakeGlassSurface(
                    shape = CircleShape,
                    tintColor = Color(0xFF0E1726),
                    opacityOverride = 0.50f,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { navController.navigateUp() },
                            enabled = !isApplying
                        ) {
                            Text("取消", color = Color.White)
                        }
                        SnowflakeSecondaryButton(
                            onClick = {
                                userZoom = 1f
                                offsetX = 0f
                                offsetY = 0f
                            },
                            enabled = !isApplying
                        ) {
                            Text("重置", color = Color.White)
                        }
                        Button(
                            onClick = {
                                isApplying = true
                                scope.launch {
                                    WallpaperRepository.applyCroppedWallpaper(
                                        context = context,
                                        frameWidth = frameW,
                                        frameHeight = frameH,
                                        userZoom = userZoom,
                                        offsetX = offsetX,
                                        offsetY = offsetY,
                                        wallpaperBlurDp = settings.wallpaperBlurDp,
                                        glassBlurDp = settings.glassBlurDp
                                    ).onSuccess {
                                        Toast.makeText(context, "壁纸已裁剪并应用", Toast.LENGTH_SHORT).show()
                                        navController.navigateUp()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "应用壁纸失败：${err.message}", Toast.LENGTH_SHORT).show()
                                        isApplying = false
                                    }
                                }
                            },
                            enabled = !isApplying
                        ) {
                            if (isApplying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text("应用壁纸", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
