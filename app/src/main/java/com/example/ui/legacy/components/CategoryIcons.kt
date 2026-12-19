package com.example.ui.legacy.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.legacy.theme.BrandGold
import com.example.ui.legacy.theme.rememberAnimationsEnabled
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val StickerOutline = Color(0xFF1A1200)
private const val STICKER_OUTLINE_INT = 0xFF1A1200.toInt()

private val KnownCategoryColors = mapOf(
    "personal" to Color(0xFF4CAF50),
    "work" to Color(0xFFFF9800),
    "study" to Color(0xFF2196F3),
    "meeting" to Color(0xFFE91E63),
    "bills" to Color(0xFFF44336),
    "shopping" to Color(0xFF3F51B5),
    "travel" to Color(0xFF009688),
    "birthday" to Color(0xFFFFEB3B),
    "health" to Color(0xFF8BC34A),
    "gym" to Color(0xFFFF5722),
    "drink water" to Color(0xFF29B6F6),
    "video" to Color(0xFFFF1744)
)

private fun resolveCategoryKey(categoryName: String?): String? {
    val key = categoryName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    if (key == "drink" || key.contains("water")) return "drink water"
    return if (KnownCategoryColors.containsKey(key)) key else null
}

fun categoryColorFor(categoryName: String?, fallbackHex: String? = null): Color {
    val resolved = resolveCategoryKey(categoryName)
    if (resolved != null) {
        KnownCategoryColors[resolved]?.let { return it }
    }
    if (!fallbackHex.isNullOrBlank()) {
        try {
            return Color(android.graphics.Color.parseColor(fallbackHex))
        } catch (_: Exception) {
        }
    }
    return BrandGold
}

fun isKnownCategory(categoryName: String?): Boolean {
    return resolveCategoryKey(categoryName) != null
}

/**
 * Loads the transparent Tasky app icon PNG for notifications without any white border.
 */
private fun loadCleanAppIconBitmap(context: Context): Bitmap? {
    return try {
        BitmapFactory.decodeResource(context.resources, R.drawable.app_icon_bell_clean)
    } catch (_: Exception) {
        null
    }
}

@Composable
fun CategoryIcon(
    categoryName: String?,
    size: Dp,
    animated: Boolean = true,
    modifier: Modifier = Modifier
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val shouldAnimate = animated && animationsEnabled
    val key = resolveCategoryKey(categoryName)
    val blobColor = categoryColorFor(categoryName)
    val label = categoryName?.takeIf { it.isNotBlank() } ?: "Tasky"

    if (key == null) {
        val wiggleAngle = if (shouldAnimate) {
            val transition = rememberInfiniteTransition(label = "app_icon_wiggle")
            val phase by transition.animateFloat(
                initialValue = 0f,
                targetValue = (2f * PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2400, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "app_icon_wiggle_phase"
            )
            val envelope = ((sin(phase.toDouble()) + 1.0) * 0.5).toFloat()
            sin(phase.toDouble() * 3.0).toFloat() * 4.5f * envelope
        } else {
            0f
        }

        Box(
            modifier = modifier
                .size(size)
                .semantics {
                    contentDescription = "$label icon"
                    role = Role.Image
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.app_icon_bell_clean),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = wiggleAngle }
            )
        }
        return
    }

    val cycle = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "cat_icon_$key")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (key) {
                        "work" -> 1800
                        "study" -> 2400
                        "meeting" -> 2000
                        "bills" -> 2400
                        "shopping" -> 2100
                        "travel" -> 2600
                        "birthday" -> 1700
                        "health" -> 1800
                        "personal" -> 2400
                        "gym" -> 1800
                        "drink water" -> 2400
                        "video" -> 2200
                        else -> 2200
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "cat_cycle_$key"
        )
        value
    } else {
        -1f
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = "$label category icon"
                role = Role.Image
            }
    ) {
        val s = this.size.minDimension
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val strokeW = (s * 0.052f).coerceAtLeast(1.6f)
        val outline = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Faint glow & soft circular blob
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blobColor.copy(alpha = 0.28f), Color.Transparent),
                center = c,
                radius = s * 0.58f
            ),
            radius = s * 0.58f,
            center = c
        )
        drawCircle(
            color = blobColor.copy(alpha = 0.22f),
            radius = s * 0.43f,
            center = c
        )
        drawCircle(
            color = blobColor.copy(alpha = 0.45f),
            radius = s * 0.43f,
            center = c,
            style = Stroke(width = (s * 0.025f).coerceAtLeast(1f))
        )

        val anim = cycle >= 0f
        val p = if (anim) cycle else 0f

        when (key) {
            "work" -> drawWorkSticker(c, s, outline, strokeW, anim, p)
            "study" -> drawStudySticker(c, s, outline, strokeW, anim, p)
            "meeting" -> drawMeetingSticker(c, s, outline, strokeW, anim, p)
            "bills" -> drawBillsSticker(c, s, outline, strokeW, anim, p)
            "shopping" -> drawShoppingSticker(c, s, outline, strokeW, anim, p)
            "travel" -> drawTravelSticker(c, s, outline, strokeW, anim, p)
            "birthday" -> drawBirthdaySticker(c, s, outline, strokeW, anim, p)
            "health" -> drawHealthSticker(c, s, outline, strokeW, anim, p)
            "personal" -> drawPersonalSticker(c, s, outline, strokeW, anim, p)
            "gym" -> drawGymSticker(c, s, outline, strokeW, anim, p)
            "drink water" -> drawDrinkSticker(c, s, outline, strokeW, anim, p)
            "video" -> drawVideoSticker(c, s, outline, strokeW, anim, p)
        }
    }
}

private fun DrawScope.drawGymSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val liftPhase = if (anim) ((sin(p * 2f * PI).toFloat() + 1f) * 0.5f) else 0.5f
    val liftY = if (anim) (0.5f - liftPhase) * s * 0.14f else 0f
    // Squash at bottom, stretch slightly during lift
    val stretchY = if (anim) 1f + (liftPhase - 0.5f) * 0.10f else 1f
    val squashX = if (anim) 1f - (liftPhase - 0.5f) * 0.08f else 1f
    // Plates shake slightly when held at the top
    val plateShake = if (anim && liftPhase > 0.72f) sin(p * 18f * PI).toFloat() * 5.5f else 0f

    translate(top = liftY) {
        scale(scaleX = squashX, scaleY = stretchY, pivot = c) {
            // Center steel bar
            val barW = s * 0.44f
            val barH = s * 0.075f
            drawRoundRect(
                color = Color(0xFFCFD8DC),
                topLeft = Offset(c.x - barW / 2f, c.y - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barH / 2f)
            )
            drawRoundRect(
                color = StickerOutline,
                topLeft = Offset(c.x - barW / 2f, c.y - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barH / 2f),
                style = outline
            )

            // Left & right weight plate assemblies (shake slightly at top)
            for (side in listOf(-1f, 1f)) {
                val pivotX = c.x + side * s * 0.18f
                rotate(degrees = plateShake * side, pivot = Offset(pivotX, c.y)) {
                    // Inner plate
                    val innerW = s * 0.075f
                    val innerH = s * 0.24f
                    val inX = c.x + side * s * 0.145f - innerW / 2f
                    val inY = c.y - innerH / 2f
                    drawRoundRect(
                        color = Color(0xFFFF7043),
                        topLeft = Offset(inX, inY),
                        size = Size(innerW, innerH),
                        cornerRadius = CornerRadius(s * 0.03f)
                    )
                    drawRoundRect(
                        color = StickerOutline,
                        topLeft = Offset(inX, inY),
                        size = Size(innerW, innerH),
                        cornerRadius = CornerRadius(s * 0.03f),
                        style = outline
                    )

                    // Outer heavy plate
                    val outerW = s * 0.092f
                    val outerH = s * 0.34f
                    val outX = c.x + side * s * 0.222f - outerW / 2f
                    val outY = c.y - outerH / 2f
                    drawRoundRect(
                        color = Color(0xFFFF5722),
                        topLeft = Offset(outX, outY),
                        size = Size(outerW, outerH),
                        cornerRadius = CornerRadius(s * 0.035f)
                    )
                    drawRoundRect(
                        color = StickerOutline,
                        topLeft = Offset(outX, outY),
                        size = Size(outerW, outerH),
                        cornerRadius = CornerRadius(s * 0.035f),
                        style = outline
                    )
                    // Soft highlight
                    drawLine(
                        color = Color.White.copy(alpha = 0.5f),
                        start = Offset(outX + outerW * 0.32f, outY + outerH * 0.18f),
                        end = Offset(outX + outerW * 0.32f, outY + outerH * 0.55f),
                        strokeWidth = strokeW * 0.45f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawDrinkSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val fillLevel = if (anim) 0.48f + 0.22f * ((sin(p * 2f * PI).toFloat() + 1f) * 0.5f) else 0.62f
    val waveShift = if (anim) sin(p * 4f * PI).toFloat() * s * 0.028f else 0f

    val topW = s * 0.36f
    val botW = s * 0.25f
    val gh = s * 0.42f
    val gTop = c.y - gh / 2f + s * 0.03f
    val gBot = c.y + gh / 2f + s * 0.03f

    // Falling water droplet above the glass
    val dropT = if (anim) (p % 1f) else 0.45f
    val dropY = (gTop - s * 0.13f) + dropT * (s * 0.14f)
    val dropAlpha = if (anim) (1f - (dropT - 0.75f).coerceAtLeast(0f) * 4f).coerceIn(0f, 1f) else 1f
    val dropPath = Path().apply {
        moveTo(c.x, dropY - s * 0.048f)
        quadraticTo(c.x + s * 0.042f, dropY + s * 0.01f, c.x, dropY + s * 0.035f)
        quadraticTo(c.x - s * 0.042f, dropY + s * 0.01f, c.x, dropY - s * 0.048f)
        close()
    }
    drawPath(dropPath, color = Color(0xFF29B6F6).copy(alpha = dropAlpha))
    drawPath(
        dropPath,
        color = StickerOutline.copy(alpha = dropAlpha),
        style = Stroke(width = strokeW * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    val glassPath = Path().apply {
        moveTo(c.x - topW / 2f, gTop)
        lineTo(c.x + topW / 2f, gTop)
        lineTo(c.x + botW / 2f, gBot)
        lineTo(c.x - botW / 2f, gBot)
        close()
    }

    // Glass background
    drawPath(glassPath, color = Color(0xFFE1F5FE).copy(alpha = 0.88f))

    // Animated wavy water + floating bubbles clipped inside glass
    clipPath(glassPath) {
        val waterTop = gBot - gh * fillLevel
        val waterPath = Path().apply {
            moveTo(c.x - topW, waterTop + waveShift)
            quadraticTo(c.x - topW * 0.25f, waterTop - waveShift * 1.4f, c.x, waterTop)
            quadraticTo(c.x + topW * 0.25f, waterTop + waveShift * 1.4f, c.x + topW, waterTop - waveShift)
            lineTo(c.x + topW, gBot + s * 0.05f)
            lineTo(c.x - topW, gBot + s * 0.05f)
            close()
        }
        drawPath(waterPath, color = Color(0xFF29B6F6))

        // Wavy surface highlight
        drawLine(
            color = Color(0xFF81D4FA),
            start = Offset(c.x - botW * 0.42f, waterTop + s * 0.02f),
            end = Offset(c.x + botW * 0.35f, waterTop + s * 0.02f),
            strokeWidth = strokeW * 0.55f,
            cap = StrokeCap.Round
        )

        // Floating bubbles (3 staggered bubbles)
        val bubbleSpecs = listOf(
            Triple(-0.045f, 0.0f, 0.020f),
            Triple(0.042f, 0.33f, 0.025f),
            Triple(0.005f, 0.66f, 0.017f)
        )
        for ((xFrac, phaseOffset, rFrac) in bubbleSpecs) {
            val bp = if (anim) ((p + phaseOffset) % 1f) else (0.35f + phaseOffset * 0.5f)
            val by = gBot - s * 0.04f - bp * (gh * fillLevel * 0.8f)
            if (by > waterTop + s * 0.02f) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.82f),
                    radius = s * rFrac,
                    center = Offset(c.x + s * xFrac, by)
                )
            }
        }
    }

    // Thick outline & glass shine
    drawPath(glassPath, color = StickerOutline, style = outline)
    drawLine(
        color = Color.White.copy(alpha = 0.72f),
        start = Offset(c.x - topW * 0.36f, gTop + s * 0.06f),
        end = Offset(c.x - botW * 0.34f, gBot - s * 0.08f),
        strokeWidth = strokeW * 0.55f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawVideoSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val bw = s * 0.54f
    val bh = s * 0.40f
    val left = c.x - bw / 2f
    val top = c.y - bh / 2f
    val playerRectPath = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = left,
                top = top,
                right = left + bw,
                bottom = top + bh,
                cornerRadius = CornerRadius(s * 0.095f)
            )
        )
    }

    // Generic video-player rounded card (not YouTube logo/wordmark)
    drawPath(playerRectPath, color = Color(0xFFFF1744))

    // Shine sweep & bottom progress bar clipped inside player card
    clipPath(playerRectPath) {
        if (anim) {
            val sweepX = (left - bw * 0.4f) + p * (bw * 1.8f)
            drawLine(
                color = Color.White.copy(alpha = 0.24f),
                start = Offset(sweepX, top - bh * 0.1f),
                end = Offset(sweepX - bw * 0.22f, top + bh * 1.1f),
                strokeWidth = bw * 0.18f
            )
        }

        // Bottom player progress bar track & active fill
        val barPad = s * 0.06f
        val barY = top + bh - s * 0.065f
        val barLeft = left + barPad
        val barRight = left + bw - barPad
        val barWidth = barRight - barLeft
        val fillFrac = if (anim) p.coerceIn(0.08f, 0.98f) else 0.65f
        drawLine(
            color = Color(0x551A1200),
            start = Offset(barLeft, barY),
            end = Offset(barRight, barY),
            strokeWidth = strokeW * 0.85f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(barLeft, barY),
            end = Offset(barLeft + barWidth * fillFrac, barY),
            strokeWidth = strokeW * 0.85f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color(0xFFFFD642),
            radius = strokeW * 0.72f,
            center = Offset(barLeft + barWidth * fillFrac, barY)
        )
    }

    drawPath(playerRectPath, color = StickerOutline, style = outline)

    // Pulsing white Play Triangle slightly above center bar
    val triCenter = Offset(c.x, c.y - s * 0.025f)
    val triScale = if (anim) 1f + 0.11f * ((sin(p * 2f * PI).toFloat() + 1f) * 0.5f) else 1f
    scale(scaleX = triScale, scaleY = triScale, pivot = triCenter) {
        val tri = Path().apply {
            moveTo(triCenter.x - s * 0.068f, triCenter.y - s * 0.085f)
            lineTo(triCenter.x + s * 0.105f, triCenter.y)
            lineTo(triCenter.x - s * 0.068f, triCenter.y + s * 0.085f)
            close()
        }
        drawPath(tri, color = Color.White)
        drawPath(
            tri,
            color = StickerOutline,
            style = Stroke(width = strokeW * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawWorkSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val hop = if (anim) -abs(sin(p * 2f * PI)).toFloat() * s * 0.07f else 0f
    val sparkleScale = if (anim) (0.5f + 0.65f * abs(sin(p * 2f * PI)).toFloat()) else 0.85f

    translate(top = hop) {
        // Handle
        drawArc(
            color = StickerOutline,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(c.x - s * 0.10f, c.y - s * 0.24f),
            size = Size(s * 0.20f, s * 0.14f),
            style = Stroke(width = strokeW * 1.15f, cap = StrokeCap.Round)
        )
        // Briefcase body
        val bw = s * 0.50f
        val bh = s * 0.34f
        val left = c.x - bw / 2f
        val top = c.y - s * 0.15f
        drawRoundRect(
            color = Color(0xFFFFA726),
            topLeft = Offset(left, top),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(s * 0.07f)
        )
        // Flap
        drawRoundRect(
            color = Color(0xFFFFCC80),
            topLeft = Offset(left, top),
            size = Size(bw, bh * 0.46f),
            cornerRadius = CornerRadius(s * 0.07f)
        )
        drawRoundRect(
            color = StickerOutline,
            topLeft = Offset(left, top),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(s * 0.07f),
            style = outline
        )
        drawLine(
            color = StickerOutline,
            start = Offset(left, top + bh * 0.46f),
            end = Offset(left + bw, top + bh * 0.46f),
            strokeWidth = strokeW * 0.7f
        )
        // Center latch
        val latchTop = top + bh * 0.38f
        drawRoundRect(
            color = Color(0xFFFFD642),
            topLeft = Offset(c.x - s * 0.045f, latchTop),
            size = Size(s * 0.09f, s * 0.075f),
            cornerRadius = CornerRadius(s * 0.02f)
        )
        drawRoundRect(
            color = StickerOutline,
            topLeft = Offset(c.x - s * 0.045f, latchTop),
            size = Size(s * 0.09f, s * 0.075f),
            cornerRadius = CornerRadius(s * 0.02f),
            style = Stroke(width = strokeW * 0.55f)
        )
        // Sparkle on latch
        val spPos = Offset(c.x + s * 0.06f, latchTop - s * 0.02f)
        val r = s * 0.048f * sparkleScale
        drawLine(
            color = Color.White,
            start = Offset(spPos.x - r, spPos.y),
            end = Offset(spPos.x + r, spPos.y),
            strokeWidth = strokeW * 0.5f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(spPos.x, spPos.y - r),
            end = Offset(spPos.x, spPos.y + r),
            strokeWidth = strokeW * 0.5f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawStudySticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val bulbGlow = if (anim) 0.45f + 0.55f * ((sin(p * 2f * PI).toFloat() + 1f) * 0.5f) else 0.85f
    val pageFlip = if (anim) ((p * 2f) % 1f) else 0.35f

    val bulbCenter = Offset(c.x, c.y - s * 0.19f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFD642).copy(alpha = 0.65f * bulbGlow), Color.Transparent),
            center = bulbCenter,
            radius = s * 0.18f
        ),
        radius = s * 0.18f,
        center = bulbCenter
    )
    drawCircle(
        color = Color(0xFFFFEB3B).copy(alpha = 0.55f + 0.45f * bulbGlow),
        radius = s * 0.075f,
        center = bulbCenter
    )
    drawCircle(
        color = StickerOutline,
        radius = s * 0.075f,
        center = bulbCenter,
        style = Stroke(width = strokeW * 0.6f)
    )
    for (angle in listOf(-140f, -90f, -40f)) {
        val rad = Math.toRadians(angle.toDouble())
        val r1 = s * 0.105f
        val r2 = s * 0.145f
        drawLine(
            color = Color(0xFFFFD642).copy(alpha = bulbGlow),
            start = Offset(bulbCenter.x + (cos(rad) * r1).toFloat(), bulbCenter.y + (sin(rad) * r1).toFloat()),
            end = Offset(bulbCenter.x + (cos(rad) * r2).toFloat(), bulbCenter.y + (sin(rad) * r2).toFloat()),
            strokeWidth = strokeW * 0.55f,
            cap = StrokeCap.Round
        )
    }

    val bookTop = c.y - s * 0.01f
    val leftPage = Path().apply {
        moveTo(c.x, bookTop + s * 0.02f)
        quadraticTo(c.x - s * 0.14f, bookTop - s * 0.05f, c.x - s * 0.25f, bookTop)
        lineTo(c.x - s * 0.25f, bookTop + s * 0.22f)
        quadraticTo(c.x - s * 0.14f, bookTop + s * 0.17f, c.x, bookTop + s * 0.24f)
        close()
    }
    val rightPage = Path().apply {
        moveTo(c.x, bookTop + s * 0.02f)
        quadraticTo(c.x + s * 0.14f, bookTop - s * 0.05f, c.x + s * 0.25f, bookTop)
        lineTo(c.x + s * 0.25f, bookTop + s * 0.22f)
        quadraticTo(c.x + s * 0.14f, bookTop + s * 0.17f, c.x, bookTop + s * 0.24f)
        close()
    }
    drawPath(leftPage, color = Color(0xFF90CAF9))
    drawPath(rightPage, color = Color(0xFFE3F2FD))
    drawPath(leftPage, color = StickerOutline, style = outline)
    drawPath(rightPage, color = StickerOutline, style = outline)

    val flipX = c.x + (0.5f - pageFlip) * s * 0.36f
    val flipArc = Path().apply {
        moveTo(c.x, bookTop + s * 0.02f)
        quadraticTo(flipX, bookTop - s * 0.10f, flipX, bookTop + s * 0.17f)
        lineTo(c.x, bookTop + s * 0.24f)
        close()
    }
    drawPath(flipArc, color = Color.White.copy(alpha = 0.85f))
    drawPath(flipArc, color = StickerOutline, style = Stroke(width = strokeW * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawMeetingSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val scaleA = if (anim) 0.88f + 0.16f * ((sin(p * 2f * PI).toFloat() + 1f) * 0.5f) else 1f
    val scaleB = if (anim) 0.88f + 0.16f * ((sin(p * 2f * PI + PI).toFloat() + 1f) * 0.5f) else 1f

    val bCenter = Offset(c.x + s * 0.10f, c.y - s * 0.07f)
    scale(scaleB, scaleB, pivot = bCenter) {
        val w = s * 0.34f
        val h = s * 0.24f
        val tl = Offset(bCenter.x - w / 2f, bCenter.y - h / 2f)
        drawRoundRect(
            color = Color(0xFFFFD642),
            topLeft = tl,
            size = Size(w, h),
            cornerRadius = CornerRadius(s * 0.08f)
        )
        drawRoundRect(
            color = StickerOutline,
            topLeft = tl,
            size = Size(w, h),
            cornerRadius = CornerRadius(s * 0.08f),
            style = outline
        )
    }

    val aCenter = Offset(c.x - s * 0.09f, c.y + s * 0.06f)
    scale(scaleA, scaleA, pivot = aCenter) {
        val w = s * 0.36f
        val h = s * 0.25f
        val tl = Offset(aCenter.x - w / 2f, aCenter.y - h / 2f)
        drawRoundRect(
            color = Color(0xFFF48FB1),
            topLeft = tl,
            size = Size(w, h),
            cornerRadius = CornerRadius(s * 0.08f)
        )
        drawRoundRect(
            color = StickerOutline,
            topLeft = tl,
            size = Size(w, h),
            cornerRadius = CornerRadius(s * 0.08f),
            style = outline
        )
        for (i in -1..1) {
            drawCircle(
                color = StickerOutline,
                radius = s * 0.02f,
                center = Offset(aCenter.x + i * s * 0.065f, aCenter.y)
            )
        }
    }
}

private fun DrawScope.drawBillsSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val slideY = if (anim) (sin(p * 2f * PI).toFloat() * s * 0.035f) else 0f
    val coinScaleX = if (anim) abs(cos(p * 2f * PI).toFloat()).coerceAtLeast(0.18f) else 1f

    translate(top = slideY) {
        val rw = s * 0.36f
        val rh = s * 0.44f
        val left = c.x - rw * 0.62f
        val top = c.y - rh / 2f
        val receipt = Path().apply {
            moveTo(left, top + s * 0.04f)
            quadraticTo(left, top, left + s * 0.04f, top)
            lineTo(left + rw - s * 0.04f, top)
            quadraticTo(left + rw, top, left + rw, top + s * 0.04f)
            lineTo(left + rw, top + rh)
            val steps = 4
            val stepW = rw / steps
            for (i in steps downTo 1) {
                lineTo(left + stepW * (i - 0.5f), top + rh - s * 0.04f)
                lineTo(left + stepW * (i - 1), top + rh)
            }
            close()
        }
        drawPath(receipt, color = Color(0xFFFFF8E1))
        drawPath(receipt, color = StickerOutline, style = outline)
        for (i in 0..2) {
            val ly = top + s * (0.11f + i * 0.085f)
            drawLine(
                color = Color(0xFFEF5350),
                start = Offset(left + s * 0.06f, ly),
                end = Offset(left + rw - s * (0.07f + i * 0.03f), ly),
                strokeWidth = strokeW * 0.6f,
                cap = StrokeCap.Round
            )
        }
    }

    val coinCenter = Offset(c.x + s * 0.14f, c.y + s * 0.11f)
    scale(scaleX = coinScaleX, scaleY = 1f, pivot = coinCenter) {
        drawCircle(
            color = Color(0xFFFFD642),
            radius = s * 0.125f,
            center = coinCenter
        )
        drawCircle(
            color = StickerOutline,
            radius = s * 0.125f,
            center = coinCenter,
            style = outline
        )
        drawLine(
            color = StickerOutline,
            start = Offset(coinCenter.x, coinCenter.y - s * 0.055f),
            end = Offset(coinCenter.x, coinCenter.y + s * 0.055f),
            strokeWidth = strokeW * 0.6f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawShoppingSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val rollX = if (anim) sin(p * 2f * PI).toFloat() * s * 0.055f else 0f
    val bagBounceY = if (anim) -abs(sin(p * 2f * PI)).toFloat() * s * 0.055f else 0f

    translate(left = rollX) {
        translate(top = bagBounceY) {
            val bw = s * 0.20f
            val bh = s * 0.18f
            val bLeft = c.x - bw * 0.35f
            val bTop = c.y - s * 0.22f
            drawRoundRect(
                color = Color(0xFFFFD642),
                topLeft = Offset(bLeft, bTop),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(s * 0.03f)
            )
            drawRoundRect(
                color = StickerOutline,
                topLeft = Offset(bLeft, bTop),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(s * 0.03f),
                style = Stroke(width = strokeW * 0.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        val basket = Path().apply {
            moveTo(c.x - s * 0.22f, c.y - s * 0.12f)
            lineTo(c.x - s * 0.16f, c.y - s * 0.12f)
            lineTo(c.x - s * 0.10f, c.y + s * 0.09f)
            lineTo(c.x + s * 0.18f, c.y + s * 0.09f)
            lineTo(c.x + s * 0.23f, c.y - s * 0.08f)
            lineTo(c.x - s * 0.15f, c.y - s * 0.08f)
        }
        val basketFill = Path().apply {
            moveTo(c.x - s * 0.15f, c.y - s * 0.08f)
            lineTo(c.x + s * 0.23f, c.y - s * 0.08f)
            lineTo(c.x + s * 0.18f, c.y + s * 0.09f)
            lineTo(c.x - s * 0.10f, c.y + s * 0.09f)
            close()
        }
        drawPath(basketFill, color = Color(0xFF7986CB))
        drawPath(basket, color = StickerOutline, style = outline)

        drawCircle(color = Color(0xFFFFD642), radius = s * 0.045f, center = Offset(c.x - s * 0.07f, c.y + s * 0.17f))
        drawCircle(color = StickerOutline, radius = s * 0.045f, center = Offset(c.x - s * 0.07f, c.y + s * 0.17f), style = Stroke(width = strokeW * 0.65f))
        drawCircle(color = Color(0xFFFFD642), radius = s * 0.045f, center = Offset(c.x + s * 0.15f, c.y + s * 0.17f))
        drawCircle(color = StickerOutline, radius = s * 0.045f, center = Offset(c.x + s * 0.15f, c.y + s * 0.17f), style = Stroke(width = strokeW * 0.65f))
    }
}

private fun DrawScope.drawTravelSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val cloudDrift = if (anim) sin(p * 2f * PI).toFloat() * s * 0.06f else 0f
    val planeX = if (anim) (p - 0.5f) * s * 0.20f else 0f
    val planeY = if (anim) -sin(p * PI).toFloat() * s * 0.09f else -s * 0.03f
    val planeTilt = if (anim) -cos(p * PI).toFloat() * 14f - 12f else -15f

    translate(left = cloudDrift) {
        val cc = Offset(c.x - s * 0.08f, c.y + s * 0.13f)
        drawCircle(color = Color.White, radius = s * 0.075f, center = cc)
        drawCircle(color = Color.White, radius = s * 0.06f, center = Offset(cc.x - s * 0.065f, cc.y + s * 0.015f))
        drawCircle(color = Color.White, radius = s * 0.06f, center = Offset(cc.x + s * 0.065f, cc.y + s * 0.015f))
    }

    val planeCenter = Offset(c.x + planeX, c.y - s * 0.02f + planeY)
    rotate(degrees = planeTilt, pivot = planeCenter) {
        val plane = Path().apply {
            moveTo(planeCenter.x + s * 0.21f, planeCenter.y)
            lineTo(planeCenter.x - s * 0.16f, planeCenter.y - s * 0.11f)
            lineTo(planeCenter.x - s * 0.09f, planeCenter.y)
            lineTo(planeCenter.x - s * 0.16f, planeCenter.y + s * 0.11f)
            close()
        }
        drawPath(plane, color = Color(0xFF80CBC4))
        drawPath(plane, color = StickerOutline, style = outline)
    }
}

private fun DrawScope.drawBirthdaySticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val flameScale = if (anim) 0.85f + 0.30f * sin(p * 4f * PI).toFloat() else 1f
    val flameTilt = if (anim) sin(p * 6f * PI).toFloat() * 10f else 0f

    val confettiColors = listOf(Color(0xFFFF5252), Color(0xFF40C4FF), Color(0xFF69F0AE), Color(0xFFFFD642))
    val baseOffsets = listOf(
        Offset(-0.24f, -0.22f),
        Offset(0.24f, -0.20f),
        Offset(-0.20f, -0.05f),
        Offset(0.22f, -0.03f)
    )
    baseOffsets.forEachIndexed { idx, rel ->
        val fall = if (anim) ((p + idx * 0.25f) % 1f) * s * 0.14f else 0f
        drawCircle(
            color = confettiColors[idx],
            radius = s * 0.025f,
            center = Offset(c.x + rel.x * s, c.y + rel.y * s + fall)
        )
    }

    val w = s * 0.44f
    val h = s * 0.20f
    val top = c.y + s * 0.02f
    drawRoundRect(
        color = Color(0xFFF48FB1),
        topLeft = Offset(c.x - w / 2f, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(s * 0.05f)
    )
    drawRoundRect(
        color = Color(0xFFFFF8E1),
        topLeft = Offset(c.x - w / 2f, top),
        size = Size(w, h * 0.42f),
        cornerRadius = CornerRadius(s * 0.05f)
    )
    drawRoundRect(
        color = StickerOutline,
        topLeft = Offset(c.x - w / 2f, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(s * 0.05f),
        style = outline
    )

    val candleW = s * 0.06f
    val candleH = s * 0.13f
    drawRoundRect(
        color = Color(0xFF40C4FF),
        topLeft = Offset(c.x - candleW / 2f, top - candleH),
        size = Size(candleW, candleH),
        cornerRadius = CornerRadius(s * 0.015f)
    )
    drawRoundRect(
        color = StickerOutline,
        topLeft = Offset(c.x - candleW / 2f, top - candleH),
        size = Size(candleW, candleH),
        cornerRadius = CornerRadius(s * 0.015f),
        style = Stroke(width = strokeW * 0.55f)
    )

    val flameCenter = Offset(c.x, top - candleH - s * 0.05f)
    rotate(flameTilt, pivot = Offset(c.x, top - candleH)) {
        scale(flameScale, flameScale, pivot = flameCenter) {
            val flame = Path().apply {
                moveTo(flameCenter.x, flameCenter.y - s * 0.055f)
                quadraticTo(flameCenter.x + s * 0.05f, flameCenter.y + s * 0.01f, flameCenter.x, flameCenter.y + s * 0.045f)
                quadraticTo(flameCenter.x - s * 0.05f, flameCenter.y + s * 0.01f, flameCenter.x, flameCenter.y - s * 0.055f)
                close()
            }
            drawPath(flame, color = Color(0xFFFFB300))
            drawPath(flame, color = StickerOutline, style = Stroke(width = strokeW * 0.45f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.drawHealthSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val beat = if (anim) {
        val t = p % 1f
        when {
            t < 0.14f -> 1f + (t / 0.14f) * 0.14f
            t < 0.28f -> 1.14f - ((t - 0.14f) / 0.14f) * 0.14f
            t < 0.40f -> 1f + ((t - 0.28f) / 0.12f) * 0.09f
            t < 0.54f -> 1.09f - ((t - 0.40f) / 0.14f) * 0.09f
            else -> 1f
        }
    } else 1f

    scale(beat, beat, pivot = c) {
        val heart = Path().apply {
            val top = c.y - s * 0.08f
            val bottom = c.y + s * 0.23f
            moveTo(c.x, bottom)
            cubicTo(
                c.x - s * 0.30f, c.y + s * 0.06f,
                c.x - s * 0.28f, top - s * 0.15f,
                c.x, top
            )
            cubicTo(
                c.x + s * 0.28f, top - s * 0.15f,
                c.x + s * 0.30f, c.y + s * 0.06f,
                c.x, bottom
            )
            close()
        }
        drawPath(heart, color = Color(0xFFFF5252))
        drawPath(heart, color = StickerOutline, style = outline)
    }

    val ecgSweep = if (anim) p else 1f
    val leftX = c.x - s * 0.22f
    val widthX = s * 0.44f
    val ecg = Path().apply {
        moveTo(leftX, c.y + s * 0.02f)
        lineTo(leftX + widthX * 0.28f, c.y + s * 0.02f)
        lineTo(leftX + widthX * 0.40f, c.y - s * 0.09f)
        lineTo(leftX + widthX * 0.54f, c.y + s * 0.10f)
        lineTo(leftX + widthX * 0.68f, c.y - s * 0.04f)
        lineTo(leftX + widthX * 0.78f, c.y + s * 0.02f)
        lineTo(leftX + widthX * ecgSweep.coerceIn(0.2f, 1f), c.y + s * 0.02f)
    }
    drawPath(
        ecg,
        color = Color.White,
        style = Stroke(width = strokeW * 0.68f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawPersonalSticker(
    c: Offset,
    s: Float,
    outline: Stroke,
    strokeW: Float,
    anim: Boolean,
    p: Float
) {
    val blink = anim && (p in 0.72f..0.82f)
    val waveAngle = if (anim) sin(p * 4f * PI).toFloat() * 18f else 0f

    val faceCenter = Offset(c.x - s * 0.03f, c.y)
    val faceR = s * 0.22f
    drawCircle(color = Color(0xFFFFD642), radius = faceR, center = faceCenter)
    drawCircle(color = StickerOutline, radius = faceR, center = faceCenter, style = outline)

    drawArc(
        color = Color.White.copy(alpha = 0.5f),
        startAngle = 210f,
        sweepAngle = 70f,
        useCenter = false,
        topLeft = Offset(faceCenter.x - faceR * 0.72f, faceCenter.y - faceR * 0.72f),
        size = Size(faceR * 1.44f, faceR * 1.44f),
        style = Stroke(width = strokeW * 0.55f, cap = StrokeCap.Round)
    )

    val eyeY = faceCenter.y - s * 0.045f
    val eyeLx = faceCenter.x - s * 0.075f
    val eyeRx = faceCenter.x + s * 0.075f
    if (blink) {
        drawLine(StickerOutline, Offset(eyeLx - s * 0.025f, eyeY), Offset(eyeLx + s * 0.025f, eyeY), strokeW * 0.6f, StrokeCap.Round)
        drawLine(StickerOutline, Offset(eyeRx - s * 0.025f, eyeY), Offset(eyeRx + s * 0.025f, eyeY), strokeW * 0.6f, StrokeCap.Round)
    } else {
        drawCircle(color = StickerOutline, radius = s * 0.026f, center = Offset(eyeLx, eyeY))
        drawCircle(color = StickerOutline, radius = s * 0.026f, center = Offset(eyeRx, eyeY))
    }

    drawArc(
        color = StickerOutline,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(faceCenter.x - s * 0.095f, faceCenter.y - s * 0.02f),
        size = Size(s * 0.19f, s * 0.13f),
        style = Stroke(width = strokeW * 0.68f, cap = StrokeCap.Round)
    )

    val handPivot = Offset(c.x + s * 0.21f, c.y + s * 0.07f)
    rotate(degrees = waveAngle, pivot = handPivot) {
        drawCircle(
            color = Color(0xFFFFE082),
            radius = s * 0.065f,
            center = Offset(handPivot.x + s * 0.02f, handPivot.y - s * 0.04f)
        )
        drawCircle(
            color = StickerOutline,
            radius = s * 0.065f,
            center = Offset(handPivot.x + s * 0.02f, handPivot.y - s * 0.04f),
            style = Stroke(width = strokeW * 0.55f)
        )
    }
}

/**
 * Renders a static cartoon category sticker (or transparent edge-to-edge Tasky app icon
 * for unknown/empty categories) to an Android Bitmap for notifications.
 */
fun renderCategoryIconBitmap(
    context: Context,
    categoryName: String?,
    sizePx: Int = 192
): Bitmap {
    val key = resolveCategoryKey(categoryName)
    if (key == null) {
        val clean = loadCleanAppIconBitmap(context)
        if (clean != null) {
            return Bitmap.createScaledBitmap(clean, sizePx, sizePx, true)
        }
    }

    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val s = sizePx.toFloat()
    val cx = s / 2f
    val cy = s / 2f
    val blobColorCompose = categoryColorFor(categoryName)
    val blobColorInt = android.graphics.Color.argb(
        255,
        (blobColorCompose.red * 255).toInt(),
        (blobColorCompose.green * 255).toInt(),
        (blobColorCompose.blue * 255).toInt()
    )

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val strokeW = (s * 0.052f).coerceAtLeast(3f)
    val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = STICKER_OUTLINE_INT
        strokeWidth = strokeW
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx,
            cy,
            s * 0.5f,
            intArrayOf(
                android.graphics.Color.argb(
                    80,
                    android.graphics.Color.red(blobColorInt),
                    android.graphics.Color.green(blobColorInt),
                    android.graphics.Color.blue(blobColorInt)
                ),
                android.graphics.Color.TRANSPARENT
            ),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(cx, cy, s * 0.5f, glowPaint)

    fillPaint.color = android.graphics.Color.argb(
        68,
        android.graphics.Color.red(blobColorInt),
        android.graphics.Color.green(blobColorInt),
        android.graphics.Color.blue(blobColorInt)
    )
    canvas.drawCircle(cx, cy, s * 0.44f, fillPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = blobColorInt
        strokeWidth = (s * 0.03f).coerceAtLeast(2f)
    }
    canvas.drawCircle(cx, cy, s * 0.44f, ringPaint)

    when (key) {
        "work" -> {
            canvas.drawArc(RectF(cx - s * 0.10f, cy - s * 0.23f, cx + s * 0.10f, cy - s * 0.10f), 180f, 180f, false, outlinePaint)
            val rect = RectF(cx - s * 0.24f, cy - s * 0.15f, cx + s * 0.24f, cy + s * 0.19f)
            fillPaint.color = 0xFFFFA726.toInt()
            canvas.drawRoundRect(rect, s * 0.06f, s * 0.06f, fillPaint)
            canvas.drawRoundRect(rect, s * 0.06f, s * 0.06f, outlinePaint)
            fillPaint.color = 0xFFFFD642.toInt()
            val latch = RectF(cx - s * 0.045f, cy - s * 0.03f, cx + s * 0.045f, cy + s * 0.05f)
            canvas.drawRoundRect(latch, s * 0.02f, s * 0.02f, fillPaint)
            canvas.drawRoundRect(latch, s * 0.02f, s * 0.02f, outlinePaint)
        }
        "study" -> {
            fillPaint.color = 0xFFFFEB3B.toInt()
            canvas.drawCircle(cx, cy - s * 0.19f, s * 0.075f, fillPaint)
            canvas.drawCircle(cx, cy - s * 0.19f, s * 0.075f, outlinePaint)
            val book = RectF(cx - s * 0.23f, cy - s * 0.02f, cx + s * 0.23f, cy + s * 0.22f)
            fillPaint.color = 0xFF90CAF9.toInt()
            canvas.drawRoundRect(book, s * 0.04f, s * 0.04f, fillPaint)
            canvas.drawRoundRect(book, s * 0.04f, s * 0.04f, outlinePaint)
            canvas.drawLine(cx, cy - s * 0.02f, cx, cy + s * 0.22f, outlinePaint)
        }
        "meeting" -> {
            val b2 = RectF(cx - s * 0.05f, cy - s * 0.20f, cx + s * 0.24f, cy + s * 0.04f)
            fillPaint.color = 0xFFFFD642.toInt()
            canvas.drawRoundRect(b2, s * 0.07f, s * 0.07f, fillPaint)
            canvas.drawRoundRect(b2, s * 0.07f, s * 0.07f, outlinePaint)
            val b1 = RectF(cx - s * 0.24f, cy - s * 0.05f, cx + s * 0.08f, cy + s * 0.19f)
            fillPaint.color = 0xFFF48FB1.toInt()
            canvas.drawRoundRect(b1, s * 0.07f, s * 0.07f, fillPaint)
            canvas.drawRoundRect(b1, s * 0.07f, s * 0.07f, outlinePaint)
        }
        "bills" -> {
            val rec = RectF(cx - s * 0.21f, cy - s * 0.21f, cx + s * 0.12f, cy + s * 0.21f)
            fillPaint.color = 0xFFFFF8E1.toInt()
            canvas.drawRoundRect(rec, s * 0.04f, s * 0.04f, fillPaint)
            canvas.drawRoundRect(rec, s * 0.04f, s * 0.04f, outlinePaint)
            fillPaint.color = 0xFFFFD642.toInt()
            canvas.drawCircle(cx + s * 0.14f, cy + s * 0.11f, s * 0.11f, fillPaint)
            canvas.drawCircle(cx + s * 0.14f, cy + s * 0.11f, s * 0.11f, outlinePaint)
        }
        "shopping" -> {
            val bag = RectF(cx - s * 0.08f, cy - s * 0.21f, cx + s * 0.11f, cy - s * 0.05f)
            fillPaint.color = 0xFFFFD642.toInt()
            canvas.drawRoundRect(bag, s * 0.03f, s * 0.03f, fillPaint)
            canvas.drawRoundRect(bag, s * 0.03f, s * 0.03f, outlinePaint)
            val cart = RectF(cx - s * 0.16f, cy - s * 0.07f, cx + s * 0.20f, cy + s * 0.10f)
            fillPaint.color = 0xFF7986CB.toInt()
            canvas.drawRoundRect(cart, s * 0.04f, s * 0.04f, fillPaint)
            canvas.drawRoundRect(cart, s * 0.04f, s * 0.04f, outlinePaint)
            fillPaint.color = 0xFFFFD642.toInt()
            canvas.drawCircle(cx - s * 0.07f, cy + s * 0.18f, s * 0.045f, fillPaint)
            canvas.drawCircle(cx + s * 0.13f, cy + s * 0.18f, s * 0.045f, fillPaint)
        }
        "travel" -> {
            fillPaint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(cx - s * 0.06f, cy + s * 0.13f, s * 0.075f, fillPaint)
            val p = AndroidPath().apply {
                moveTo(cx + s * 0.20f, cy - s * 0.06f)
                lineTo(cx - s * 0.15f, cy - s * 0.16f)
                lineTo(cx - s * 0.08f, cy - s * 0.04f)
                lineTo(cx - s * 0.13f, cy + s * 0.09f)
                close()
            }
            fillPaint.color = 0xFF80CBC4.toInt()
            canvas.drawPath(p, fillPaint)
            canvas.drawPath(p, outlinePaint)
        }
        "birthday" -> {
            val cake = RectF(cx - s * 0.21f, cy + s * 0.02f, cx + s * 0.21f, cy + s * 0.21f)
            fillPaint.color = 0xFFF48FB1.toInt()
            canvas.drawRoundRect(cake, s * 0.05f, s * 0.05f, fillPaint)
            canvas.drawRoundRect(cake, s * 0.05f, s * 0.05f, outlinePaint)
            fillPaint.color = 0xFF40C4FF.toInt()
            canvas.drawRect(cx - s * 0.03f, cy - s * 0.11f, cx + s * 0.03f, cy + s * 0.02f, fillPaint)
            fillPaint.color = 0xFFFFB300.toInt()
            canvas.drawCircle(cx, cy - s * 0.16f, s * 0.045f, fillPaint)
        }
        "health" -> {
            val heart = AndroidPath().apply {
                val top = cy - s * 0.08f
                val bottom = cy + s * 0.22f
                moveTo(cx, bottom)
                cubicTo(cx - s * 0.28f, cy + s * 0.06f, cx - s * 0.26f, top - s * 0.14f, cx, top)
                cubicTo(cx + s * 0.26f, top - s * 0.14f, cx + s * 0.28f, cy + s * 0.06f, cx, bottom)
                close()
            }
            fillPaint.color = 0xFFFF5252.toInt()
            canvas.drawPath(heart, fillPaint)
            canvas.drawPath(heart, outlinePaint)
        }
        "personal" -> {
            fillPaint.color = 0xFFFFD642.toInt()
            canvas.drawCircle(cx, cy, s * 0.22f, fillPaint)
            canvas.drawCircle(cx, cy, s * 0.22f, outlinePaint)
            fillPaint.color = STICKER_OUTLINE_INT
            canvas.drawCircle(cx - s * 0.075f, cy - s * 0.04f, s * 0.025f, fillPaint)
            canvas.drawCircle(cx + s * 0.075f, cy - s * 0.04f, s * 0.025f, fillPaint)
            canvas.drawArc(RectF(cx - s * 0.09f, cy - s * 0.02f, cx + s * 0.09f, cy + s * 0.11f), 20f, 140f, false, outlinePaint)
        }
        "gym" -> {
            fillPaint.color = 0xFFCFD8DC.toInt()
            val bar = RectF(cx - s * 0.20f, cy - s * 0.035f, cx + s * 0.20f, cy + s * 0.035f)
            canvas.drawRoundRect(bar, s * 0.03f, s * 0.03f, fillPaint)
            canvas.drawRoundRect(bar, s * 0.03f, s * 0.03f, outlinePaint)
            fillPaint.color = 0xFFFF5722.toInt()
            val leftPlate = RectF(cx - s * 0.24f, cy - s * 0.16f, cx - s * 0.14f, cy + s * 0.16f)
            val rightPlate = RectF(cx + s * 0.14f, cy - s * 0.16f, cx + s * 0.24f, cy + s * 0.16f)
            canvas.drawRoundRect(leftPlate, s * 0.035f, s * 0.035f, fillPaint)
            canvas.drawRoundRect(leftPlate, s * 0.035f, s * 0.035f, outlinePaint)
            canvas.drawRoundRect(rightPlate, s * 0.035f, s * 0.035f, fillPaint)
            canvas.drawRoundRect(rightPlate, s * 0.035f, s * 0.035f, outlinePaint)
        }
        "drink water" -> {
            val glass = AndroidPath().apply {
                moveTo(cx - s * 0.17f, cy - s * 0.21f)
                lineTo(cx + s * 0.17f, cy - s * 0.21f)
                lineTo(cx + s * 0.12f, cy + s * 0.21f)
                lineTo(cx - s * 0.12f, cy + s * 0.21f)
                close()
            }
            fillPaint.color = 0xFFE1F5FE.toInt()
            canvas.drawPath(glass, fillPaint)
            val water = AndroidPath().apply {
                moveTo(cx - s * 0.145f, cy - s * 0.02f)
                lineTo(cx + s * 0.145f, cy - s * 0.02f)
                lineTo(cx + s * 0.12f, cy + s * 0.21f)
                lineTo(cx - s * 0.12f, cy + s * 0.21f)
                close()
            }
            fillPaint.color = 0xFF29B6F6.toInt()
            canvas.drawPath(water, fillPaint)
            canvas.drawPath(glass, outlinePaint)
        }
        "video" -> {
            val box = RectF(cx - s * 0.26f, cy - s * 0.19f, cx + s * 0.26f, cy + s * 0.19f)
            fillPaint.color = 0xFFFF1744.toInt()
            canvas.drawRoundRect(box, s * 0.09f, s * 0.09f, fillPaint)
            canvas.drawRoundRect(box, s * 0.09f, s * 0.09f, outlinePaint)
            val tri = AndroidPath().apply {
                moveTo(cx - s * 0.065f, cy - s * 0.10f)
                lineTo(cx + s * 0.105f, cy - s * 0.02f)
                lineTo(cx - s * 0.065f, cy + s * 0.06f)
                close()
            }
            fillPaint.color = 0xFFFFFFFF.toInt()
            canvas.drawPath(tri, fillPaint)
            canvas.drawPath(tri, outlinePaint)
        }
    }
    return bitmap
}
