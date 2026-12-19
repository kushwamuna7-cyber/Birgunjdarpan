package com.example

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.ui.theme.*
import com.google.common.collect.ImmutableList
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VideoExportErrorDetails(
    val errorName: String,
    val errorCode: Int,
    val message: String,
    val cause: String?
)

fun createNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            "video_export_channel",
            "Video Export",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Progress notifications for video export"
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }
}

fun updateExportNotification(context: Context, progress: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    val notification = NotificationCompat.Builder(context, "video_export_channel")
        .setContentTitle("Exporting Video")
        .setContentText("$progress%")
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setProgress(100, progress, false)
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()
    NotificationManagerCompat.from(context).notify(1001, notification)
}

fun completeExportNotification(context: Context, uri: Uri?) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    val contentIntent = uri?.let {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(it, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        PendingIntent.getActivity(
            context,
            0,
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
    val notification = NotificationCompat.Builder(context, "video_export_channel")
        .setContentTitle("Video Export Completed")
        .setContentText("Saved to Movies/BirgunjDarpan")
        .setSmallIcon(android.R.drawable.stat_sys_download_done)
        .setProgress(0, 0, false)
        .setAutoCancel(true)
        .setContentIntent(contentIntent)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .build()
    val manager = NotificationManagerCompat.from(context)
    manager.cancel(1001)
    manager.notify(1002, notification)
}

fun cancelExportNotification(context: Context) {
    NotificationManagerCompat.from(context).cancel(1001)
}

fun saveVideoToGallery(context: Context, sourceFile: File): Uri? {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    val filename = "BD_VIDEO_$timestamp.mp4"
    var videoUri: Uri? = null
    try {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/BirgunjDarpan")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            videoUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
            if (videoUri != null) {
                resolver.openOutputStream(videoUri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                }
                contentValues.clear()
                contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(videoUri, contentValues, null, null)
            }
        } else {
            val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            val appDir = File(moviesDir, "BirgunjDarpan")
            if (!appDir.exists()) appDir.mkdirs()
            val destFile = File(appDir, filename)
            sourceFile.inputStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            videoUri = Uri.fromFile(destFile)
            val mediaScanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, videoUri)
            context.sendBroadcast(mediaScanIntent)
        }
        return videoUri
    } catch (e: Exception) {
        Log.e("VideoExport", "Failed to save video to gallery", e)
        return null
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF1E1E1E)
                ) {
                    FiveTabPostMakerScreen()
                }
            }
        }
    }
}

enum class PostRatio(val label: String, val ratio: Float) {
    RATIO_4_5("4:5", 4f / 5f),
    RATIO_1_1("1:1", 1f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_16_9("16:9", 16f / 9f)
}

enum class AdRatio(val label: String, val floatVal: Float) {
    RATIO_6_1("6:1", 6f),
    RATIO_5_1("5:1", 5f),
    RATIO_4_1("4:1", 4f),
    RATIO_3_1("3:1", 3f),
    RATIO_2_1("2:1", 2f)
}

enum class MixLayoutMode(val label: String) {
    SIDE_BY_SIDE("Side by side"),
    TOP_AND_BOTTOM("Top and bottom")
}

enum class BlurShape { OVAL, RECTANGLE }
enum class BlurStyle { SOFT_BLUR, MOSAIC }

data class BlurArea(
    val id: Int,
    var shape: BlurShape = BlurShape.RECTANGLE,
    var style: BlurStyle = BlurStyle.SOFT_BLUR,
    var strength: Float = 0.5f,
    var x: Float = 50f,
    var y: Float = 50f,
    var width: Float = 160f,
    var height: Float = 120f,
    var wholeVideo: Boolean = true,
    var fromTimeMs: Long = 0L,
    var toTimeMs: Long = 5000L
)

data class AdConfig(
    val id: Int,
    val name: String,
    var enabled: Boolean = false,
    var ratio: String = "5:1",
    var fitMode: String = "Fit",
    var wholeVideo: Boolean = true,
    var fromTimeMs: Long = 0L,
    var toTimeMs: Long = 5000L,
    var durationSec: Int = 3,
    var tickerText: String = "Breaking News: Birgunj Darpan",
    var opacity: Float = 0.4f,
    var position: String = "Top"
)

@Composable
fun RepeatingArrowButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val currentOnClick by rememberUpdatedState(onClick)
    var isPressed by remember { mutableStateOf(false) }

    LaunchedEffect(isPressed) {
        if (isPressed) {
            currentOnClick()
            delay(350)
            while (isActive) {
                currentOnClick()
                delay(80)
            }
        }
    }

    Surface(
        color = Color(0xFF383838),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        isPressed = false
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

fun buildVideoOverlayBitmap(
    context: Context,
    targetW: Int,
    targetH: Int,
    dateText: String,
    headline: String,
    showHeadlineBar: Boolean,
    headlineBarBgColor: Color,
    headlineBarTextColor: Color,
    headlineBarAlpha: Float,
    headlineBarOffsetY: Float,
    headlineSizeSp: Float,
    autoFit: Boolean,
    starWordColor: Color,
    showWebsiteBar: Boolean,
    websiteBarText: String,
    showVideoBottomComment: Boolean,
    videoBottomCommentText: String,
    showVideoLogo: Boolean = true,
    showVideoLogoBg: Boolean = true,
    videoLogoSizeDpVal: Float = 61f,
    videoLogoX: Float = 24f,
    videoLogoY: Float = 24f,
    blurAreas: List<BlurArea>,
    videoAdsConfig: List<AdConfig>,
    adBitmaps: Map<Int, Bitmap?>,
    logoBitmap: Bitmap?,
    showVideoTextWatermark: Boolean,
    videoWatermarkText: String,
    videoWatermarkPositionPct: Float,
    videoWatermarkRows: Int,
    videoWatermarkOpacity: Float,
    videoWatermarkSizeSp: Float,
    videoWatermarkColor: Color,
    videoWatermarkOffsetX: Float = 0f,
    videoWatermarkFreeMove: Boolean = true
): Bitmap {
    val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val scale = targetW / 360f

    // 1. Draw Blur Areas (frosted/soft blur semi-transparent overlay without handles/borders)
    val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    for (blur in blurAreas) {
        val bx = (blur.x / 360f) * targetW
        val by = (blur.y / 360f) * targetW
        val bw = (blur.width / 360f) * targetW
        val bh = (blur.height / 360f) * targetW
        val alphaInt = ((0.35f + blur.strength * 0.45f) * 255).toInt().coerceIn(0, 255)
        blurPaint.color = android.graphics.Color.argb(alphaInt, 255, 255, 255)
        blurPaint.style = Paint.Style.FILL

        if (blur.shape == BlurShape.OVAL) {
            canvas.drawOval(RectF(bx, by, bx + bw, by + bh), blurPaint)
        } else {
            canvas.drawRoundRect(RectF(bx, by, bx + bw, by + bh), 12f * scale, 12f * scale, blurPaint)
        }
    }

    // 2. Draw Text Watermark (Draw order: video, watermark, ads, logo, headline bar, website bar)
    if (showVideoTextWatermark && videoWatermarkText.isNotBlank()) {
        val wmPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = videoWatermarkSizeSp * scale
            typeface = Typeface.DEFAULT_BOLD
            color = videoWatermarkColor.toArgb()
            alpha = (videoWatermarkOpacity * 255).toInt().coerceIn(0, 255)
            textAlign = Paint.Align.CENTER
        }
        val measuredW = wmPaint.measureText(videoWatermarkText)
        val maxAllowedW = targetW - 20f * scale
        if (measuredW > maxAllowedW && measuredW > 0f) {
            wmPaint.textSize *= (maxAllowedW / measuredW)
        }
        val positions = if (videoWatermarkRows == 3) listOf(0.20f, 0.58f, 0.85f) else listOf(videoWatermarkPositionPct / 100f)
        positions.forEach { pct ->
            val centerY = targetH * pct
            val centerX = targetW / 2f + (if (videoWatermarkFreeMove) videoWatermarkOffsetX * scale else 0f)
            canvas.drawText(videoWatermarkText, centerX, centerY, wmPaint)
        }
    }

    // 3. Draw Active Video Ads (Ad strip, Sponsor badge, Ticker, PiP, Watermark)
    for (ad in videoAdsConfig) {
        if (!ad.enabled) continue
        val adBmp = adBitmaps[ad.id]
        when (ad.id) {
            1 -> { // Ad strip (Top or Bottom)
                val stripH = (targetW / 5f)
                val topY = if (ad.position == "Top") 0f else (targetH - stripH)
                val rect = RectF(0f, topY, targetW.toFloat(), topY + stripH)
                val p = Paint().apply { color = android.graphics.Color.WHITE }
                canvas.drawRect(rect, p)
                if (adBmp != null) {
                    canvas.drawBitmap(adBmp, null, rect, null)
                } else {
                    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.BLACK
                        textSize = 28f * scale
                        textAlign = Paint.Align.CENTER
                    }
                    canvas.drawText("Ad Strip Banner (${ad.ratio})", targetW / 2f, topY + stripH / 2f + 10f * scale, textPaint)
                }
            }
            2 -> { // Sponsor badge (Top-right or Top-start)
                val badgeSize = 70f * scale
                val pad = 24f * scale
                val left = if (ad.position == "Top-right") targetW - badgeSize - pad else pad
                val top = pad + (50f * scale)
                val rect = RectF(left, top, left + badgeSize, top + badgeSize)
                val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
                canvas.drawRoundRect(rect, 8f * scale, 8f * scale, bgP)
                if (adBmp != null) {
                    canvas.drawBitmap(adBmp, null, rect, null)
                } else {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.BLACK
                        textSize = 18f * scale
                        textAlign = Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    canvas.drawText("Badge", rect.centerX(), rect.centerY() + 6f * scale, tp)
                }
            }
            3 -> { // Ticker (Bottom)
                val tickerH = 36f * scale
                val tickerTop = targetH - tickerH - (if (showWebsiteBar) 34f * scale else 0f) - (if (showVideoBottomComment) 32f * scale else 0f)
                val tickerRect = RectF(0f, tickerTop, targetW.toFloat(), tickerTop + tickerH)
                val bgP = Paint().apply { color = android.graphics.Color.parseColor("#D3112D") }
                canvas.drawRect(tickerRect, bgP)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE
                    textSize = 16f * scale
                    isFakeBoldText = true
                }
                canvas.drawText("  📢 ${ad.tickerText}", 16f * scale, tickerTop + tickerH / 2f + 6f * scale, tp)
            }
            7 -> { // Picture-in-picture (Bottom-right 16:9)
                val pipW = 120f * scale
                val pipH = pipW * 9f / 16f
                val margin = 20f * scale
                val pipLeft = targetW - pipW - margin
                val pipTop = targetH - pipH - margin - (if (showWebsiteBar) 34f * scale else 0f) - (if (showVideoBottomComment) 32f * scale else 0f)
                val rect = RectF(pipLeft, pipTop, pipLeft + pipW, pipTop + pipH)
                val bgP = Paint().apply { color = android.graphics.Color.BLACK }
                canvas.drawRoundRect(rect, 8f * scale, 8f * scale, bgP)
                if (adBmp != null) {
                    canvas.drawBitmap(adBmp, null, rect, null)
                } else {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        textSize = 14f * scale
                        textAlign = Paint.Align.CENTER
                    }
                    canvas.drawText("PiP 16:9", rect.centerX(), rect.centerY() + 5f * scale, tp)
                }
                val borderP = Paint().apply {
                    color = android.graphics.Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = 2f * scale
                }
                canvas.drawRoundRect(rect, 8f * scale, 8f * scale, borderP)
            }
            8 -> { // Watermark (Center)
                val wmSize = 90f * scale
                val rect = RectF(targetW / 2f - wmSize / 2f, targetH / 2f - wmSize / 2f, targetW / 2f + wmSize / 2f, targetH / 2f + wmSize / 2f)
                val wmAlpha = (ad.opacity * 255).toInt().coerceIn(0, 255)
                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = wmAlpha
                }
                if (adBmp != null) {
                    canvas.drawBitmap(adBmp, null, rect, wmPaint)
                } else {
                    val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(wmAlpha, 255, 255, 255)
                    }
                    canvas.drawCircle(rect.centerX(), rect.centerY(), wmSize / 2f, bgP)
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb((wmAlpha + 60).coerceAtMost(255), 0, 0, 0)
                        textSize = 16f * scale
                        textAlign = Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    canvas.drawText("Watermark", rect.centerX(), rect.centerY() + 5f * scale, tp)
                }
            }
        }
    }

    // 4. Top-Right Date Badge
    if (dateText.isNotBlank()) {
        val dateTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 14f * scale
            typeface = Typeface.DEFAULT_BOLD
        }
        val textWidth = dateTextPaint.measureText(dateText)
        val padH = 14f * scale
        val badgeW = textWidth + padH * 2
        val badgeH = 28f * scale
        val badgeX = targetW - badgeW - 16f * scale
        val badgeY = 16f * scale
        val badgeRect = RectF(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH)
        val redBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#D3112D")
        }
        canvas.drawRoundRect(badgeRect, 6f * scale, 6f * scale, redBadgePaint)
        canvas.drawText(dateText, badgeX + padH, badgeY + badgeH / 2f + 5f * scale, dateTextPaint)
    }



    // 5. Bottom container: Website Bar, Comment Bar, and Headline Bar
    var currentBottomY = targetH.toFloat()

    // 5a. Website Bar
    if (showWebsiteBar && websiteBarText.isNotBlank()) {
        val barH = 34f * scale
        val topY = currentBottomY - barH
        val bgPaint = Paint().apply {
            color = android.graphics.Color.argb((0.95f * 255).toInt(), 0x1E, 0x1E, 0x1E)
        }
        canvas.drawRect(RectF(0f, topY, targetW.toFloat(), currentBottomY), bgPaint)
        val redPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#D3112D")
            strokeWidth = 2f * scale
        }
        canvas.drawLine(0f, topY, targetW.toFloat(), topY, redPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 14f * scale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(websiteBarText, targetW / 2f, topY + barH / 2f + 5f * scale, textPaint)
        currentBottomY = topY
    }

    // 5b. Comment Bar
    if (showVideoBottomComment && videoBottomCommentText.isNotBlank()) {
        val barH = 32f * scale
        val topY = currentBottomY - barH
        val bgPaint = Paint().apply {
            color = android.graphics.Color.argb((0.90f * 255).toInt(), 0x33, 0x33, 0x33)
        }
        canvas.drawRect(RectF(0f, topY, targetW.toFloat(), currentBottomY), bgPaint)
        val redPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#D3112D")
            strokeWidth = 2f * scale
        }
        canvas.drawLine(0f, currentBottomY, targetW.toFloat(), currentBottomY, redPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 13f * scale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(videoBottomCommentText, targetW / 2f, topY + barH / 2f + 5f * scale, textPaint)
        currentBottomY = topY
    }

    // 5c. Headline Bar (only drawn when showHeadlineBar && headline is not blank)
    if (showHeadlineBar && headline.isNotBlank()) {
        val baseSp = if (autoFit) {
            val len = headline.length
            when {
                len > 80 -> 16f
                len > 40 -> 20f
                else -> 24f
            }
        } else {
            headlineSizeSp
        }
        val headlineTextPx = baseSp * scale

        val headlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = headlineTextPx
            typeface = Typeface.DEFAULT_BOLD
            color = headlineBarTextColor.toArgb()
        }

        val spannable = SpannableStringBuilder()
        val parts = headline.split(" ")
        for (i in parts.indices) {
            val part = parts[i]
            if (part.startsWith("*") && part.endsWith("*") && part.length > 2) {
                val cleanWord = part.substring(1, part.length - 1)
                val start = spannable.length
                spannable.append(cleanWord)
                spannable.setSpan(
                    ForegroundColorSpan(starWordColor.toArgb()),
                    start,
                    spannable.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            } else {
                val start = spannable.length
                spannable.append(part)
                spannable.setSpan(
                    ForegroundColorSpan(headlineBarTextColor.toArgb()),
                    start,
                    spannable.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            if (i < parts.size - 1) {
                spannable.append(" ")
            }
        }

        val paddingH = (24f * scale).toInt()
        val availableWidth = (targetW - paddingH * 2).coerceAtLeast(100)
        val staticLayout = StaticLayout.Builder.obtain(spannable, 0, spannable.length, headlinePaint, availableWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.25f)
            .setIncludePad(false)
            .build()

        val paddingV = 16f * scale
        val headlineBarH = staticLayout.height + paddingV * 2
        val headlineOffsetYPx = headlineBarOffsetY * scale
        val headlineTopY = (currentBottomY - headlineBarH + headlineOffsetYPx).coerceAtMost(currentBottomY - headlineBarH)

        val bgArgb = headlineBarBgColor.toArgb()
        val bgAlphaInt = (headlineBarAlpha * 255).toInt().coerceIn(0, 255)
        val barBgPaint = Paint().apply {
            color = android.graphics.Color.argb(bgAlphaInt, android.graphics.Color.red(bgArgb), android.graphics.Color.green(bgArgb), android.graphics.Color.blue(bgArgb))
        }
        canvas.drawRect(RectF(0f, headlineTopY, targetW.toFloat(), headlineTopY + headlineBarH), barBgPaint)

        val redBorderPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#D3112D")
            strokeWidth = 2f * scale
        }
        canvas.drawLine(0f, headlineTopY, targetW.toFloat(), headlineTopY, redBorderPaint)
        canvas.drawLine(0f, headlineTopY + headlineBarH, targetW.toFloat(), headlineTopY + headlineBarH, redBorderPaint)

        canvas.save()
        canvas.translate(paddingH.toFloat(), headlineTopY + paddingV)
        staticLayout.draw(canvas)
        canvas.restore()
    }

    // 6. Video Logo (drawn on top of video, ads, watermark, headline bar, and footer)
    if (showVideoLogo && logoBitmap != null) {
        val logoW = videoLogoSizeDpVal * scale
        val logoLeft = videoLogoX * scale
        val logoTop = videoLogoY * scale
        val logoRect = RectF(logoLeft, logoTop, logoLeft + logoW, logoTop + logoW)

        if (showVideoLogoBg) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
            }
            canvas.drawRoundRect(logoRect, 8f * scale, 8f * scale, bgPaint)
        }
        val pad = if (showVideoLogoBg) 4f * scale else 0f
        val innerRect = RectF(logoRect.left + pad, logoRect.top + pad, logoRect.right - pad, logoRect.bottom - pad)
        canvas.drawBitmap(logoBitmap, null, innerRect, null)
    }

    return bitmap
}

val nepaliMonthsArr = listOf(
    "बैशाख", "जेठ", "अषाढ", "श्रावण", "भाद्र", "आश्विन", 
    "कार्तिक", "मङ्सिर", "पौष", "माघ", "फाल्गुन", "चैत्र"
)

fun toNepaliDigitsStr(input: Any): String {
    val map = mapOf(
        '0' to '०', '1' to '१', '2' to '२', '3' to '३', '4' to '४',
        '5' to '५', '6' to '६', '7' to '७', '8' to '८', '9' to '९'
    )
    return input.toString().map { map[it] ?: it }.joinToString("")
}

data class HeadlineLayoutMetrics(
    val effectiveSizePx: Float,
    val effectiveFontSizeSp: TextUnit,
    val effectiveLineHeightSp: TextUnit,
    val headlineAreaHeightDp: Dp,
    val isSizeReduced: Boolean,
    val horizontalPaddingDp: Dp
)

fun measureHeadlineTextHeightPx(
    headline: String,
    fontSizePx: Float,
    isBold: Boolean,
    lineHeightMultiplier: Float,
    availableWidthPx: Int
): Float {
    if (headline.isBlank() || availableWidthPx <= 0) return 0f
    val cleanText = headline.replace("*", "")
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = fontSizePx
        typeface = if (isBold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }
    val staticLayout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        StaticLayout.Builder.obtain(cleanText, 0, cleanText.length, paint, availableWidthPx)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, lineHeightMultiplier)
            .setIncludePad(false)
            .build()
    } else {
        @Suppress("DEPRECATION")
        StaticLayout(cleanText, paint, availableWidthPx, Layout.Alignment.ALIGN_CENTER, lineHeightMultiplier, 0f, false)
    }
    val lineCount = staticLayout.lineCount
    val fontMetrics = paint.fontMetrics
    val singleLineHeight = fontMetrics.descent - fontMetrics.ascent
    val estimatedComposeHeight = if (lineCount <= 1) {
        singleLineHeight
    } else {
        (lineCount - 1) * (singleLineHeight * lineHeightMultiplier) + singleLineHeight
    }
    return maxOf(staticLayout.height.toFloat(), estimatedComposeHeight)
}

fun calculateHeadlineMetrics(
    headline: String,
    autoFit: Boolean,
    headlineSizePx: Float,
    headlineBold: Boolean,
    headlineLineHeight: Float,
    postWidthPx: Float,
    postHeightPx: Float,
    otherFixedHeightsPx: Float,
    density: Density
): HeadlineLayoutMetrics {
    val scale = if (postWidthPx > 0f) postWidthPx / 1080f else 1f
    val horizontalPadPx = 40f * scale
    val textAvailableWidth = (postWidthPx - (2f * horizontalPadPx)).toInt().coerceAtLeast(10)
    val verticalPaddingPx = 100f * scale // 50px top + 50px bottom at 1080 scale

    val minPhotoHeightPx = 0.35f * postHeightPx
    val maxAllowedHeadlineHeightPx = (postHeightPx - otherFixedHeightsPx - minPhotoHeightPx)
        .coerceAtLeast(verticalPaddingPx + 10f)

    val cleanHeadline = headline.replace("*", "").trim()

    var effectiveSize = headlineSizePx
    var isReduced = false

    if (cleanHeadline.isNotBlank()) {
        if (autoFit) {
            // Target normal max text height (leaves ~50-55% for photo in standard layouts)
            val normalMaxHeadlineHeightPx = postHeightPx * 0.38f
            val normalMaxTextHeightPx = (normalMaxHeadlineHeightPx - verticalPaddingPx).coerceAtLeast(10f)

            // Step 1: Find largest font size between 56f and 110f that fits within normal height
            var bestSize = 56f
            for (candidate in 110 downTo 56 step 2) {
                val candidateF = candidate.toFloat()
                val measuredH = measureHeadlineTextHeightPx(cleanHeadline, candidateF * scale, headlineBold, headlineLineHeight, textAvailableWidth)
                if (measuredH <= normalMaxTextHeightPx) {
                    bestSize = candidateF
                    break
                }
            }

            // Step 2: If even at 56f, headline is longer than normal, it will grow into photo area.
            // Check if at bestSize it exceeds maxAllowedHeadlineHeightPx (photo < 35%)
            var measuredH = measureHeadlineTextHeightPx(cleanHeadline, bestSize * scale, headlineBold, headlineLineHeight, textAvailableWidth)
            if (measuredH + verticalPaddingPx > maxAllowedHeadlineHeightPx) {
                // Must shrink below 56f to keep photo >= 35%
                var shrinkSize = bestSize - 1f
                while (shrinkSize >= 24f) {
                    val h = measureHeadlineTextHeightPx(cleanHeadline, shrinkSize * scale, headlineBold, headlineLineHeight, textAvailableWidth)
                    if (h + verticalPaddingPx <= maxAllowedHeadlineHeightPx) {
                        break
                    }
                    shrinkSize -= 1f
                }
                bestSize = shrinkSize.coerceAtLeast(20f)
                isReduced = true
            }

            effectiveSize = bestSize
        } else {
            // Auto fit is OFF: use slider value
            effectiveSize = headlineSizePx
            val measuredH = measureHeadlineTextHeightPx(cleanHeadline, effectiveSize * scale, headlineBold, headlineLineHeight, textAvailableWidth)
            if (measuredH + verticalPaddingPx > maxAllowedHeadlineHeightPx) {
                // Shrink just enough to fit so photo never goes below 35%
                var shrinkSize = effectiveSize - 1f
                while (shrinkSize >= 20f) {
                    val h = measureHeadlineTextHeightPx(cleanHeadline, shrinkSize * scale, headlineBold, headlineLineHeight, textAvailableWidth)
                    if (h + verticalPaddingPx <= maxAllowedHeadlineHeightPx) {
                        break
                    }
                    shrinkSize -= 1f
                }
                effectiveSize = shrinkSize.coerceAtLeast(20f)
                isReduced = true
            } else {
                isReduced = false
            }
        }
    }

    val measuredTextHeightPx = if (cleanHeadline.isBlank()) {
        0f
    } else {
        measureHeadlineTextHeightPx(cleanHeadline, effectiveSize * scale, headlineBold, headlineLineHeight, textAvailableWidth)
    }

    val headlineAreaHeightPx = if (cleanHeadline.isBlank()) {
        (80f * scale).coerceAtLeast(30f)
    } else {
        measuredTextHeightPx + verticalPaddingPx
    }

    val headlineAreaHeightDp = with(density) { headlineAreaHeightPx.toDp() }
    val effectiveFontSizeSp = with(density) { (effectiveSize * scale).toSp() }
    val effectiveLineHeightSp = (effectiveFontSizeSp.value * headlineLineHeight).sp
    val horizontalPaddingDp = with(density) { horizontalPadPx.toDp() }

    return HeadlineLayoutMetrics(
        effectiveSizePx = effectiveSize,
        effectiveFontSizeSp = effectiveFontSizeSp,
        effectiveLineHeightSp = effectiveLineHeightSp,
        headlineAreaHeightDp = headlineAreaHeightDp,
        isSizeReduced = isReduced,
        horizontalPaddingDp = horizontalPaddingDp
    )
}

@Composable
fun parseHighlightsHeadline(text: String, defaultColor: Color, starColor: Color): AnnotatedString {
    return buildAnnotatedString {
        val parts = text.split("*")
        parts.forEachIndexed { index, part ->
            if (part.isNotEmpty()) {
                val isRed = (index % 2 == 1)
                withStyle(style = SpanStyle(color = if (isRed) starColor else defaultColor)) {
                    append(part)
                }
            }
        }
    }
}

@Composable
fun SocialIconCircle(symbol: String, bgColor: Color, sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(text = symbol, color = Color.White, fontSize = (sizeDp * 0.45f).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SmallSocialCircle(symbol: String, bgColor: Color, sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(text = symbol, color = Color.White, fontSize = (sizeDp * 0.45f).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AccordionSection(
    title: String,
    isOpen: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2B2B2B))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Icon(
                    imageVector = if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isOpen) "Collapse" else "Expand",
                    tint = Color.White
                )
            }
            if (isOpen) {
                Divider(color = Color(0xFF444444), thickness = 1.dp)
                Column(modifier = Modifier.padding(12.dp)) {
                    content()
                }
            }
        }
    }
}

@Composable
fun CollageSlotBox(
    slotIndex: Int,
    photoUri: Uri?,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    isSelected: Boolean,
    isExporting: Boolean,
    onSelect: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF2C3E50))
            .clickable { onSelect() }
            .then(
                if (isSelected && !isExporting) {
                    Modifier.border(2.dp, Color.Cyan, RoundedCornerShape(2.dp))
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (photoUri != null) {
            AsyncImage(
                model = photoUri,
                contentDescription = "Collage Photo ${slotIndex + 1}",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = zoom,
                        scaleY = zoom,
                        translationX = offsetX,
                        translationY = offsetY
                    ),
                contentScale = ContentScale.Crop
            )
        } else {
            if (!isExporting) {
                Text(
                    text = "${slotIndex + 1}",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun CollageLayoutRenderer(
    count: Int,
    layoutIndex: Int,
    photos: List<Uri?>,
    zooms: List<Float>,
    offsetsX: List<Float>,
    offsetsY: List<Float>,
    gap: Dp,
    gapColor: Color,
    bigSize: Float,
    selectedSlot: Int,
    isExporting: Boolean,
    onSelectSlot: (Int) -> Unit
) {
    @Composable
    fun Slot(idx: Int) {
        CollageSlotBox(
            slotIndex = idx,
            photoUri = if (idx < count) photos[idx] else null,
            zoom = if (idx < count) zooms[idx] else 1f,
            offsetX = if (idx < count) offsetsX[idx] else 0f,
            offsetY = if (idx < count) offsetsY[idx] else 0f,
            isSelected = (selectedSlot == idx),
            isExporting = isExporting,
            onSelect = { onSelectSlot(idx) }
        )
    }

    when (count) {
        2 -> {
            if (layoutIndex == 0) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(bigSize).fillMaxHeight()) { Slot(0) }
                    Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                    Box(modifier = Modifier.weight(1f - bigSize).fillMaxHeight()) { Slot(1) }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(bigSize).fillMaxWidth()) { Slot(0) }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Box(modifier = Modifier.weight(1f - bigSize).fillMaxWidth()) { Slot(1) }
                }
            }
        }
        3 -> {
            if (layoutIndex == 0) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(bigSize).fillMaxHeight()) { Slot(0) }
                    Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                    Column(modifier = Modifier.weight(1f - bigSize).fillMaxHeight()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { Slot(1) }
                        Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { Slot(2) }
                    }
                }
            } else if (layoutIndex == 1) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(bigSize).fillMaxWidth()) { Slot(0) }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Row(modifier = Modifier.weight(1f - bigSize).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(0) }
                    Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                    Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                }
            }
        }
        4 -> {
            if (layoutIndex == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(0) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                    }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(3) }
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(bigSize).fillMaxHeight()) { Slot(0) }
                    Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                    Column(modifier = Modifier.weight(1f - bigSize).fillMaxHeight()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { Slot(1) }
                        Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { Slot(2) }
                        Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { Slot(3) }
                    }
                }
            }
        }
        5 -> {
            if (layoutIndex == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(0) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                    }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(3) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(4) }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(bigSize).fillMaxWidth()) { Slot(0) }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Column(modifier = Modifier.weight(1f - bigSize).fillMaxWidth()) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                            Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                        }
                        Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(3) }
                            Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(4) }
                        }
                    }
                }
            }
        }
        6 -> {
            if (layoutIndex == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(0) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                    }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(3) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(4) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(5) }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(0) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                    }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(3) }
                    }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(4) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(5) }
                    }
                }
            }
        }
        7 -> {
            if (layoutIndex == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(bigSize).fillMaxWidth()) { Slot(0) }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Column(modifier = Modifier.weight(1f - bigSize).fillMaxWidth()) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                            Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                            Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(3) }
                        }
                        Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(4) }
                            Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(5) }
                            Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(6) }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(bigSize).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(0) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(1) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(2) }
                    }
                    Spacer(modifier = Modifier.height(gap).fillMaxWidth().background(gapColor))
                    Row(modifier = Modifier.weight(1f - bigSize).fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(3) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(4) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(5) }
                        Spacer(modifier = Modifier.width(gap).fillMaxHeight().background(gapColor))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { Slot(6) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiveTabPostMakerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()
    val density = LocalDensity.current

    // Tab State: 0 = Simple, 1 = Ad, 2 = Mix, 3 = Collage, 4 = Video
    var selectedTab by remember { mutableStateOf(0) }

    // Shared / Simple Post States
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var headline by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("२०८३ मंसीर २१ गते") }
    var socialHandle by remember { mutableStateOf("@birgunjdarpan") }
    
    // Layout & Aspect Ratio
    var selectedRatio by remember { mutableStateOf(PostRatio.RATIO_4_5) }
    var photoSplitRatio by remember { mutableStateOf(0.55f) }

    // Image adjustment controls (Simple)
    var zoom by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }

    // Logo controls
    var logoSizeDp by remember { mutableStateOf(68.dp) }
    var logoOffset by remember { mutableStateOf(Offset.Zero) }
    var isLogoDragging by remember { mutableStateOf(false) }
    var showLogo by remember { mutableStateOf(true) }
    var showLogoBg by remember { mutableStateOf(true) }

    // Color controls
    var headlineTextColor by remember { mutableStateOf(Color.White) }
    var headlineBgColor by remember { mutableStateOf(Color.Black) }
    var starWordColor by remember { mutableStateOf(BrandRed) }
    val adHeadlineBgColor = headlineBgColor
    val adHeadlineTextColor = headlineTextColor

    // Ad Specific States
    var showAd by remember { mutableStateOf(false) }
    var selectedAdImageUri by remember { mutableStateOf<Uri?>(null) }
    val adLibrary = remember { mutableStateOf(mutableListOf<Uri>()) }
    var selectedAdRatio by remember { mutableStateOf(AdRatio.RATIO_5_1) }
    var showBottomComment by remember { mutableStateOf(true) }
    var bottomCommentText by remember { mutableStateOf("विस्तृत समाचार पढ्न पहिलो कमेन्ट हेर्नुहोला ।") }
    var adStripBgColor by remember { mutableStateOf(Color.White) }
    var bottomBarColor by remember { mutableStateOf(Color(0xFF333333)) }

    // Mix Tab Specific States
    var mixImageUri1 by remember { mutableStateOf<Uri?>(null) }
    var mixImageUri2 by remember { mutableStateOf<Uri?>(null) }
    var mixZoom1 by remember { mutableStateOf(1f) }
    var mixOffsetX1 by remember { mutableStateOf(0f) }
    var mixOffsetY1 by remember { mutableStateOf(0f) }
    var mixZoom2 by remember { mutableStateOf(1f) }
    var mixOffsetX2 by remember { mutableStateOf(0f) }
    var mixOffsetY2 by remember { mutableStateOf(0f) }
    var mixLeftWidthFraction by remember { mutableStateOf(0.5f) }
    var mixLayoutMode by remember { mutableStateOf(MixLayoutMode.SIDE_BY_SIDE) }
    var showMixBottomComment by remember { mutableStateOf(false) }

    // Collage Tab Specific States
    var collagePhotoCount by remember { mutableStateOf(4) }
    var collageLayoutIndex by remember { mutableStateOf(0) }
    var selectedCollageSlot by remember { mutableStateOf(0) }
    val collagePhotos = remember { mutableStateListOf<Uri?>(null, null, null, null, null, null, null) }
    val collageZooms = remember { mutableStateListOf(1f, 1f, 1f, 1f, 1f, 1f, 1f) }
    val collageOffsetsX = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    val collageOffsetsY = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    var collageGapWidth by remember { mutableStateOf(6.dp) }
    var collageGapColor by remember { mutableStateOf(Color.White) }
    var collageBigPhotoSize by remember { mutableStateOf(0.55f) }
    var showCollageBottomComment by remember { mutableStateOf(false) }
    var collageBottomCommentText by remember { mutableStateOf("विस्तृत समाचार पढ्न पहिलो कमेन्ट हेर्नुहोला ।") }

    // Video Tab Specific States
    var previewWidthDp by remember { mutableStateOf(360.dp) }
    var previewHeightDp by remember { mutableStateOf(450.dp) }
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var showVideoLogo by remember { mutableStateOf(true) }
    var showVideoLogoBg by remember { mutableStateOf(true) }
    var videoLogoX by remember { mutableStateOf(24f) }
    var videoLogoY by remember { mutableStateOf(24f) }
    var videoLogoSizeDp by remember { mutableStateOf(61.dp) }
    var showHeadlineBar by remember { mutableStateOf(true) }
    var headlineBarOffset by remember { mutableStateOf(Offset.Zero) }
    var isHeadlineBarDragging by remember { mutableStateOf(false) }
    var isBlurDragging by remember { mutableStateOf(false) }
    var isWatermarkDragging by remember { mutableStateOf(false) }
    var headlineBarAlpha by remember { mutableStateOf(0.85f) }
    var headlineBarBgColor by remember { mutableStateOf(Color.Black) }
    var headlineBarTextColor by remember { mutableStateOf(Color.White) }
    var showWebsiteBar by remember { mutableStateOf(true) }
    var websiteBarText by remember { mutableStateOf("www.birgunjdarpan.com") }
    var showVideoBottomComment by remember { mutableStateOf(false) }
    var videoBottomCommentText by remember { mutableStateOf("विस्तृत समाचार पढ्न पहिलो कमेन्ट हेर्नुहोला ।") }
    var videoMuted by remember { mutableStateOf(false) }
    var videoStartTime by remember { mutableStateOf(0L) }
    var videoEndTime by remember { mutableStateOf(0L) }
    var showVideoTextWatermark by remember { mutableStateOf(true) }
    var videoWatermarkText by remember { mutableStateOf("birgunjdarpan.com     birgunjdarpan.com     birgunjdarpan.com") }
    var videoWatermarkPositionPct by remember { mutableStateOf(58f) }
    var videoWatermarkOffsetX by remember { mutableStateOf(0f) }
    var videoWatermarkFreeMove by remember { mutableStateOf(true) }
    var videoSelectedTool by remember { mutableStateOf<String?>(null) }
    var videoWatermarkRows by remember { mutableStateOf(1) }
    var videoWatermarkOpacity by remember { mutableStateOf(0.15f) }
    var videoWatermarkSizeSp by remember { mutableStateOf(18f) }
    var videoWatermarkColor by remember { mutableStateOf(Color.White) }
    var isExportingVideo by remember { mutableStateOf(false) }
    var videoExportProgress by remember { mutableStateOf(0f) }
    var currentTransformer by remember { mutableStateOf<Transformer?>(null) }
    var exportErrorDetails by remember { mutableStateOf<VideoExportErrorDetails?>(null) }
    var exportedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var showExportSuccessDialog by remember { mutableStateOf(false) }
    var isRetrying720p by remember { mutableStateOf(false) }

    // Blur Areas State for Video Tab
    val blurAreas = remember { mutableStateListOf<BlurArea>() }
    var selectedBlurId by remember { mutableStateOf<Int?>(null) }
    var nextBlurId by remember { mutableStateOf(1) }
    var blurLockRatio by remember { mutableStateOf(false) }

    // 8 Video Ads States

    val videoAdsConfig = remember {
        mutableStateListOf(
            AdConfig(1, "Ad strip", false, "5:1", "Fit", true, 0L, 5000L, 3, "", 1f, "Top"),
            AdConfig(2, "Sponsor badge", false, "1:1", "Fit", true, 0L, 5000L, 3, "", 1f, "Top-right"),
            AdConfig(3, "Ticker", false, "Text", "Fit", true, 0L, 5000L, 3, "Breaking News: Birgunj Darpan", 1f, "Bottom"),
            AdConfig(4, "Intro ad", false, "4:5", "Fit", false, 0L, 0L, 3, "", 1f, "Full screen"),
            AdConfig(5, "Outro ad", false, "4:5", "Fit", false, 0L, 0L, 3, "", 1f, "Full screen"),
            AdConfig(6, "Mid-video ad", false, "4:5", "Fit", false, 20000L, 24000L, 4, "", 1f, "Full screen"),
            AdConfig(7, "Picture-in-picture", false, "16:9", "Fit", true, 0L, 5000L, 3, "", 1f, "Bottom-right"),
            AdConfig(8, "Watermark", false, "1:1", "Fit", true, 0L, 5000L, 3, "", 0.4f, "Center")
        )
    }

    val adImagesMap = remember { mutableStateMapOf<Int, Uri?>() }
    var activeAdIdForPicker by remember { mutableStateOf<Int?>(null) }
    var expandedAdId by remember { mutableStateOf<Int?>(null) }

    val videoAdImagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && activeAdIdForPicker != null) {
            adImagesMap[activeAdIdForPicker!!] = uri
        }
    }

    // ExoPlayer for Video Tab
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = ExoPlayer.REPEAT_MODE_ALL
        }
    }

    LaunchedEffect(videoUri) {
        if (videoUri != null) {
            exoPlayer.setMediaItem(MediaItem.fromUri(videoUri!!))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(videoMuted) {
        exoPlayer.volume = if (videoMuted) 0f else 1f
    }

    var videoCurrentPosition by remember { mutableStateOf(0L) }
    var videoDuration by remember { mutableStateOf(0L) }
    var videoIsPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(exoPlayer) {
        while (true) {
            videoCurrentPosition = exoPlayer.currentPosition
            videoDuration = exoPlayer.duration.coerceAtLeast(1L)
            videoIsPlaying = exoPlayer.isPlaying
            delay(200)
        }
    }

    var isExporting by remember { mutableStateOf(false) }

    // Typography & Auto-fit
    var autoFit by remember { mutableStateOf(true) }
    var headlineSizePx by remember { mutableStateOf(96f) }
    var headlineSizeSp by remember { mutableStateOf(18f) }
    var headlineBold by remember { mutableStateOf(true) }
    var headlineLineHeight by remember { mutableStateOf(1.25f) }
    var isHeadlineSizeReduced by remember { mutableStateOf(false) }
    var currentEffectiveHeadlineSizePx by remember { mutableStateOf(96f) }
    var colorPickerTarget by remember { mutableStateOf<String?>(null) }

    // Accordion Open Section State
    var openSection by remember { mutableStateOf<String?>(null) }

    // Date Picker Dialog State
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var pickerYear by remember { mutableStateOf(2083) }
    var pickerMonthIndex by remember { mutableStateOf(7) }
    var pickerDay by remember { mutableStateOf(21) }

    // Launchers
    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedImageUri = uri
    }

    val adImagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selectedAdImageUri = uri
            showAd = true
            if (!adLibrary.value.contains(uri)) adLibrary.value.add(uri)
        }
    }

    val mixImage1PickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) mixImageUri1 = uri
    }

    val mixImage2PickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) mixImageUri2 = uri
    }

    val collageMultiPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) {
            if (uris.size > collagePhotoCount) {
                collagePhotoCount = uris.size.coerceAtMost(7)
            }
            var idx = 0
            for (uri in uris) {
                if (idx < collagePhotoCount) {
                    collagePhotos[idx] = uri
                    idx++
                }
            }
        }
    }

    val collageReplacePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            if (selectedCollageSlot in 0 until collagePhotoCount) {
                collagePhotos[selectedCollageSlot] = uri
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            videoUri = uri
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    fun startVideoExport(retry720: Boolean) {
        if (videoUri == null) {
            Toast.makeText(context, "Please choose a video first", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        createNotificationChannel(context)
        isExportingVideo = true
        videoExportProgress = 0f
        exportErrorDetails = null

        scope.launch(Dispatchers.Main) {
            try {
                val (baseW, baseH) = when (selectedRatio) {
                    PostRatio.RATIO_4_5 -> 1080 to 1350
                    PostRatio.RATIO_1_1 -> 1080 to 1080
                    PostRatio.RATIO_9_16 -> 1080 to 1920
                    PostRatio.RATIO_16_9 -> 1280 to 720
                }
                val targetW = if (retry720) {
                    when (selectedRatio) {
                        PostRatio.RATIO_4_5 -> 720
                        PostRatio.RATIO_1_1 -> 720
                        PostRatio.RATIO_9_16 -> 720
                        PostRatio.RATIO_16_9 -> 1280
                    }
                } else baseW
                val targetH = if (retry720) {
                    when (selectedRatio) {
                        PostRatio.RATIO_4_5 -> 900
                        PostRatio.RATIO_1_1 -> 720
                        PostRatio.RATIO_9_16 -> 1280
                        PostRatio.RATIO_16_9 -> 720
                    }
                } else baseH

                // Load ad bitmaps
                val adBmpMap = mutableMapOf<Int, Bitmap?>()
                for (ad in videoAdsConfig) {
                    val uri = adImagesMap[ad.id]
                    if (uri != null) {
                        try {
                            val stream = context.contentResolver.openInputStream(uri)
                            adBmpMap[ad.id] = BitmapFactory.decodeStream(stream)
                        } catch (e: Exception) {
                            adBmpMap[ad.id] = null
                        }
                    }
                }
                val logoBmp = try {
                    BitmapFactory.decodeResource(context.resources, R.drawable.logo)
                } catch (e: Exception) {
                    null
                }

                val overlayBmp = buildVideoOverlayBitmap(
                    context = context,
                    targetW = targetW,
                    targetH = targetH,
                    dateText = dateText,
                    headline = headline,
                    showHeadlineBar = showHeadlineBar,
                    headlineBarBgColor = headlineBarBgColor,
                    headlineBarTextColor = headlineBarTextColor,
                    headlineBarAlpha = headlineBarAlpha,
                    headlineBarOffsetY = headlineBarOffset.y,
                    headlineSizeSp = headlineSizeSp,
                    autoFit = autoFit,
                    starWordColor = starWordColor,
                    showWebsiteBar = showWebsiteBar,
                    websiteBarText = websiteBarText,
                    showVideoBottomComment = showVideoBottomComment,
                    videoBottomCommentText = videoBottomCommentText,
                    showVideoLogo = showVideoLogo,
                    showVideoLogoBg = showVideoLogoBg,
                    videoLogoSizeDpVal = videoLogoSizeDp.value,
                    videoLogoX = videoLogoX,
                    videoLogoY = videoLogoY,
                    blurAreas = blurAreas,
                    videoAdsConfig = videoAdsConfig,
                    adBitmaps = adBmpMap,
                    logoBitmap = logoBmp,
                    showVideoTextWatermark = showVideoTextWatermark,
                    videoWatermarkText = videoWatermarkText,
                    videoWatermarkPositionPct = videoWatermarkPositionPct,
                    videoWatermarkRows = videoWatermarkRows,
                    videoWatermarkOpacity = videoWatermarkOpacity,
                    videoWatermarkSizeSp = videoWatermarkSizeSp,
                    videoWatermarkColor = videoWatermarkColor,
                    videoWatermarkOffsetX = videoWatermarkOffsetX,
                    videoWatermarkFreeMove = videoWatermarkFreeMove
                )

                val mediaItemBuilder = MediaItem.Builder().setUri(videoUri!!)
                if (videoStartTime > 0L || videoEndTime > 0L) {
                    mediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(videoStartTime)
                            .setEndPositionMs(videoEndTime.takeIf { it > 0L } ?: videoDuration)
                            .build()
                    )
                }
                val mediaItem = mediaItemBuilder.build()

                val overlay = BitmapOverlay.createStaticBitmapOverlay(overlayBmp)
                val overlayEffect = OverlayEffect(ImmutableList.of(overlay))
                val presentation = Presentation.createForWidthAndHeight(targetW, targetH, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                val effects = Effects(listOf(), listOf<Effect>(presentation, overlayEffect))

                val editedMediaItem = EditedMediaItem.Builder(mediaItem)
                    .setRemoveAudio(videoMuted)
                    .setEffects(effects)
                    .build()

                val outFile = File(context.cacheDir, "exported_video_${System.currentTimeMillis()}.mp4")

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            isExportingVideo = false
                            currentTransformer = null
                            val savedUri = saveVideoToGallery(context, outFile)
                            exportedVideoUri = savedUri
                            showExportSuccessDialog = true
                            completeExportNotification(context, savedUri)
                            Toast.makeText(context, "Video exported successfully to Movies/BirgunjDarpan!", Toast.LENGTH_LONG).show()
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            isExportingVideo = false
                            currentTransformer = null
                            cancelExportNotification(context)
                            val errName = exportException.errorCodeName ?: "ERROR_CODE_UNSPECIFIED"
                            val errCode = exportException.errorCode
                            val errMessage = exportException.message ?: "Unknown error"
                            val errCause = exportException.cause?.message
                            Log.e("VideoExport", "Export failed [$errName, $errCode]: $errMessage", exportException)

                            if (!isRetrying720p && !retry720) {
                                isRetrying720p = true
                                Toast.makeText(context, "Retrying export at Fast 720p...", Toast.LENGTH_SHORT).show()
                                startVideoExport(true)
                            } else {
                                exportErrorDetails = VideoExportErrorDetails(errName, errCode, errMessage, errCause)
                            }
                        }
                    })
                    .build()

                currentTransformer = transformer
                transformer.start(editedMediaItem, outFile.absolutePath)

                val progressHolder = ProgressHolder()
                scope.launch {
                    while (isExportingVideo) {
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            videoExportProgress = progressHolder.progress / 100f
                            updateExportNotification(context, progressHolder.progress)
                        }
                        delay(300)
                    }
                }

            } catch (e: Exception) {
                isExportingVideo = false
                currentTransformer = null
                cancelExportNotification(context)
                Log.e("VideoExport", "Exception during export setup", e)
                exportErrorDetails = VideoExportErrorDetails("EXCEPTION", -1, e.message ?: "Setup error", e.cause?.message)
            }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 0) {
            headlineTextColor = Color.White
            headlineBgColor = Color.Black
        } else if (selectedTab in 1..3) {
            headlineTextColor = Color.Black
            headlineBgColor = Color(0xFFFDF6EE)
        }
    }

    if (showDatePickerDialog) {
        AlertDialog(
            onDismissRequest = { showDatePickerDialog = false },
            title = { Text("नेपाली मिति छान्नुहोस् (Select Date)", color = BrandNavy, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("साल (Year):", fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { if (pickerYear > 2070) pickerYear-- }) { Text("-") }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${toNepaliDigitsStr(pickerYear)}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = { if (pickerYear < 2090) pickerYear++ }) { Text("+") }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("महिना (Month):", fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { if (pickerMonthIndex > 0) pickerMonthIndex-- else pickerMonthIndex = 11 }) { Text("<") }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(nepaliMonthsArr[pickerMonthIndex], fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = { if (pickerMonthIndex < 11) pickerMonthIndex++ else pickerMonthIndex = 0 }) { Text(">") }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("गते (Day):", fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { if (pickerDay > 1) pickerDay-- }) { Text("-") }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${toNepaliDigitsStr(pickerDay)}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = { if (pickerDay < 32) pickerDay++ }) { Text("+") }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        dateText = "${toNepaliDigitsStr(pickerYear)} ${nepaliMonthsArr[pickerMonthIndex]} ${toNepaliDigitsStr(pickerDay)} गते"
                        showDatePickerDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandRed)
                ) {
                    Text("OK", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Birgunj Darpan – Post Maker",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BrandRed)
            )
        },
        containerColor = Color(0xFF1E1E1E)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(if (isBlurDragging || isLogoDragging || isHeadlineBarDragging || isWatermarkDragging) Modifier else Modifier.verticalScroll(rememberScrollState()))
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Five Tabs Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val tabs = listOf("1 Simple", "2 Ad", "3 Mix", "4 Collage", "5 Video")
                tabs.forEachIndexed { index, tabName ->
                    val isSelected = selectedTab == index
                    Button(
                        onClick = { selectedTab = index },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) BrandRed else Color(0xFF383838)
                        ),
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(2.dp)
                    ) {
                        Text(text = tabName, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Color.White, maxLines = 1)
                    }
                }
            }

            val currentSelectedTab by rememberUpdatedState(selectedTab)
            val currentShowLogo by rememberUpdatedState(showLogo)
            val currentShowVideoLogo by rememberUpdatedState(showVideoLogo)
            val currentShowVideoLogoBg by rememberUpdatedState(showVideoLogoBg)
            val currentVideoLogoX by rememberUpdatedState(videoLogoX)
            val currentVideoLogoY by rememberUpdatedState(videoLogoY)
            val currentVideoLogoSizeDp by rememberUpdatedState(videoLogoSizeDp)
            val currentVideoUri by rememberUpdatedState(videoUri)
            val currentLogoOffset by rememberUpdatedState(logoOffset)
            val currentLogoSizeDp by rememberUpdatedState(logoSizeDp)
            val currentHeadlineBarOffset by rememberUpdatedState(headlineBarOffset)
            val currentHeadline by rememberUpdatedState(headline)
            val currentShowHeadlineBar by rememberUpdatedState(showHeadlineBar)
            val currentShowWatermark by rememberUpdatedState(showVideoTextWatermark)
            val currentWatermarkRows by rememberUpdatedState(videoWatermarkRows)
            val currentWatermarkText by rememberUpdatedState(videoWatermarkText)
            val currentWatermarkPosPct by rememberUpdatedState(videoWatermarkPositionPct)
            val currentWatermarkOffsetX by rememberUpdatedState(videoWatermarkOffsetX)
            val currentWatermarkFreeMove by rememberUpdatedState(videoWatermarkFreeMove)
            val currentVideoSelectedTool by rememberUpdatedState(videoSelectedTool)
            val currentBlurLockRatio by rememberUpdatedState(blurLockRatio)
            val currentVideoPosition by rememberUpdatedState(videoCurrentPosition)
            val currentSelectedBlurId by rememberUpdatedState(selectedBlurId)
            val currentBlurAreas by rememberUpdatedState(blurAreas)

            // Select chips above preview (Video Tab)
            if (selectedTab == 4) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Drag:", fontSize = 11.sp, color = Color.LightGray, fontWeight = FontWeight.Bold)
                    FilterChip(
                        selected = videoSelectedTool == "Logo",
                        onClick = {
                            videoSelectedTool = if (videoSelectedTool == "Logo") null else "Logo"
                        },
                        label = { Text("Logo", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandRed,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = videoSelectedTool == "Watermark",
                        onClick = {
                            videoSelectedTool = if (videoSelectedTool == "Watermark") null else "Watermark"
                        },
                        label = { Text("Watermark", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandRed,
                            selectedLabelColor = Color.White
                        )
                    )
                    if (videoSelectedTool != null) {
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            onClick = { videoSelectedTool = null },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF444444)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Done", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }
            }

            // 2. Post Preview Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(selectedRatio.ratio)
                    .border(1.dp, Color(0xFF333333), RoundedCornerShape(8.dp)),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when (selectedTab) {
                        0, 1, 2, 3 -> headlineBgColor
                        4 -> Color.Black
                        else -> headlineBgColor
                    }
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            onDrawWithContent {
                                graphicsLayer.record {
                                    this@onDrawWithContent.drawContent()
                                }
                                drawContent()
                            }
                        }
                        .background(
                            when (selectedTab) {
                                0, 1, 2, 3 -> headlineBgColor
                                4 -> Color.Black
                                else -> headlineBgColor
                            }
                        )
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (currentSelectedTab == 4 || !currentShowLogo) return@awaitEachGesture

                                    val boxWidthDp = size.width.toDp().value
                                    val boxHeightDp = size.height.toDp().value
                                    val touchXDp = down.position.x.toDp().value
                                    val touchYDp = down.position.y.toDp().value

                                    val curOffset = currentLogoOffset
                                    val curSizeVal = currentLogoSizeDp.value
                                    val logoCx = boxWidthDp / 2f + curOffset.x
                                    val logoCy = boxHeightDp / 2f + curOffset.y
                                    val halfSize = curSizeVal / 2f
                                    val margin = 24f // 24dp extra touch margin around the logo

                                    val isHit = touchXDp in (logoCx - halfSize - margin)..(logoCx + halfSize + margin) &&
                                                touchYDp in (logoCy - halfSize - margin)..(logoCy + halfSize + margin)

                                    if (!isHit) {
                                        return@awaitEachGesture
                                    }

                                    down.consume()
                                    isLogoDragging = true
                                    var trackingPointerId = down.id
                                    var prevPinchDist = -1f
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val activePointers = event.changes.filter { it.pressed }
                                            if (activePointers.isEmpty()) break

                                            if (activePointers.size >= 2) {
                                                // Two-finger pinch to resize logo
                                                val p1 = activePointers[0].position
                                                val p2 = activePointers[1].position
                                                val dist = kotlin.math.hypot(p1.x - p2.x, p1.y - p2.y)
                                                if (prevPinchDist > 0f && dist > 0f) {
                                                    val factor = dist / prevPinchDist
                                                    val newSize = (currentLogoSizeDp.value * factor).coerceIn(36f, 180f)
                                                    logoSizeDp = newSize.dp
                                                }
                                                prevPinchDist = dist
                                                activePointers.forEach { it.consume() }
                                            } else {
                                                // Single-finger drag logo
                                                prevPinchDist = -1f
                                                val change = activePointers.firstOrNull { it.id == trackingPointerId } ?: activePointers.first()
                                                trackingPointerId = change.id
                                                val pChange = change.position - change.previousPosition
                                                if (pChange != Offset.Zero) {
                                                    val dxDp = pChange.x.toDp().value
                                                    val dyDp = pChange.y.toDp().value
                                                    val curSize = currentLogoSizeDp.value
                                                    val maxOffsetX = ((boxWidthDp - curSize) / 2f).coerceAtLeast(0f)
                                                    val maxOffsetY = ((boxHeightDp - curSize) / 2f).coerceAtLeast(0f)
                                                    logoOffset = Offset(
                                                        (currentLogoOffset.x + dxDp).coerceIn(-maxOffsetX, maxOffsetX),
                                                        (currentLogoOffset.y + dyDp).coerceIn(-maxOffsetY, maxOffsetY)
                                                    )
                                                }
                                                change.consume()
                                            }
                                        }
                                    } finally {
                                        isLogoDragging = false
                                    }
                                }
                            }
                    ) {
                        val density = LocalDensity.current
                        val postWidthPx = constraints.maxWidth.toFloat()
                        val postHeightPx = constraints.maxHeight.toFloat()
                        val postWidthDp = maxWidth
                        val postHeightDp = maxHeight
                        previewWidthDp = maxWidth
                        previewHeightDp = maxHeight

                        // 1. Simple tab metrics
                        val footerHeightDp = 52.dp
                        val footerHeightPx = with(density) { footerHeightDp.toPx() }
                        val metrics0 = calculateHeadlineMetrics(headline, autoFit, headlineSizePx, headlineBold, headlineLineHeight, postWidthPx, postHeightPx, footerHeightPx, density)

                        // 2. Ad tab metrics
                        val adStripHeightDp = if (showAd) (postWidthDp / selectedAdRatio.floatVal) else 0.dp
                        val adStripHeightPx = with(density) { adStripHeightDp.toPx() }
                        val bottomCommentHeightDp = if (showBottomComment) (postHeightDp * 0.07f) else 0.dp
                        val bottomCommentHeightPx = with(density) { bottomCommentHeightDp.toPx() }
                        val dividersHeight1Px = with(density) { (if (showAd) 5.dp else 4.dp).toPx() }
                        val otherFixed1 = adStripHeightPx + bottomCommentHeightPx + dividersHeight1Px
                        val metrics1 = calculateHeadlineMetrics(headline, autoFit, headlineSizePx, headlineBold, headlineLineHeight, postWidthPx, postHeightPx, otherFixed1, density)

                        // 3. Mix tab metrics
                        val mixBottomCommentHeightDp = if (showMixBottomComment) (postHeightDp * 0.07f) else 0.dp
                        val mixBottomCommentHeightPx = with(density) { mixBottomCommentHeightDp.toPx() }
                        val dividersHeight2Px = with(density) { 4.dp.toPx() }
                        val otherFixed2 = mixBottomCommentHeightPx + dividersHeight2Px
                        val metrics2 = calculateHeadlineMetrics(headline, autoFit, headlineSizePx, headlineBold, headlineLineHeight, postWidthPx, postHeightPx, otherFixed2, density)

                        // 4. Collage tab metrics
                        val collageBottomCommentHeightDp = if (showCollageBottomComment) (postHeightDp * 0.07f) else 0.dp
                        val collageBottomCommentHeightPx = with(density) { collageBottomCommentHeightDp.toPx() }
                        val dividersHeight3Px = with(density) { 4.dp.toPx() }
                        val otherFixed3 = collageBottomCommentHeightPx + dividersHeight3Px
                        val metrics3 = calculateHeadlineMetrics(headline, autoFit, headlineSizePx, headlineBold, headlineLineHeight, postWidthPx, postHeightPx, otherFixed3, density)

                        val activeMetrics = when (selectedTab) {
                            0 -> metrics0
                            1 -> metrics1
                            2 -> metrics2
                            3 -> metrics3
                            else -> metrics0
                        }

                        LaunchedEffect(activeMetrics.isSizeReduced, activeMetrics.effectiveSizePx, selectedTab) {
                            if (selectedTab != 4) {
                                isHeadlineSizeReduced = activeMetrics.isSizeReduced
                                currentEffectiveHeadlineSizePx = activeMetrics.effectiveSizePx
                            } else {
                                isHeadlineSizeReduced = false
                            }
                        }

                        when (selectedTab) {
                            0 -> {
                                // =================== 1. SIMPLE TAB ===================
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .background(Color(0xFF2C3E50))
                                    ) {
                                        if (selectedImageUri != null) {
                                            AsyncImage(
                                                model = selectedImageUri,
                                                contentDescription = "Uploaded Photo",
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer(
                                                        scaleX = zoom,
                                                        scaleY = zoom,
                                                        translationX = offsetX,
                                                        translationY = offsetY
                                                    ),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            if (!isExporting) {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(text = "Photo upload karo", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
                                                }
                                            }
                                        }

                                        Box(modifier = Modifier.fillMaxSize().border(2.dp, Color.White.copy(alpha = 0.8f)))
                                        Box(modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter).background(BrandRed))

                                        Column(modifier = Modifier.padding(8.dp).align(Alignment.TopStart)) {
                                            Surface(color = Color(0xFF111111).copy(alpha = 0.9f), shape = RoundedCornerShape(4.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                                                    Box(modifier = Modifier.width(3.dp).height(12.dp).background(BrandRed))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(text = "BIRGUNJ DARPAN", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Surface(color = BrandRed, shape = RoundedCornerShape(4.dp)) {
                                                Text(text = dateText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }

                                        Column(modifier = Modifier.padding(start = 8.dp, top = 80.dp).align(Alignment.TopStart), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            SocialIconCircle("f", Color(0xFF1877F2), 20)
                                            SocialIconCircle("ig", Color(0xFFE1306C), 20)
                                            SocialIconCircle("▶", Color(0xFFFF0000), 20)
                                            SocialIconCircle("♪", Color.Black, 20)
                                            SocialIconCircle("𝕏", Color.Black, 20)
                                        }
                                    }

                                    // Headline Area - strictly sized to measured text + padding
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(metrics0.headlineAreaHeightDp)
                                            .background(headlineBgColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (headline.isNotBlank()) {
                                            Text(
                                                text = parseHighlightsHeadline(headline, headlineTextColor, starWordColor),
                                                color = headlineTextColor,
                                                fontSize = metrics0.effectiveFontSizeSp,
                                                fontWeight = if (headlineBold) FontWeight.Bold else FontWeight.Normal,
                                                textAlign = TextAlign.Center,
                                                lineHeight = metrics0.effectiveLineHeightSp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = metrics0.horizontalPaddingDp)
                                            )
                                        }
                                    }

                                    // Footer (Fixed Height)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(footerHeightDp)
                                            .background(headlineBgColor)
                                            .padding(horizontal = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Divider(color = Color(0xFF444444), thickness = 1.dp, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
                                        Text(text = "www.birgunjdarpan.com", color = headlineTextColor.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                SmallSocialCircle("f", Color(0xFF1877F2), 16)
                                                SmallSocialCircle("ig", Color(0xFFE1306C), 16)
                                                SmallSocialCircle("▶", Color(0xFFFF0000), 16)
                                                SmallSocialCircle("♪", Color.Black, 16)
                                                SmallSocialCircle("𝕏", Color.Black, 16)
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(text = socialHandle, color = headlineTextColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                            1 -> {
                                // =================== 2. AD TAB ===================
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .background(Color(0xFF2C3E50))
                                    ) {
                                        if (selectedImageUri != null) {
                                            AsyncImage(
                                                model = selectedImageUri,
                                                contentDescription = "Uploaded Photo",
                                                modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = offsetX, translationY = offsetY),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Text(text = "Photo upload karo", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
                                            }
                                        }

                                        Box(modifier = Modifier.fillMaxSize().border(2.dp, Color.White.copy(alpha = 0.8f)))

                                        Column(modifier = Modifier.padding(8.dp).align(Alignment.TopStart)) {
                                            Surface(color = Color(0xFF111111).copy(alpha = 0.9f), shape = RoundedCornerShape(4.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                                                    Box(modifier = Modifier.width(3.dp).height(12.dp).background(BrandRed))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(text = "BIRGUNJ DARPAN", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Surface(color = BrandRed, shape = RoundedCornerShape(4.dp)) {
                                                Text(text = dateText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }

                                        Column(modifier = Modifier.padding(start = 8.dp, top = 80.dp).align(Alignment.TopStart), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            SocialIconCircle("f", Color(0xFF1877F2), 20)
                                            SocialIconCircle("ig", Color(0xFFE1306C), 20)
                                            SocialIconCircle("▶", Color(0xFFFF0000), 20)
                                            SocialIconCircle("♪", Color.Black, 20)
                                            SocialIconCircle("𝕏", Color.Black, 20)
                                        }

                                        Surface(
                                            color = Color.White,
                                            shape = RoundedCornerShape(20.dp),
                                            modifier = Modifier.align(Alignment.BottomCenter).offset(y = 10.dp),
                                            shadowElevation = 4.dp
                                        ) {
                                            Text(text = "www.birgunjdarpan.com", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp))
                                        }
                                    }

                                    Divider(color = BrandRed, thickness = 2.dp)

                                    if (showAd) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().height(adStripHeightDp).background(adStripBgColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selectedAdImageUri != null) {
                                                AsyncImage(model = selectedAdImageUri, contentDescription = "Ad Banner", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                            }
                                        }
                                        Divider(color = Color(0xFF444444), thickness = 1.dp)
                                    }

                                    // Headline Area
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(metrics1.headlineAreaHeightDp)
                                            .background(headlineBgColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (headline.isNotBlank()) {
                                            Text(
                                                text = parseHighlightsHeadline(headline, headlineTextColor, starWordColor),
                                                color = headlineTextColor,
                                                fontSize = metrics1.effectiveFontSizeSp,
                                                fontWeight = if (headlineBold) FontWeight.Bold else FontWeight.Normal,
                                                textAlign = TextAlign.Center,
                                                lineHeight = metrics1.effectiveLineHeightSp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = metrics1.horizontalPaddingDp)
                                            )
                                        }
                                    }

                                    Divider(color = BrandRed, thickness = 2.dp)

                                    if (showBottomComment) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().height(bottomCommentHeightDp).background(bottomBarColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = bottomCommentText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp))
                                        }
                                    }
                                }
                            }
                            2 -> {
                                // =================== 3. MIX TAB ===================
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .background(Color(0xFF2C3E50))
                                    ) {
                                        if (mixLayoutMode == MixLayoutMode.SIDE_BY_SIDE) {
                                            Row(modifier = Modifier.fillMaxSize()) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .weight(mixLeftWidthFraction)
                                                        .background(Color(0xFF1E272C)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (mixImageUri1 != null) {
                                                        AsyncImage(
                                                            model = mixImageUri1,
                                                            contentDescription = "Photo 1",
                                                            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = mixZoom1, scaleY = mixZoom1, translationX = mixOffsetX1, translationY = mixOffsetY1),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    } else {
                                                        Text(text = "Photo 1", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .width(6.dp)
                                                        .background(Color.White)
                                                )

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .weight(1f - mixLeftWidthFraction)
                                                        .background(Color(0xFF243038)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (mixImageUri2 != null) {
                                                        AsyncImage(
                                                            model = mixImageUri2,
                                                            contentDescription = "Photo 2",
                                                            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = mixZoom2, scaleY = mixZoom2, translationX = mixOffsetX2, translationY = mixOffsetY2),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    } else {
                                                        Text(text = "Photo 2", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        } else {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .weight(0.5f)
                                                        .background(Color(0xFF1E272C)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (mixImageUri1 != null) {
                                                        AsyncImage(
                                                            model = mixImageUri1,
                                                            contentDescription = "Photo 1",
                                                            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = mixZoom1, scaleY = mixZoom1, translationX = mixOffsetX1, translationY = mixOffsetY1),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    } else {
                                                        Text(text = "Photo 1", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .background(Color.White)
                                                )

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .weight(0.5f)
                                                        .background(Color(0xFF243038)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (mixImageUri2 != null) {
                                                        AsyncImage(
                                                            model = mixImageUri2,
                                                            contentDescription = "Photo 2",
                                                            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = mixZoom2, scaleY = mixZoom2, translationX = mixOffsetX2, translationY = mixOffsetY2),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    } else {
                                                        Text(text = "Photo 2", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }

                                        Box(modifier = Modifier.fillMaxSize().border(2.dp, Color.White.copy(alpha = 0.8f)))

                                        Column(modifier = Modifier.padding(8.dp).align(Alignment.TopStart)) {
                                            Surface(color = Color(0xFF111111).copy(alpha = 0.9f), shape = RoundedCornerShape(4.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                                                    Box(modifier = Modifier.width(3.dp).height(12.dp).background(BrandRed))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(text = "BIRGUNJ DARPAN", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Surface(color = BrandRed, shape = RoundedCornerShape(4.dp)) {
                                                Text(text = dateText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }

                                        Column(modifier = Modifier.padding(start = 8.dp, top = 80.dp).align(Alignment.TopStart), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            SocialIconCircle("f", Color(0xFF1877F2), 20)
                                            SocialIconCircle("ig", Color(0xFFE1306C), 20)
                                            SocialIconCircle("▶", Color(0xFFFF0000), 20)
                                            SocialIconCircle("♪", Color.Black, 20)
                                            SocialIconCircle("𝕏", Color.Black, 20)
                                        }

                                        Surface(
                                            color = Color.White,
                                            shape = RoundedCornerShape(20.dp),
                                            modifier = Modifier.align(Alignment.BottomCenter).offset(y = 10.dp),
                                            shadowElevation = 4.dp
                                        ) {
                                            Text(text = "www.birgunjdarpan.com", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp))
                                        }
                                    }

                                    Divider(color = BrandRed, thickness = 2.dp)

                                    // Headline Area
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(metrics2.headlineAreaHeightDp)
                                            .background(headlineBgColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (headline.isNotBlank()) {
                                            Text(
                                                text = parseHighlightsHeadline(headline, headlineTextColor, starWordColor),
                                                color = headlineTextColor,
                                                fontSize = metrics2.effectiveFontSizeSp,
                                                fontWeight = if (headlineBold) FontWeight.Bold else FontWeight.Normal,
                                                textAlign = TextAlign.Center,
                                                lineHeight = metrics2.effectiveLineHeightSp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = metrics2.horizontalPaddingDp)
                                            )
                                        }
                                    }

                                    Divider(color = BrandRed, thickness = 2.dp)

                                    if (showMixBottomComment) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(mixBottomCommentHeightDp)
                                                .background(bottomBarColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = bottomCommentText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp))
                                        }
                                    }
                                }
                            }
                            3 -> {
                                // =================== 4. COLLAGE TAB ===================
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .background(Color(0xFF2C3E50))
                                    ) {
                                        CollageLayoutRenderer(
                                            count = collagePhotoCount,
                                            layoutIndex = collageLayoutIndex,
                                            photos = collagePhotos,
                                            zooms = collageZooms,
                                            offsetsX = collageOffsetsX,
                                            offsetsY = collageOffsetsY,
                                            gap = collageGapWidth,
                                            gapColor = collageGapColor,
                                            bigSize = collageBigPhotoSize,
                                            selectedSlot = selectedCollageSlot,
                                            isExporting = isExporting,
                                            onSelectSlot = { selectedCollageSlot = it }
                                        )

                                        Box(modifier = Modifier.fillMaxSize().border(2.dp, Color.White.copy(alpha = 0.8f)))

                                        Column(modifier = Modifier.padding(8.dp).align(Alignment.TopStart)) {
                                            Surface(color = Color(0xFF111111).copy(alpha = 0.9f), shape = RoundedCornerShape(4.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                                                    Box(modifier = Modifier.width(3.dp).height(12.dp).background(BrandRed))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(text = "BIRGUNJ DARPAN", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Surface(color = BrandRed, shape = RoundedCornerShape(4.dp)) {
                                                Text(text = dateText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }

                                        Column(modifier = Modifier.padding(start = 8.dp, top = 80.dp).align(Alignment.TopStart), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            SocialIconCircle("f", Color(0xFF1877F2), 20)
                                            SocialIconCircle("ig", Color(0xFFE1306C), 20)
                                            SocialIconCircle("▶", Color(0xFFFF0000), 20)
                                            SocialIconCircle("♪", Color.Black, 20)
                                            SocialIconCircle("𝕏", Color.Black, 20)
                                        }

                                        Surface(
                                            color = Color.White,
                                            shape = RoundedCornerShape(20.dp),
                                            modifier = Modifier.align(Alignment.BottomCenter).offset(y = 10.dp),
                                            shadowElevation = 4.dp
                                        ) {
                                            Text(text = "www.birgunjdarpan.com", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp))
                                        }
                                    }

                                    Divider(color = BrandRed, thickness = 2.dp)

                                    // Headline Area
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(metrics3.headlineAreaHeightDp)
                                            .background(headlineBgColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (headline.isNotBlank()) {
                                            Text(
                                                text = parseHighlightsHeadline(headline, headlineTextColor, starWordColor),
                                                color = headlineTextColor,
                                                fontSize = metrics3.effectiveFontSizeSp,
                                                fontWeight = if (headlineBold) FontWeight.Bold else FontWeight.Normal,
                                                textAlign = TextAlign.Center,
                                                lineHeight = metrics3.effectiveLineHeightSp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = metrics3.horizontalPaddingDp)
                                            )
                                        }
                                    }

                                    Divider(color = BrandRed, thickness = 2.dp)

                                    if (showCollageBottomComment) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(collageBottomCommentHeightDp)
                                                .background(bottomBarColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = collageBottomCommentText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp))
                                        }
                                    }
                                }
                            }
                        4 -> {
                            // =================== 5. VIDEO TAB ===================
                            Box(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                LaunchedEffect(postWidthDp, postHeightDp) {
                                    val postW = postWidthDp.value
                                    val postH = postHeightDp.value
                                    if (videoLogoSizeDp.value <= 0f || videoLogoX < 0f || videoLogoY < 0f || videoLogoX > postW || videoLogoY > postH) {
                                        videoLogoX = 24f
                                        videoLogoY = 24f
                                        videoLogoSizeDp = (postW * 0.17f).dp
                                        showVideoLogo = true
                                        showVideoLogoBg = true
                                    }
                                }
                                // 1. Video Player filling the whole post (cover-fit) with rounded corners and thin dark border
                                if (videoUri != null) {
                                    AndroidView(
                                        factory = { ctx ->
                                            PlayerView(ctx).apply {
                                                player = exoPlayer
                                                useController = false
                                                isClickable = false
                                                isFocusable = false
                                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, Color(0xFF333333), RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    if (!isExporting) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0xFF1E272C)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = "Choose video to start", color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                // 2. Blur Areas with visual handles and size labels
                                blurAreas.forEach { blur ->
                                    val isActive = (videoCurrentPosition in blur.fromTimeMs..blur.toTimeMs) || blur.wholeVideo
                                    if (isActive) {
                                        val isSelected = (selectedBlurId == blur.id)
                                        Box(
                                            modifier = Modifier
                                                .offset(x = blur.x.dp, y = blur.y.dp)
                                                .size(blur.width.dp, blur.height.dp)
                                                .then(
                                                    if (blur.shape == BlurShape.OVAL) Modifier.clip(CircleShape) else Modifier.clip(RoundedCornerShape(4.dp))
                                                )
                                                .background(
                                                    if (blur.style == BlurStyle.SOFT_BLUR) {
                                                        Color.White.copy(alpha = 0.3f + blur.strength * 0.4f)
                                                    } else {
                                                        Color.DarkGray.copy(alpha = 0.7f)
                                                    }
                                                )
                                                .then(
                                                    if (isSelected && !isExporting) {
                                                        Modifier.border(2.dp, Color.Blue, if (blur.shape == BlurShape.OVAL) CircleShape else RoundedCornerShape(4.dp))
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                        ) {
                                            if (blur.style == BlurStyle.MOSAIC) {
                                                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                                                    Text("Mosaic", color = Color.White, fontSize = 9.sp)
                                                }
                                            } else {
                                                Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.25f)))
                                            }

                                            // Size label when selected
                                            if (isSelected && !isExporting) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .offset(y = (-22).dp)
                                                        .background(Color.Blue.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "${blur.width.toInt()} x ${blur.height.toInt()}",
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }

                                            // 4 Corner Handles: 56dp touch area, 14dp radius (28dp size) blue circle with white border
                                            if (isSelected && !isExporting) {
                                                // TL Handle
                                                Box(
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .align(Alignment.TopStart)
                                                        .offset(x = (-28).dp, y = (-28).dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .background(Color.Blue, CircleShape)
                                                            .border(2.dp, Color.White, CircleShape)
                                                    )
                                                }

                                                // TR Handle
                                                Box(
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .align(Alignment.TopEnd)
                                                        .offset(x = 28.dp, y = (-28).dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .background(Color.Blue, CircleShape)
                                                            .border(2.dp, Color.White, CircleShape)
                                                    )
                                                }

                                                // BL Handle
                                                Box(
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .align(Alignment.BottomStart)
                                                        .offset(x = (-28).dp, y = 28.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .background(Color.Blue, CircleShape)
                                                            .border(2.dp, Color.White, CircleShape)
                                                    )
                                                }

                                                // BR Handle
                                                Box(
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .align(Alignment.BottomEnd)
                                                        .offset(x = 28.dp, y = 28.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .background(Color.Blue, CircleShape)
                                                            .border(2.dp, Color.White, CircleShape)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 3. Render Text Watermark (in draw order: video, blur, watermark, ads, logo, headline bar, website bar)
                                if (showVideoTextWatermark && videoWatermarkText.isNotBlank()) {
                                    val positions = if (videoWatermarkRows == 3) listOf(0.20f, 0.58f, 0.85f) else listOf((videoWatermarkPositionPct / 100f).coerceIn(0.05f, 0.95f))
                                    Box(
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        positions.forEach { pct ->
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .align(Alignment.TopCenter)
                                                    .offset(
                                                        x = if (videoWatermarkFreeMove) videoWatermarkOffsetX.dp else 0.dp,
                                                        y = (postHeightDp * pct - (videoWatermarkSizeSp * 0.75f).dp).coerceAtLeast(0.dp)
                                                    )
                                                    .then(
                                                        if (isWatermarkDragging && !isExporting) {
                                                            Modifier.drawWithContent {
                                                                drawContent()
                                                                val stroke = Stroke(
                                                                    width = 1.5.dp.toPx(),
                                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                                                )
                                                                drawRect(
                                                                    color = Color.Cyan,
                                                                    style = stroke
                                                                )
                                                            }
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .padding(vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                val maxChars = videoWatermarkText.length.coerceAtLeast(1)
                                                val maxFitSize = (postWidthDp.value / (maxChars * 0.58f)).coerceIn(8f, 24f)
                                                val effectiveWmSize = minOf(videoWatermarkSizeSp, maxFitSize)
                                                Text(
                                                    text = videoWatermarkText,
                                                    color = videoWatermarkColor.copy(alpha = videoWatermarkOpacity),
                                                    fontSize = effectiveWmSize.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }

                                // 4. Render active video ads overlays
                                videoAdsConfig.forEach { ad ->
                                     val isAdActive = ad.enabled && ((videoCurrentPosition in ad.fromTimeMs..ad.toTimeMs) || ad.wholeVideo || ad.id == 4 || ad.id == 5 || ad.id == 6)
                                     if (isAdActive) {
                                         val adUri = adImagesMap[ad.id]
                                         when (ad.id) {
                                             1 -> { // Ad strip
                                                 Box(
                                                     modifier = Modifier
                                                         .fillMaxWidth()
                                                         .height(50.dp)
                                                         .align(if (ad.position == "Top") Alignment.TopCenter else Alignment.BottomCenter)
                                                         .background(Color.White.copy(alpha = 0.9f))
                                                 ) {
                                                     if (adUri != null) {
                                                         AsyncImage(model = adUri, contentDescription = "Ad Strip", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                                     } else {
                                                         Text("Ad Strip Banner (${ad.ratio})", color = Color.Black, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
                                                     }
                                                 }
                                             }
                                             2 -> { // Sponsor badge
                                                 Box(
                                                     modifier = Modifier
                                                         .size(60.dp)
                                                         .align(if (ad.position == "Top-right") Alignment.TopEnd else Alignment.TopStart)
                                                         .padding(8.dp)
                                                         .background(Color.White, RoundedCornerShape(4.dp)),
                                                     contentAlignment = Alignment.Center
                                                 ) {
                                                     if (adUri != null) {
                                                         AsyncImage(model = adUri, contentDescription = "Sponsor Badge", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                                     } else {
                                                         Text("Badge", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                     }
                                                 }
                                             }
                                             3 -> { // Ticker
                                                 Box(
                                                     modifier = Modifier
                                                         .fillMaxWidth()
                                                         .height(28.dp)
                                                         .align(Alignment.BottomCenter)
                                                         .background(BrandRed.copy(alpha = 0.9f)),
                                                     contentAlignment = Alignment.CenterStart
                                                 ) {
                                                     Text(text = "  📢 ${ad.tickerText}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                 }
                                             }
                                             7 -> { // Picture-in-picture
                                                 Box(
                                                     modifier = Modifier
                                                         .size(120.dp, 68.dp)
                                                         .align(Alignment.BottomEnd)
                                                         .padding(8.dp)
                                                         .background(Color.Black, RoundedCornerShape(4.dp))
                                                         .border(1.dp, Color.White, RoundedCornerShape(4.dp)),
                                                     contentAlignment = Alignment.Center
                                                 ) {
                                                     if (adUri != null) {
                                                         AsyncImage(model = adUri, contentDescription = "PiP", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                                     } else {
                                                         Text("PiP 16:9", color = Color.White, fontSize = 10.sp)
                                                     }
                                                 }
                                             }
                                             8 -> { // Watermark
                                                 Box(
                                                     modifier = Modifier
                                                         .size(80.dp)
                                                         .align(Alignment.Center)
                                                         .background(Color.White.copy(alpha = ad.opacity), CircleShape),
                                                     contentAlignment = Alignment.Center
                                                 ) {
                                                     if (adUri != null) {
                                                         AsyncImage(model = adUri, contentDescription = "Watermark", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                                     } else {
                                                         Text("Watermark", color = Color.Black.copy(alpha = ad.opacity + 0.3f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                     }
                                                 }
                                             }
                                         }
                                     }
                                 }



                                  // 3. Top-Right: Red Date Badge with white text
                                Column(
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .align(Alignment.TopEnd),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Surface(color = BrandRed, shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            text = dateText,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                // 4. Bottom container holding Headline Bar, Comment Bar, and Website Bar with vertical drag offset
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .offset(y = headlineBarOffset.y.dp)
                                ) {
                                    if (showHeadlineBar && headline.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .wrapContentHeight()
                                                .then(
                                                    if (isHeadlineBarDragging && !isExporting) {
                                                        Modifier.border(1.dp, Color.Cyan, RoundedCornerShape(4.dp))
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .background(headlineBarBgColor.copy(alpha = headlineBarAlpha))
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().wrapContentHeight(),
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Divider(color = BrandRed, thickness = 1.dp)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .wrapContentHeight()
                                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    val len = headline.length
                                                    val calcSize = if (autoFit) {
                                                        when {
                                                            len > 80 -> 14.sp
                                                            len > 40 -> 16.sp
                                                            else -> 19.sp
                                                        }
                                                    } else {
                                                        headlineSizeSp.sp
                                                    }

                                                    Text(
                                                        text = parseHighlightsHeadline(headline, headlineBarTextColor, starWordColor),
                                                        color = headlineBarTextColor,
                                                        fontSize = calcSize,
                                                        fontWeight = FontWeight.Bold,
                                                        textAlign = TextAlign.Center,
                                                        lineHeight = (calcSize.value * 1.25f).sp
                                                    )
                                                }
                                                Divider(color = BrandRed, thickness = 1.dp)
                                            }
                                        }
                                    }

                                    if (showVideoBottomComment) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFF333333).copy(alpha = 0.9f))
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = videoBottomCommentText,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        Divider(color = BrandRed, thickness = 1.dp)
                                    }

                                    if (showWebsiteBar) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFF1E1E1E).copy(alpha = 0.95f))
                                        ) {
                                            Divider(color = BrandRed, thickness = 1.dp)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = websiteBarText,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }

                                // 7. Video Logo (drawn on top of video, ads, watermark, headline bar, and footer)
                                if (showVideoLogo) {
                                    Box(
                                        modifier = Modifier
                                            .offset(
                                                x = videoLogoX.dp,
                                                y = videoLogoY.dp
                                            )
                                            .size(videoLogoSizeDp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .then(
                                                if (isLogoDragging && !isExporting) {
                                                    Modifier.drawWithContent {
                                                        drawContent()
                                                        val stroke = Stroke(
                                                            width = 2.dp.toPx(),
                                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                                                        )
                                                        drawRoundRect(
                                                            color = Color.Red,
                                                            size = size,
                                                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                                            style = stroke
                                                        )
                                                    }
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .then(
                                                if (showVideoLogoBg) {
                                                    Modifier
                                                        .background(Color.White, RoundedCornerShape(8.dp))
                                                        .border(2.dp, Color.White, RoundedCornerShape(8.dp))
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .padding(2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.logo),
                                            contentDescription = "Birgunj Darpan Logo",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                }

                                // 8. Transparent Touch Overlay on top of all Tab 4 layers (zIndex = 100f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .zIndex(100f)
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val boxWidthDp = size.width.toDp().value
                                                val boxHeightDp = size.height.toDp().value
                                                val touchXDp = down.position.x.toDp().value
                                                val touchYDp = down.position.y.toDp().value

                                                var target = 0 // 0: None, 1..4: Blur handles, 5: Blur move, 7: Logo, 8: Headline bar, 9: Watermark
                                                var targetBlurId: Int? = null

                                                // 1. Tool chip override: if tool is explicitly selected from chips above preview, drag anywhere routes to that tool
                                                if (currentVideoSelectedTool == "Logo" && currentShowVideoLogo) {
                                                    target = 7
                                                } else if (currentVideoSelectedTool == "Watermark" && currentShowWatermark && currentWatermarkText.isNotBlank()) {
                                                    target = 9
                                                } else {
                                                    // 2. Hit-test in priority order: Blur handles -> Blur body -> Other blurs -> Logo -> Watermark -> Headline bar -> None

                                                    // Check Blur handles and body of currently selected blur
                                                    val activeBlur = currentBlurAreas.find { b ->
                                                        b.id == currentSelectedBlurId && ((currentVideoPosition in b.fromTimeMs..b.toTimeMs) || b.wholeVideo)
                                                    }

                                                    if (activeBlur != null) {
                                                        val bx = activeBlur.x
                                                        val by = activeBlur.y
                                                        val bw = activeBlur.width
                                                        val bh = activeBlur.height
                                                        val handleRadius = 28f // 56dp touch area centered on corner

                                                        if (kotlin.math.hypot(touchXDp - bx, touchYDp - by) <= handleRadius) {
                                                            target = 1 // TL
                                                            targetBlurId = activeBlur.id
                                                        } else if (kotlin.math.hypot(touchXDp - (bx + bw), touchYDp - by) <= handleRadius) {
                                                            target = 2 // TR
                                                            targetBlurId = activeBlur.id
                                                        } else if (kotlin.math.hypot(touchXDp - bx, touchYDp - (by + bh)) <= handleRadius) {
                                                            target = 3 // BL
                                                            targetBlurId = activeBlur.id
                                                        } else if (kotlin.math.hypot(touchXDp - (bx + bw), touchYDp - (by + bh)) <= handleRadius) {
                                                            target = 4 // BR
                                                            targetBlurId = activeBlur.id
                                                        } else if (touchXDp in bx..(bx + bw) && touchYDp in by..(by + bh)) {
                                                            target = 5 // Move
                                                            targetBlurId = activeBlur.id
                                                        }
                                                    }

                                                    // Check other blur areas
                                                    if (target == 0) {
                                                        val otherBlur = currentBlurAreas.reversed().firstOrNull { b ->
                                                            ((currentVideoPosition in b.fromTimeMs..b.toTimeMs) || b.wholeVideo) &&
                                                                touchXDp in b.x..(b.x + b.width) && touchYDp in b.y..(b.y + b.height)
                                                        }
                                                        if (otherBlur != null) {
                                                            selectedBlurId = otherBlur.id
                                                            target = 5
                                                            targetBlurId = otherBlur.id
                                                        }
                                                    }

                                                    // Check Logo (touch area = logo box + 24dp margin)
                                                    if (target == 0 && currentShowVideoLogo) {
                                                        val left = currentVideoLogoX
                                                        val top = currentVideoLogoY
                                                        val curSizeVal = currentVideoLogoSizeDp.value
                                                        val margin = 24f

                                                        if (touchXDp in (left - margin)..(left + curSizeVal + margin) &&
                                                            touchYDp in (top - margin)..(top + curSizeVal + margin)) {
                                                            target = 7
                                                        }
                                                    }

                                                    // Check Watermark row (touch area = whole row across video with height at least 56dp: abs(touchYDp - wmY) <= 28f)
                                                    if (target == 0 && currentShowWatermark && currentWatermarkText.isNotBlank()) {
                                                        val positions = if (currentWatermarkRows == 3) listOf(0.20f, 0.58f, 0.85f) else listOf((currentWatermarkPosPct / 100f).coerceIn(0.05f, 0.95f))
                                                        val isHit = positions.any { pct ->
                                                            val wmY = boxHeightDp * pct
                                                            kotlin.math.abs(touchYDp - wmY) <= 28f
                                                        }
                                                        if (isHit) {
                                                            target = 9
                                                        }
                                                    }

                                                    // Check Headline bar
                                                    if (target == 0 && currentShowHeadlineBar && currentHeadline.isNotBlank()) {
                                                        val hbTop = boxHeightDp - 140f + currentHeadlineBarOffset.y
                                                        if (touchYDp in hbTop..(boxHeightDp + currentHeadlineBarOffset.y)) {
                                                            target = 8
                                                        }
                                                    }
                                                }

                                                // If nothing was hit, return immediately and do NOT consume, letting parent scroll
                                                if (target == 0) {
                                                    return@awaitEachGesture
                                                }

                                                down.consume()
                                                when (target) {
                                                    1, 2, 3, 4, 5 -> isBlurDragging = true
                                                    7 -> isLogoDragging = true
                                                    8 -> isHeadlineBarDragging = true
                                                    9 -> isWatermarkDragging = true
                                                }

                                                var trackingPointerId = down.id
                                                var prevPinchDist = -1f

                                                try {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val activePointers = event.changes.filter { it.pressed }
                                                        if (activePointers.isEmpty()) break

                                                        if (activePointers.size >= 2) {
                                                            val p1 = activePointers[0].position
                                                            val p2 = activePointers[1].position
                                                            val dist = kotlin.math.hypot(p1.x - p2.x, p1.y - p2.y)

                                                            if (target == 7) {
                                                                // Pinch resizes logo
                                                                if (prevPinchDist > 0f && dist > 0f) {
                                                                    val factor = dist / prevPinchDist
                                                                    val newSize = (currentVideoLogoSizeDp.value * factor).coerceIn(36f, 180f)
                                                                    videoLogoSizeDp = newSize.dp
                                                                }
                                                            } else if (target == 9) {
                                                                // Pinch resizes watermark
                                                                if (prevPinchDist > 0f && dist > 0f) {
                                                                    val factor = dist / prevPinchDist
                                                                    videoWatermarkSizeSp = (videoWatermarkSizeSp * factor).coerceIn(8f, 36f)
                                                                }
                                                            } else if (target in 1..5) {
                                                                // Pinch resizes blur
                                                                if (prevPinchDist > 0f && dist > 0f) {
                                                                    val factor = dist / prevPinchDist
                                                                    val bIdx = blurAreas.indexOfFirst { it.id == currentSelectedBlurId }
                                                                    if (bIdx >= 0) {
                                                                        val b = blurAreas[bIdx]
                                                                        val newW = (b.width * factor).coerceIn(24f, boxWidthDp)
                                                                        val newH = (b.height * factor).coerceIn(24f, boxHeightDp)
                                                                        blurAreas[bIdx] = b.copy(width = newW, height = newH)
                                                                    }
                                                                }
                                                            }
                                                            prevPinchDist = dist
                                                            activePointers.forEach { it.consume() }
                                                        } else {
                                                            prevPinchDist = -1f
                                                            val change = activePointers.firstOrNull { it.id == trackingPointerId } ?: activePointers.first()
                                                            trackingPointerId = change.id
                                                            val pChange = change.position - change.previousPosition
                                                            change.consume()

                                                            if (pChange != Offset.Zero) {
                                                                val dxDp = pChange.x.toDp().value
                                                                val dyDp = pChange.y.toDp().value

                                                                when (target) {
                                                                    7 -> {
                                                                        // Drag Logo
                                                                        val curSize = currentVideoLogoSizeDp.value
                                                                        val maxLogoX = (boxWidthDp - curSize).coerceAtLeast(0f)
                                                                        val maxLogoY = (boxHeightDp - curSize).coerceAtLeast(0f)
                                                                        videoLogoX = (currentVideoLogoX + dxDp).coerceIn(0f, maxLogoX)
                                                                        videoLogoY = (currentVideoLogoY + dyDp).coerceIn(0f, maxLogoY)
                                                                    }
                                                                    9 -> {
                                                                        // Drag Watermark (vertical always, horizontal if free move)
                                                                        val deltaPct = (dyDp / boxHeightDp) * 100f
                                                                        videoWatermarkPositionPct = (currentWatermarkPosPct + deltaPct).coerceIn(0f, 100f)
                                                                        val maxWmOffsetX = boxWidthDp / 2f
                                                                        videoWatermarkOffsetX = (currentWatermarkOffsetX + dxDp).coerceIn(-maxWmOffsetX, maxWmOffsetX)
                                                                    }
                                                                    8 -> {
                                                                        // Drag Headline Bar
                                                                        headlineBarOffset = Offset(
                                                                            headlineBarOffset.x,
                                                                            (headlineBarOffset.y + dyDp).coerceIn(-boxHeightDp * 0.4f, boxHeightDp * 0.2f)
                                                                        )
                                                                    }
                                                                    5 -> {
                                                                        // Drag Blur Body
                                                                        val bIdx = blurAreas.indexOfFirst { it.id == targetBlurId }
                                                                        if (bIdx >= 0) {
                                                                            val b = blurAreas[bIdx]
                                                                            val newX = (b.x + dxDp).coerceIn(0f, boxWidthDp - b.width)
                                                                            val newY = (b.y + dyDp).coerceIn(0f, boxHeightDp - b.height)
                                                                            blurAreas[bIdx] = b.copy(x = newX, y = newY)
                                                                        }
                                                                    }
                                                                    1 -> {
                                                                        // Resize TL
                                                                        val bIdx = blurAreas.indexOfFirst { it.id == targetBlurId }
                                                                        if (bIdx >= 0) {
                                                                            val b = blurAreas[bIdx]
                                                                            val newW = (b.width - dxDp).coerceIn(24f, boxWidthDp)
                                                                            val newH = if (currentBlurLockRatio) newW else (b.height - dyDp).coerceIn(24f, boxHeightDp)
                                                                            val newX = (b.x + (b.width - newW)).coerceIn(0f, boxWidthDp - 24f)
                                                                            val newY = (b.y + (b.height - newH)).coerceIn(0f, boxHeightDp - 24f)
                                                                            blurAreas[bIdx] = b.copy(x = newX, y = newY, width = newW, height = newH)
                                                                        }
                                                                    }
                                                                    2 -> {
                                                                        // Resize TR
                                                                        val bIdx = blurAreas.indexOfFirst { it.id == targetBlurId }
                                                                        if (bIdx >= 0) {
                                                                            val b = blurAreas[bIdx]
                                                                            val newW = (b.width + dxDp).coerceIn(24f, boxWidthDp - b.x)
                                                                            val newH = if (currentBlurLockRatio) newW else (b.height - dyDp).coerceIn(24f, boxHeightDp)
                                                                            val newY = (b.y + (b.height - newH)).coerceIn(0f, boxHeightDp - 24f)
                                                                            blurAreas[bIdx] = b.copy(y = newY, width = newW, height = newH)
                                                                        }
                                                                    }
                                                                    3 -> {
                                                                        // Resize BL
                                                                        val bIdx = blurAreas.indexOfFirst { it.id == targetBlurId }
                                                                        if (bIdx >= 0) {
                                                                            val b = blurAreas[bIdx]
                                                                            val newW = (b.width - dxDp).coerceIn(24f, boxWidthDp)
                                                                            val newH = if (currentBlurLockRatio) newW else (b.height + dyDp).coerceIn(24f, boxHeightDp - b.y)
                                                                            val newX = (b.x + (b.width - newW)).coerceIn(0f, boxWidthDp - 24f)
                                                                            blurAreas[bIdx] = b.copy(x = newX, width = newW, height = newH)
                                                                        }
                                                                    }
                                                                    4 -> {
                                                                        // Resize BR
                                                                        val bIdx = blurAreas.indexOfFirst { it.id == targetBlurId }
                                                                        if (bIdx >= 0) {
                                                                            val b = blurAreas[bIdx]
                                                                            val newW = (b.width + dxDp).coerceIn(24f, boxWidthDp - b.x)
                                                                            val newH = if (currentBlurLockRatio) newW else (b.height + dyDp).coerceIn(24f, boxHeightDp - b.y)
                                                                            blurAreas[bIdx] = b.copy(width = newW, height = newH)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                } finally {
                                                    isBlurDragging = false
                                                    isLogoDragging = false
                                                    isHeadlineBarDragging = false
                                                    isWatermarkDragging = false
                                                }
                                            }
                                        }
                                )
                            }
                        }
                    }

                    // Free Draggable Logo Container
                    if (selectedTab != 4 && showLogo) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset(
                                    x = logoOffset.x.dp,
                                    y = logoOffset.y.dp
                                )
                                .size(logoSizeDp)
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (isLogoDragging && !isExporting) {
                                        Modifier.drawWithContent {
                                            drawContent()
                                            val stroke = Stroke(
                                                width = 2.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                                            )
                                            drawRoundRect(
                                                color = Color.Red,
                                                size = size,
                                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                                style = stroke
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(
                                    if (showLogoBg) {
                                        Modifier
                                            .background(Color.White)
                                            .border(2.dp, Color.White, RoundedCornerShape(8.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo),
                                contentDescription = "Birgunj Darpan Logo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
            }
        }

            Spacer(modifier = Modifier.height(8.dp))

            // Video Playback Controls (if tab 5 Video)
            if (selectedTab == 4) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2B2B2B))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            ) {
                                Icon(
                                    imageVector = if (videoIsPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.White
                                )
                            }
                            val curSec = (videoCurrentPosition / 1000) % 60
                            val curMin = (videoCurrentPosition / 1000) / 60
                            val durSec = (videoDuration / 1000) % 60
                            val durMin = (videoDuration / 1000) / 60
                            Text(
                                text = String.format("%02d:%02d / %02d:%02d", curMin, curSec, durMin, durSec),
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }

                        Slider(
                            value = videoCurrentPosition.toFloat().coerceIn(0f, videoDuration.toFloat()),
                            onValueChange = { newVal ->
                                exoPlayer.seekTo(newVal.toLong())
                            },
                            valueRange = 0f..videoDuration.toFloat()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 3. Download & Share Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (selectedTab == 4) {
                            startVideoExport(false)
                        } else {
                            scope.launch {
                                isExporting = true
                                delay(60)
                                val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                                isExporting = false
                                val success = saveBitmapToGallery(context, bitmap)
                                if (success) {
                                    Toast.makeText(context, "Post downloaded successfully!", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Failed to download post", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandRed),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.CloudDownload, contentDescription = "Download", tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (selectedTab == 4) "Export Video" else "Download", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                Button(
                    onClick = {
                        if (selectedTab == 4) {
                            exportedVideoUri?.let { uri ->
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Video via"))
                            } ?: Toast.makeText(context, "Please export video first", Toast.LENGTH_SHORT).show()
                        } else {
                            scope.launch {
                                isExporting = true
                                delay(60)
                                val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                                isExporting = false
                                shareBitmap(context, bitmap)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandRed),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4. Quick Controls Card (Always Visible)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2B2B2B))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(text = "Quick Controls", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)

                    if (selectedTab == 0) {
                        Button(
                            onClick = { imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = if (selectedImageUri != null) "Change Photo" else "Choose Photo", color = Color.White)
                        }
                    } else if (selectedTab == 1) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = "News Photo", color = Color.White, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { adImagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = "Ad Banner", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    } else if (selectedTab == 2) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { mixImage1PickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = "Photo 1", color = Color.White, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { mixImage2PickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = "Photo 2", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    } else if (selectedTab == 3) {
                        Button(
                            onClick = { collageMultiPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = "Add photos (Multi-select)", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    } else if (selectedTab == 4) {
                        Button(
                            onClick = { videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = if (videoUri != null) "Change Video" else "Choose Video", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedTextField(
                        value = headline,
                        onValueChange = { headline = it },
                        label = { Text("Headline (*red words*)", color = Color.LightGray) },
                        placeholder = { Text("समाचारको शिर्षक लेख्नुहोस् (Headline)", color = Color.Gray) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandRed,
                            unfocusedBorderColor = Color.Gray,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        maxLines = 3
                    )

                    if (selectedTab != 4) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF333333), RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Row 1: "Size: 96 px", A-, A+, Auto fit switch, Bold switch
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val displayHeadlineSize = if (autoFit || isHeadlineSizeReduced) currentEffectiveHeadlineSizePx.toInt() else headlineSizePx.toInt()
                                    Text(
                                        text = "Size: $displayHeadlineSize px",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Button(
                                        onClick = {
                                            autoFit = false
                                            if (headlineSizePx > 40f) headlineSizePx -= 4f
                                        },
                                        modifier = Modifier
                                            .height(26.dp)
                                            .widthIn(min = 32.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF484848)),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text("A-", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = {
                                            autoFit = false
                                            if (headlineSizePx < 160f) headlineSizePx += 4f
                                        },
                                        modifier = Modifier
                                            .height(26.dp)
                                            .widthIn(min = 32.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF484848)),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text("A+", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text("Auto fit", color = Color.White, fontSize = 11.sp)
                                        Switch(
                                            checked = autoFit,
                                            onCheckedChange = { autoFit = it },
                                            modifier = Modifier.height(24.dp)
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text("Bold", color = Color.White, fontSize = 11.sp)
                                        Switch(
                                            checked = headlineBold,
                                            onCheckedChange = { headlineBold = it },
                                            modifier = Modifier.height(24.dp)
                                        )
                                    }
                                }
                            }

                            // Row 2: Size slider
                            Slider(
                                value = headlineSizePx,
                                onValueChange = {
                                    headlineSizePx = it
                                    autoFit = false
                                },
                                valueRange = 40f..160f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                            )

                            if (isHeadlineSizeReduced) {
                                Text(
                                    text = "Size reduced to fit",
                                    color = Color(0xFFFFB74D),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(start = 2.dp, top = 2.dp)
                                )
                            }
                        }
                    }

                    Column {
                        Text(text = "Aspect Ratio", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PostRatio.values().forEach { ratio ->
                                val isSelected = selectedRatio == ratio
                                Button(
                                    onClick = { selectedRatio = ratio },
                                    modifier = Modifier.weight(1f).height(32.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = if (isSelected) BrandRed else Color(0xFF383838)),
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(text = ratio.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 5. Accordion Collapsible Sections
            AccordionSection(
                title = if (selectedTab == 4) "Trim" else "Photo adjust",
                isOpen = openSection == (if (selectedTab == 4) "Trim" else "Photo adjust"),
                onToggle = {
                    val target = if (selectedTab == 4) "Trim" else "Photo adjust"
                    openSection = if (openSection == target) null else target
                }
            ) {
                if (selectedTab == 4) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "Trim Video Start & End times", color = Color.White, fontSize = 12.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { videoStartTime = videoCurrentPosition },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838))
                            ) {
                                Text("Set Start from Current", fontSize = 11.sp)
                            }
                            Button(
                                onClick = { videoEndTime = videoCurrentPosition },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838))
                            ) {
                                Text("Set End from Current", fontSize = 11.sp)
                            }
                        }
                        Text(text = "Start: ${videoStartTime / 1000}s | End: ${videoEndTime / 1000}s", color = Color.LightGray, fontSize = 11.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (selectedTab == 0) {
                            Text(text = "Zoom: ${String.format("%.2f", zoom)}x", color = Color.White, fontSize = 12.sp)
                            Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 0.5f..3f)

                            Text(text = "Left / Right: ${offsetX.toInt()}px", color = Color.White, fontSize = 12.sp)
                            Slider(value = offsetX, onValueChange = { offsetX = it }, valueRange = -300f..300f)

                            Text(text = "Up / Down: ${offsetY.toInt()}px", color = Color.White, fontSize = 12.sp)
                            Slider(value = offsetY, onValueChange = { offsetY = it }, valueRange = -300f..300f)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            val secondSecTitle = if (selectedTab == 4) "Sound" else (if (selectedTab == 3) "Collage style" else "Photos")
            AccordionSection(
                title = secondSecTitle,
                isOpen = openSection == secondSecTitle,
                onToggle = { openSection = if (openSection == secondSecTitle) null else secondSecTitle }
            ) {
                if (selectedTab == 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "Mute video sound", color = Color.White, fontSize = 13.sp)
                        Switch(checked = videoMuted, onCheckedChange = { videoMuted = it })
                    }
                } else {
                    Text(text = "Configure via Quick Controls or Photo adjust", color = Color.LightGray, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            // Blur Section (Tab 5 Video)
            if (selectedTab == 4) {
                AccordionSection(
                    title = "Blur",
                    isOpen = openSection == "Blur",
                    onToggle = { openSection = if (openSection == "Blur") null else "Blur" }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (selectedBlurId != null) {
                            Button(
                                onClick = { selectedBlurId = null },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = "Done editing blur", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = {
                                val newBlur = BlurArea(
                                    id = nextBlurId++,
                                    shape = BlurShape.RECTANGLE,
                                    style = BlurStyle.SOFT_BLUR,
                                    strength = 0.5f,
                                    x = 60f,
                                    y = 60f,
                                    width = 180f,
                                    height = 120f,
                                    wholeVideo = true,
                                    fromTimeMs = 0L,
                                    toTimeMs = videoDuration
                                )
                                blurAreas.add(newBlur)
                                selectedBlurId = newBlur.id
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = "+ Add blur", color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        if (blurAreas.isNotEmpty()) {
                            Text(text = "Select blur area to edit:", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                blurAreas.forEachIndexed { index, blur ->
                                    val isSel = selectedBlurId == blur.id
                                    Button(
                                        onClick = { selectedBlurId = blur.id },
                                        modifier = Modifier.weight(1f).height(32.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = if (isSel) BrandRed else Color(0xFF383838)),
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(text = "Blur ${index + 1}", fontSize = 11.sp, color = Color.White)
                                    }
                                }
                            }

                            val currentBlur = blurAreas.find { it.id == selectedBlurId }
                            if (currentBlur != null) {
                                Divider(color = Color(0xFF444444))

                                // Size (Width) & Height Sliders + Lock ratio
                                Text(text = "Size (Width): ${currentBlur.width.toInt()}px", color = Color.White, fontSize = 12.sp)
                                Slider(
                                    value = currentBlur.width,
                                    onValueChange = {
                                        currentBlur.width = it
                                        if (blurLockRatio && currentBlur.width > 0f) {
                                            val ratio = currentBlur.height / currentBlur.width
                                            currentBlur.height = currentBlur.width * ratio
                                        }
                                    },
                                    valueRange = 40f..360f
                                )

                                Text(text = "Height: ${currentBlur.height.toInt()}px", color = Color.White, fontSize = 12.sp)
                                Slider(
                                    value = currentBlur.height,
                                    onValueChange = {
                                        currentBlur.height = it
                                    },
                                    valueRange = 40f..350f
                                )

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(text = "Lock ratio", color = Color.White, fontSize = 13.sp)
                                    Switch(checked = blurLockRatio, onCheckedChange = { blurLockRatio = it })
                                }

                                // Fine adjustment arrow buttons
                                Text(text = "Fine adjust position:", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                    IconButton(onClick = { currentBlur.y = (currentBlur.y - 10f).coerceAtLeast(0f) }) {
                                        Icon(imageVector = Icons.Default.KeyboardArrowUp, contentDescription = "Up", tint = Color.White)
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    IconButton(onClick = { currentBlur.x = (currentBlur.x - 10f).coerceAtLeast(0f) }) {
                                        Icon(imageVector = Icons.Default.KeyboardArrowLeft, contentDescription = "Left", tint = Color.White)
                                    }
                                    IconButton(onClick = { currentBlur.x = (currentBlur.x + 10f).coerceIn(0f, 300f) }) {
                                        Icon(imageVector = Icons.Default.KeyboardArrowRight, contentDescription = "Right", tint = Color.White)
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                    IconButton(onClick = { currentBlur.y = (currentBlur.y + 10f).coerceIn(0f, 400f) }) {
                                        Icon(imageVector = Icons.Default.KeyboardArrowDown, contentDescription = "Down", tint = Color.White)
                                    }
                                }

                                Text(text = "Shape:", color = Color.White, fontSize = 12.sp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BlurShape.values().forEach { shape ->
                                        Button(
                                            onClick = { currentBlur.shape = shape },
                                            modifier = Modifier.weight(1f).height(32.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = if (currentBlur.shape == shape) BrandRed else Color(0xFF383838))
                                        ) {
                                            Text(text = shape.name, fontSize = 11.sp, color = Color.White)
                                        }
                                    }
                                }

                                Text(text = "Style:", color = Color.White, fontSize = 12.sp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BlurStyle.values().forEach { style ->
                                        Button(
                                            onClick = { currentBlur.style = style },
                                            modifier = Modifier.weight(1f).height(32.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = if (currentBlur.style == style) BrandRed else Color(0xFF383838))
                                        ) {
                                            Text(text = if (style == BlurStyle.SOFT_BLUR) "Soft blur" else "Mosaic", fontSize = 11.sp, color = Color.White)
                                        }
                                    }
                                }

                                Text(text = "Strength: ${(currentBlur.strength * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                                Slider(value = currentBlur.strength, onValueChange = { currentBlur.strength = it }, valueRange = 0.1f..1f)

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(text = "Whole video", color = Color.White, fontSize = 13.sp)
                                    Switch(checked = currentBlur.wholeVideo, onCheckedChange = { currentBlur.wholeVideo = it })
                                }

                                if (!currentBlur.wholeVideo) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { currentBlur.fromTimeMs = videoCurrentPosition },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838))
                                        ) {
                                            Text("Set From (Current)", fontSize = 10.sp)
                                        }
                                        Button(
                                            onClick = { currentBlur.toTimeMs = videoCurrentPosition },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838))
                                        ) {
                                            Text("Set To (Current)", fontSize = 10.sp)
                                        }
                                    }
                                    Text(text = "From: ${currentBlur.fromTimeMs / 1000}s | To: ${currentBlur.toTimeMs / 1000}s", color = Color.LightGray, fontSize = 11.sp)
                                }

                                Button(
                                    onClick = {
                                        blurAreas.remove(currentBlur)
                                        selectedBlurId = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF552222)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Delete blur", color = Color.White)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (selectedTab == 4) {
                AccordionSection(
                    title = "Ads (8 types)",
                    isOpen = openSection == "Ads",
                    onToggle = { openSection = if (openSection == "Ads") null else "Ads" }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 1. Ads Summary Header
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = "Active Ads Summary:", color = BrandGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                val activeAds = videoAdsConfig.filter { it.enabled }
                                if (activeAds.isEmpty()) {
                                    Text(text = "No active ads. Enable any ad below.", color = Color.Gray, fontSize = 11.sp)
                                } else {
                                    activeAds.forEach { ad ->
                                        val timeStr = when (ad.id) {
                                            4 -> "before video, ${ad.durationSec} sec"
                                            5 -> "after video, ${ad.durationSec} sec"
                                            6 -> "at ${ad.fromTimeMs / 1000}s for ${ad.durationSec} sec"
                                            else -> if (ad.wholeVideo) "whole video" else "${ad.fromTimeMs / 1000}s to ${ad.toTimeMs / 1000}s"
                                        }
                                        val summaryLine = "${ad.id} ${ad.name}, ${ad.position.lowercase()}, $timeStr"
                                        Text(
                                            text = "• $summaryLine",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            modifier = Modifier.clickable { expandedAdId = ad.id }
                                        )
                                    }
                                }
                                Divider(color = Color(0xFF333333), thickness = 1.dp)
                                val videoDurSec = (videoDuration / 1000).toInt()
                                val adsDurSec = activeAds.sumOf { 
                                    when (it.id) {
                                        4, 5, 6 -> it.durationSec
                                        else -> 0
                                    }
                                }
                                val totalSec = videoDurSec + adsDurSec
                                Text(
                                    text = "Final video length: ${String.format("%02d:%02d", totalSec / 60, totalSec % 60)} (video ${String.format("%02d:%02d", videoDurSec / 60, videoDurSec % 60)} + ads ${String.format("%02d:%02d", adsDurSec / 60, adsDurSec % 60)})",
                                    color = Color.LightGray,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        // 2. Each of the 8 ads controls & info card
                        videoAdsConfig.forEach { ad ->
                            val isExpanded = (expandedAdId == ad.id)
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF333333)),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { expandedAdId = if (isExpanded) null else ad.id },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Checkbox(
                                                checked = ad.enabled,
                                                onCheckedChange = { ad.enabled = it }
                                            )
                                            Text(text = "${ad.id}. ${ad.name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Expand Ad",
                                            tint = Color.White
                                        )
                                    }

                                    if (ad.enabled) {
                                        Divider(color = Color(0xFF444444))

                                        if (ad.id == 3) {
                                            OutlinedTextField(
                                                value = ad.tickerText,
                                                onValueChange = { ad.tickerText = it },
                                                label = { Text("Ticker text", color = Color.LightGray) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Button(
                                                    onClick = {
                                                        activeAdIdForPicker = ad.id
                                                        videoAdImagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = BrandRed),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(if (adImagesMap[ad.id] != null) "Change Image" else "Upload Image", fontSize = 11.sp)
                                                }

                                                val recSize = when (ad.id) {
                                                    1 -> when (ad.ratio) {
                                                        "6:1" -> "1080 x 180"
                                                        "5:1" -> "1080 x 216"
                                                        "4:1" -> "1080 x 270"
                                                        "3:1" -> "1080 x 360"
                                                        else -> "1080 x 540"
                                                    }
                                                    2 -> "300 x 300"
                                                    4, 5, 6 -> "1080 x 1350"
                                                    7 -> "360 x 203"
                                                    8 -> "400 x 400"
                                                    else -> "1080 x 1080"
                                                }
                                                Text(text = "Rec: $recSize", color = BrandGold, fontSize = 11.sp)
                                            }

                                            if (ad.id == 1) {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    listOf("6:1", "5:1", "4:1", "3:1", "2:1").forEach { r ->
                                                        Button(
                                                            onClick = { ad.ratio = r },
                                                            modifier = Modifier.weight(1f).height(28.dp),
                                                            colors = ButtonDefaults.buttonColors(containerColor = if (ad.ratio == r) BrandRed else Color(0xFF222222)),
                                                            contentPadding = PaddingValues(0.dp)
                                                        ) {
                                                            Text(r, fontSize = 10.sp, color = Color.White)
                                                        }
                                                    }
                                                }
                                            }

                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                listOf("Fit", "Fill").forEach { f ->
                                                    Button(
                                                        onClick = { ad.fitMode = f },
                                                        modifier = Modifier.weight(1f).height(28.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = if (ad.fitMode == f) BrandRed else Color(0xFF222222)),
                                                        contentPadding = PaddingValues(0.dp)
                                                    ) {
                                                        Text(if (f == "Fit") "Fit (whole image)" else "Fill (crop)", fontSize = 10.sp, color = Color.White)
                                                    }
                                                }
                                            }

                                            if (ad.id == 8) {
                                                Text(text = "Opacity: ${(ad.opacity * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                                                Slider(value = ad.opacity, onValueChange = { ad.opacity = it }, valueRange = 0.1f..1f)
                                            }
                                        }

                                        if (ad.id == 4 || ad.id == 5 || ad.id == 6) {
                                            Text(text = "Duration: ${ad.durationSec} sec", color = Color.White, fontSize = 11.sp)
                                            Slider(
                                                value = ad.durationSec.toFloat(),
                                                onValueChange = { ad.durationSec = it.toInt() },
                                                valueRange = 1f..10f,
                                                steps = 9
                                            )
                                            if (ad.id == 6) {
                                                Text(text = "Start at: ${ad.fromTimeMs / 1000}s", color = Color.White, fontSize = 11.sp)
                                                Slider(
                                                    value = ad.fromTimeMs.toFloat(),
                                                    onValueChange = { ad.fromTimeMs = it.toLong() },
                                                    valueRange = 0f..videoDuration.toFloat().coerceAtLeast(1000f)
                                                )
                                            }
                                        } else {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                                Text(text = "Whole video", color = Color.White, fontSize = 12.sp)
                                                Switch(checked = ad.wholeVideo, onCheckedChange = { ad.wholeVideo = it })
                                            }
                                            if (!ad.wholeVideo) {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { ad.fromTimeMs = videoCurrentPosition },
                                                        modifier = Modifier.weight(1f),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF222222))
                                                    ) {
                                                        Text("Set From (Current)", fontSize = 9.sp)
                                                    }
                                                    Button(
                                                        onClick = { ad.toTimeMs = videoCurrentPosition },
                                                        modifier = Modifier.weight(1f),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF222222))
                                                    ) {
                                                        Text("Set To (Current)", fontSize = 9.sp)
                                                    }
                                                }
                                                Text(text = "From: ${ad.fromTimeMs / 1000}s | To: ${ad.toTimeMs / 1000}s", color = Color.LightGray, fontSize = 10.sp)
                                            }
                                        }

                                        // INFO CARD
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF222222)),
                                            shape = RoundedCornerShape(4.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                val imgUri = adImagesMap[ad.id]
                                                val whatText = if (ad.id == 3) "Text ticker" else (if (imgUri != null) "Your image: uploaded" else "No image uploaded yet")
                                                val sizeText = when (ad.id) {
                                                    1 -> "Top, outside video, 1080 x 216 px (${ad.ratio}), 16% of post height"
                                                    2 -> "Top-right, 300 x 300 px (1:1), 28% of post width"
                                                    3 -> "Bottom, 1080 x 80 px, text scrolls right to left"
                                                    4, 5, 6 -> "Full screen, 1080 x 1350 px (4:5)"
                                                    7 -> "Bottom-right, 360 x 203 px (16:9)"
                                                    8 -> "Center, 400 x 400 px, opacity ${(ad.opacity * 100).toInt()}%"
                                                    else -> "Standard"
                                                }
                                                val timeText = when (ad.id) {
                                                    4 -> "Shows: before the video, ${ad.durationSec} sec"
                                                    5 -> "Shows: after the video, ${ad.durationSec} sec"
                                                    6 -> "Shows: at ${String.format("%02d:%02d", ad.fromTimeMs / 60000, (ad.fromTimeMs / 1000) % 60)} for ${ad.durationSec} sec (video pauses)"
                                                    else -> if (ad.wholeVideo) "Shows: whole video" else "Shows: ${String.format("%02d:%02d", ad.fromTimeMs / 60000, (ad.fromTimeMs / 1000) % 60)} to ${String.format("%02d:%02d", ad.toTimeMs / 60000, (ad.toTimeMs / 1000) % 60)}"
                                                }

                                                Text(text = "• WHAT: $whatText", color = Color.White, fontSize = 11.sp)
                                                Text(text = "• SIZE: $sizeText", color = Color.Cyan, fontSize = 11.sp)
                                                Text(text = "• TIME: $timeText", color = BrandGold, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (selectedTab == 4) {
                // Video Tab: Logo Section
                AccordionSection(
                    title = "Logo",
                    isOpen = openSection == "Logo",
                    onToggle = { openSection = if (openSection == "Logo") null else "Logo" }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "Show logo", color = Color.White, fontSize = 13.sp)
                            Switch(checked = showVideoLogo, onCheckedChange = { showVideoLogo = it })
                        }

                        if (showVideoLogo) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "Logo background (white rounded box)", color = Color.White, fontSize = 13.sp)
                                Switch(checked = showVideoLogoBg, onCheckedChange = { showVideoLogoBg = it })
                            }

                            val maxLogoX = (previewWidthDp.value - videoLogoSizeDp.value).coerceAtLeast(1f)
                            val maxLogoY = (previewHeightDp.value - videoLogoSizeDp.value).coerceAtLeast(1f)

                            val leftRightPct = ((videoLogoX / maxLogoX) * 100f).coerceIn(0f, 100f)
                            Text(text = "Left/Right: ${leftRightPct.toInt()}%", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = leftRightPct,
                                onValueChange = { pct -> videoLogoX = (pct / 100f) * maxLogoX },
                                valueRange = 0f..100f
                            )

                            val upDownPct = ((videoLogoY / maxLogoY) * 100f).coerceIn(0f, 100f)
                            Text(text = "Up/Down: ${upDownPct.toInt()}%", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = upDownPct,
                                onValueChange = { pct -> videoLogoY = (pct / 100f) * maxLogoY },
                                valueRange = 0f..100f
                            )

                            Text(text = "Size: ${videoLogoSizeDp.value.toInt()}dp", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = videoLogoSizeDp.value,
                                onValueChange = { newSize ->
                                    videoLogoSizeDp = newSize.dp
                                    videoLogoX = videoLogoX.coerceIn(0f, (previewWidthDp.value - newSize).coerceAtLeast(0f))
                                    videoLogoY = videoLogoY.coerceIn(0f, (previewHeightDp.value - newSize).coerceAtLeast(0f))
                                },
                                valueRange = 36f..140f
                            )

                            Text(text = "Nudge position (10 px, hold to repeat):", color = Color.White, fontSize = 12.sp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    RepeatingArrowButton(Icons.Default.KeyboardArrowUp, "Up") {
                                        videoLogoY = (videoLogoY - 10f).coerceIn(0f, maxLogoY)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        RepeatingArrowButton(Icons.Default.KeyboardArrowLeft, "Left") {
                                            videoLogoX = (videoLogoX - 10f).coerceIn(0f, maxLogoX)
                                        }
                                        RepeatingArrowButton(Icons.Default.KeyboardArrowRight, "Right") {
                                            videoLogoX = (videoLogoX + 10f).coerceIn(0f, maxLogoX)
                                        }
                                    }
                                    RepeatingArrowButton(Icons.Default.KeyboardArrowDown, "Down") {
                                        videoLogoY = (videoLogoY + 10f).coerceIn(0f, maxLogoY)
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    videoLogoX = 24f
                                    videoLogoY = 24f
                                    videoLogoSizeDp = (previewWidthDp.value * 0.17f).dp
                                    showVideoLogo = true
                                    showVideoLogoBg = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Reset Logo", tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = "Reset logo", color = Color.White)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                // Video Tab: Watermark Section
                AccordionSection(
                    title = "Watermark",
                    isOpen = openSection == "Watermark",
                    onToggle = { openSection = if (openSection == "Watermark") null else "Watermark" }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "Show watermark", color = Color.White, fontSize = 13.sp)
                            Switch(checked = showVideoTextWatermark, onCheckedChange = { showVideoTextWatermark = it })
                        }

                        if (showVideoTextWatermark) {
                            OutlinedTextField(
                                value = videoWatermarkText,
                                onValueChange = { videoWatermarkText = it },
                                label = { Text("Watermark text", color = Color.LightGray) },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(text = "Up/Down: ${videoWatermarkPositionPct.toInt()}%", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = videoWatermarkPositionPct,
                                onValueChange = { videoWatermarkPositionPct = it },
                                valueRange = 0f..100f
                            )

                            val maxWmOffsetX = previewWidthDp.value / 2f
                            val wmLeftRightPct = ((videoWatermarkOffsetX + maxWmOffsetX) / (2f * maxWmOffsetX) * 100f).coerceIn(0f, 100f)
                            Text(text = "Left/Right: ${wmLeftRightPct.toInt()}%", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = wmLeftRightPct,
                                onValueChange = { pct ->
                                    videoWatermarkOffsetX = (pct / 100f) * 2f * maxWmOffsetX - maxWmOffsetX
                                },
                                valueRange = 0f..100f
                            )

                            Text(text = "Nudge position (10 px, hold to repeat):", color = Color.White, fontSize = 12.sp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    RepeatingArrowButton(Icons.Default.KeyboardArrowUp, "Up") {
                                        videoWatermarkPositionPct = (videoWatermarkPositionPct - 2f).coerceIn(0f, 100f)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        RepeatingArrowButton(Icons.Default.KeyboardArrowLeft, "Left") {
                                            videoWatermarkOffsetX = (videoWatermarkOffsetX - 10f).coerceIn(-maxWmOffsetX, maxWmOffsetX)
                                        }
                                        RepeatingArrowButton(Icons.Default.KeyboardArrowRight, "Right") {
                                            videoWatermarkOffsetX = (videoWatermarkOffsetX + 10f).coerceIn(-maxWmOffsetX, maxWmOffsetX)
                                        }
                                    }
                                    RepeatingArrowButton(Icons.Default.KeyboardArrowDown, "Down") {
                                        videoWatermarkPositionPct = (videoWatermarkPositionPct + 2f).coerceIn(0f, 100f)
                                    }
                                }
                            }

                            Text(text = "Rows", color = Color.White, fontSize = 12.sp)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { videoWatermarkRows = 1 },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = if (videoWatermarkRows == 1) BrandRed else Color(0xFF383838))
                                ) {
                                    Text("1 Row", fontSize = 11.sp, color = Color.White)
                                }
                                Button(
                                    onClick = { videoWatermarkRows = 3 },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = if (videoWatermarkRows == 3) BrandRed else Color(0xFF383838))
                                ) {
                                    Text("3 Rows", fontSize = 11.sp, color = Color.White)
                                }
                            }

                            Text(text = "Opacity: ${(videoWatermarkOpacity * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = videoWatermarkOpacity,
                                onValueChange = { videoWatermarkOpacity = it },
                                valueRange = 0.05f..0.60f
                            )

                            Text(text = "Size: ${videoWatermarkSizeSp.toInt()} sp", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = videoWatermarkSizeSp,
                                onValueChange = { videoWatermarkSizeSp = it },
                                valueRange = 10f..32f
                            )

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "Watermark color", color = Color.White, fontSize = 12.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(Color.White, Color.Yellow, Color.Cyan, Color(0xFFFF9800)).forEach { c ->
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .background(c, CircleShape)
                                                .border(2.dp, if (videoWatermarkColor == c) BrandRed else Color.Transparent, CircleShape)
                                                .clickable { videoWatermarkColor = c }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                // Video Tab: Headline Bar Section
                AccordionSection(
                    title = "Headline bar",
                    isOpen = openSection == "Headline bar",
                    onToggle = { openSection = if (openSection == "Headline bar") null else "Headline bar" }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "Show headline bar", color = Color.White, fontSize = 13.sp)
                            Switch(checked = showHeadlineBar, onCheckedChange = { showHeadlineBar = it })
                        }

                        Text(text = "Bar transparency: ${(headlineBarAlpha * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                        Slider(value = headlineBarAlpha, onValueChange = { headlineBarAlpha = it }, valueRange = 0.2f..1f)

                        Button(
                            onClick = { headlineBarOffset = Offset.Zero },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = "Reset Position", tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Reset position", color = Color.White)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            } else {
                // Photo Tabs: Logo Section (Unchanged)
                AccordionSection(
                    title = "Logo",
                    isOpen = openSection == "Logo",
                    onToggle = { openSection = if (openSection == "Logo") null else "Logo" }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(text = "Show logo", color = Color.White, fontSize = 13.sp)
                            Switch(checked = showLogo, onCheckedChange = { showLogo = it })
                        }

                        Text(text = "Logo size: ${logoSizeDp.value.toInt()}dp", color = Color.White, fontSize = 12.sp)
                        Slider(value = logoSizeDp.value, onValueChange = { logoSizeDp = it.dp }, valueRange = 40f..120f)

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(text = "Logo background (white rounded box)", color = Color.White, fontSize = 13.sp)
                            Switch(checked = showLogoBg, onCheckedChange = { showLogoBg = it })
                        }

                        Button(
                            onClick = { logoOffset = Offset.Zero },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = "Reset Logo", tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Reset logo position", color = Color.White)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            AccordionSection(
                title = "Date",
                isOpen = openSection == "Date",
                onToggle = { openSection = if (openSection == "Date") null else "Date" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Nepali Date", color = Color.LightGray) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandRed,
                            unfocusedBorderColor = Color.Gray,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )

                    Button(
                        onClick = { showDatePickerDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(imageVector = Icons.Default.CalendarMonth, contentDescription = "Open Date Picker", tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Open Nepali Date Picker", color = Color.White)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            if (selectedTab == 4) {
                AccordionSection(
                    title = "Colors",
                    isOpen = openSection == "Colors",
                    onToggle = { openSection = if (openSection == "Colors") null else "Colors" }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column {
                            Text(text = "Star word color (*red words*)", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(BrandRed, Color.Yellow, BrandGold, Color.Cyan, Color.Green).forEach { c ->
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(2.dp, if (starWordColor == c) Color.Cyan else Color.Transparent, CircleShape)
                                            .clickable { starWordColor = c }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            AccordionSection(
                title = "Social and footer",
                isOpen = openSection == "Social and footer",
                onToggle = { openSection = if (openSection == "Social and footer") null else "Social and footer" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (selectedTab == 4) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(text = "Show website bar", color = Color.White, fontSize = 13.sp)
                            Switch(checked = showWebsiteBar, onCheckedChange = { showWebsiteBar = it })
                        }

                        OutlinedTextField(
                            value = websiteBarText,
                            onValueChange = { websiteBarText = it },
                            label = { Text("Website Bar Text", color = Color.LightGray) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrandRed,
                                unfocusedBorderColor = Color.Gray,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(text = "Show bottom comment text", color = Color.White, fontSize = 13.sp)
                            Switch(checked = showVideoBottomComment, onCheckedChange = { showVideoBottomComment = it })
                        }

                        if (showVideoBottomComment) {
                            OutlinedTextField(
                                value = videoBottomCommentText,
                                onValueChange = { videoBottomCommentText = it },
                                label = { Text("Bottom Comment Text", color = Color.LightGray) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BrandRed,
                                    unfocusedBorderColor = Color.Gray,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = socialHandle,
                            onValueChange = { socialHandle = it },
                            label = { Text("Social Handle", color = Color.LightGray) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrandRed,
                                unfocusedBorderColor = Color.Gray,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                    }
                }
            }

            if (selectedTab != 4) {
                Spacer(modifier = Modifier.height(6.dp))
                AccordionSection(
                    title = "Colors and spacing",
                    isOpen = openSection == "Colors and spacing",
                    onToggle = { openSection = if (openSection == "Colors and spacing") null else "Colors and spacing" }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Colors & Spacing", color = BrandGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            TextButton(
                                onClick = {
                                    if (selectedTab == 0) {
                                        headlineTextColor = Color.White
                                        headlineBgColor = Color.Black
                                    } else {
                                        headlineTextColor = Color.Black
                                        headlineBgColor = Color(0xFFFDF6EE)
                                    }
                                    starWordColor = BrandRed
                                    headlineSizePx = 96f
                                    autoFit = true
                                    headlineBold = true
                                    headlineLineHeight = 1.25f
                                }
                            ) {
                                Text("Reset colors", color = Color.LightGray, fontSize = 11.sp)
                            }
                        }

                        Text("Text color:", color = Color.White, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            val textSwatches = listOf(Color.White, Color.Black, Color.Yellow, Color.Red, BrandGold, Color(0xFF14284B), Color(0xFF008000))
                            textSwatches.forEach { sw ->
                                val isSel = (headlineTextColor == sw)
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(sw, CircleShape)
                                        .border(if (isSel) 2.dp else 1.dp, if (isSel) Color.Cyan else Color.Gray, CircleShape)
                                        .clickable { headlineTextColor = sw }
                                )
                            }
                            IconButton(
                                onClick = { colorPickerTarget = "text" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(modifier = Modifier.size(24.dp).background(Color(0xFF444444), CircleShape), contentAlignment = Alignment.Center) {
                                    Text("+", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }

                        Text("Background color:", color = Color.White, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            val bgSwatches = listOf(Color.Black, Color.White, Color(0xFFFDF6EE), Color(0xFF14284B), Color(0xFFD3112D), Color(0xFF004D40), Color(0xFF424242))
                            bgSwatches.forEach { sw ->
                                val isSel = (headlineBgColor == sw)
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(sw, CircleShape)
                                        .border(if (isSel) 2.dp else 1.dp, if (isSel) Color.Cyan else Color.Gray, CircleShape)
                                        .clickable { headlineBgColor = sw }
                                )
                            }
                            IconButton(
                                onClick = { colorPickerTarget = "bg" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(modifier = Modifier.size(24.dp).background(Color(0xFF444444), CircleShape), contentAlignment = Alignment.Center) {
                                    Text("+", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }

                        Text("Star word color (*red words*):", color = Color.White, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            val starSwatches = listOf(BrandRed, Color.Yellow, Color.White, Color.Cyan, Color(0xFFFF9800), Color.Green, BrandGold)
                            starSwatches.forEach { sw ->
                                val isSel = (starWordColor == sw)
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(sw, CircleShape)
                                        .border(if (isSel) 2.dp else 1.dp, if (isSel) Color.Cyan else Color.Gray, CircleShape)
                                        .clickable { starWordColor = sw }
                                )
                            }
                            IconButton(
                                onClick = { colorPickerTarget = "star" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(modifier = Modifier.size(24.dp).background(Color(0xFF444444), CircleShape), contentAlignment = Alignment.Center) {
                                    Text("+", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }

                        Divider(color = Color(0xFF444444))

                        Text("Line spacing: ${String.format("%.2f", headlineLineHeight)}x", color = Color.White, fontSize = 12.sp)
                        Slider(
                            value = headlineLineHeight,
                            onValueChange = { headlineLineHeight = it },
                            valueRange = 0.9f..1.8f
                        )
                    }
                }
            }
        }

        if (isExportingVideo) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Exporting Video...", fontWeight = FontWeight.Bold, color = BrandNavy) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val percent = (videoExportProgress * 100).toInt().coerceIn(0, 100)
                        LinearProgressIndicator(
                            progress = videoExportProgress,
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = BrandRed
                        )
                        Text("$percent% completed", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                        Text("Please keep the app open while exporting MP4.", fontSize = 12.sp, color = Color.LightGray, textAlign = TextAlign.Center)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            currentTransformer?.cancel()
                            isExportingVideo = false
                            currentTransformer = null
                            cancelExportNotification(context)
                            Toast.makeText(context, "Export cancelled", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Cancel", color = BrandRed, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        if (exportErrorDetails != null) {
            val err = exportErrorDetails!!
            AlertDialog(
                onDismissRequest = { exportErrorDetails = null },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Error, contentDescription = "Error", tint = BrandRed)
                        Text("Video Export Failed", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Error: ${err.errorName} (${err.errorCode})", fontWeight = FontWeight.Bold, color = BrandRed, fontSize = 13.sp)
                        Text("Message: ${err.message}", color = Color.White, fontSize = 13.sp)
                        if (!err.cause.isNullOrBlank()) {
                            Text("Cause: ${err.cause}", color = Color.LightGray, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Export Error", "Error: ${err.errorName} (${err.errorCode})\nMessage: ${err.message}\nCause: ${err.cause}")
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Error copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838))
                        ) {
                            Text("Copy error", color = Color.White, fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                exportErrorDetails = null
                                isRetrying720p = false
                                startVideoExport(false)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandRed)
                        ) {
                            Text("Try again", color = Color.White, fontSize = 12.sp)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { exportErrorDetails = null }) {
                        Text("Dismiss", color = Color.LightGray)
                    }
                }
            )
        }

        if (showExportSuccessDialog) {
            AlertDialog(
                onDismissRequest = { showExportSuccessDialog = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Success", tint = Color.Green)
                        Text("Video Saved", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                text = {
                    Text("Your video has been successfully exported and saved to Movies/BirgunjDarpan.", color = Color.LightGray, fontSize = 14.sp)
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                showExportSuccessDialog = false
                                exportedVideoUri?.let { uri ->
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "video/mp4")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    try {
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "No video player found", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandRed)
                        ) {
                            Text("Open", color = Color.White, fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                showExportSuccessDialog = false
                                exportedVideoUri?.let { uri ->
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Video via"))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF383838))
                        ) {
                            Text("Share", color = Color.White, fontSize = 12.sp)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showExportSuccessDialog = false }) {
                        Text("Close", color = Color.LightGray)
                    }
                }
            )
        }

        if (colorPickerTarget != null) {
            var redVal by remember { mutableStateOf(128f) }
            var greenVal by remember { mutableStateOf(128f) }
            var blueVal by remember { mutableStateOf(128f) }

            AlertDialog(
                onDismissRequest = { colorPickerTarget = null },
                title = { Text("Custom Color Picker", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val previewColor = Color(redVal.toInt(), greenVal.toInt(), blueVal.toInt())
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .background(previewColor, RoundedCornerShape(4.dp))
                                .border(1.dp, Color.White, RoundedCornerShape(4.dp))
                        )
                        Text("Red: ${redVal.toInt()}", color = Color.White, fontSize = 12.sp)
                        Slider(value = redVal, onValueChange = { redVal = it }, valueRange = 0f..255f)
                        Text("Green: ${greenVal.toInt()}", color = Color.White, fontSize = 12.sp)
                        Slider(value = greenVal, onValueChange = { greenVal = it }, valueRange = 0f..255f)
                        Text("Blue: ${blueVal.toInt()}", color = Color.White, fontSize = 12.sp)
                        Slider(value = blueVal, onValueChange = { blueVal = it }, valueRange = 0f..255f)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val chosen = Color(redVal.toInt(), greenVal.toInt(), blueVal.toInt())
                            when (colorPickerTarget) {
                                "text" -> headlineTextColor = chosen
                                "bg" -> headlineBgColor = chosen
                                "star" -> starWordColor = chosen
                            }
                            colorPickerTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandRed)
                    ) {
                        Text("Select", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { colorPickerTarget = null }) { Text("Cancel") }
                }
            )
        }
    }
}

fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Boolean {
    val filename = "BirgunjDarpan_${System.currentTimeMillis()}.png"
    var fos: OutputStream? = null
    var imageUri: Uri? = null
    try {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/BirgunjDarpan")
            }
            imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            if (imageUri != null) {
                fos = resolver.openOutputStream(imageUri)
            }
        } else {
            val imagesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val appDir = File(imagesDir, "BirgunjDarpan")
            if (!appDir.exists()) appDir.mkdirs()
            val image = File(appDir, filename)
            fos = FileOutputStream(image)
            imageUri = Uri.fromFile(image)
        }

        fos?.use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }

        imageUri?.let { uri ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                val mediaScanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, uri)
                context.sendBroadcast(mediaScanIntent)
            }
        }
        return true
    } catch (e: Exception) {
        e.printStackTrace()
        return false
    }
}

fun shareBitmap(context: Context, bitmap: Bitmap) {
    try {
        val cachePath = File(context.cacheDir, "images")
        cachePath.mkdirs()
        val file = File(cachePath, "birgunj_darpan_post.png")
        val stream = FileOutputStream(file)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        stream.close()

        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Post via"))
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Sharing failed: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
