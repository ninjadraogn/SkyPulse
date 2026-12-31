package com.example.ui.forecast

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelSunGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dynamic full-bleed painterly atmospheric backdrop matching Google/Pixel Weather's
 * soft layered cloud sky aesthetic. Responds smoothly to weather code and day/night.
 */
@Composable
fun AtmosphericWeatherBackdrop(
    weatherCode: Int,
    isDay: Boolean,
    oledTrueBlack: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (oledTrueBlack) {
        Canvas(modifier = modifier) {
            drawRect(color = Color.Black)
        }
        return
    }

    val infinite = rememberInfiniteTransition(label = "sky_drift")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cloud_drift_phase"
    )
    val particlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "precip_particle_phase"
    )
    val lightningPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "storm_lightning_phase"
    )

    val isStorm = weatherCode >= 95
    val isSnow = weatherCode in 71..77 || weatherCode in 85..86
    val isRain = (weatherCode in 51..67 || weatherCode in 80..82)
    val isCloudy = weatherCode in 2..48
    val isClear = weatherCode <= 1

    val skyColors = when {
        isStorm -> listOf(Color(0xFF151824), Color(0xFF23293D), Color(0xFF384057), Color(0xFF474F66))
        isSnow && isDay -> listOf(Color(0xFF31445A), Color(0xFF4B627A), Color(0xFF677E96), Color(0xFF8197AE))
        isSnow && !isDay -> listOf(Color(0xFF182233), Color(0xFF27354A), Color(0xFF3A4B63), Color(0xFF4C5F78))
        isRain && isDay -> listOf(Color(0xFF263344), Color(0xFF3A4B60), Color(0xFF516378), Color(0xFF60738A))
        isRain && !isDay -> listOf(Color(0xFF1B212D), Color(0xFF2C3647), Color(0xFF424E61), Color(0xFF505D72))
        isCloudy && isDay -> listOf(Color(0xFF334358), Color(0xFF4D6078), Color(0xFF687D96), Color(0xFF7B90A8))
        isCloudy && !isDay -> listOf(Color(0xFF23262E), Color(0xFF3A424E), Color(0xFF536070), Color(0xFF667587))
        isClear && isDay -> listOf(Color(0xFF164A84), Color(0xFF266CB5), Color(0xFF498FD2), Color(0xFF6AAEE6))
        else -> listOf(Color(0xFF0B1324), Color(0xFF172542), Color(0xFF26385C), Color(0xFF35496E))
    }

    val cloudTintLight = when {
        isStorm -> Color(0xFF69728C)
        isSnow -> Color(0xFFC8D9EB)
        isClear && isDay -> Color(0xFFAAD4FA)
        isClear && !isDay -> Color(0xFF516A99)
        isDay -> Color(0xFF9EB3C9)
        else -> Color(0xFF7E8C9E)
    }

    val cloudTintDark = when {
        isStorm -> Color(0xFF111521)
        isSnow && isDay -> Color(0xFF3B4F66)
        isClear && isDay -> Color(0xFF1E5C9E)
        isClear && !isDay -> Color(0xFF0B1222)
        isDay -> Color(0xFF2F3F52)
        else -> Color(0xFF1D2028)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Base atmospheric vertical sky gradient
        drawRect(
            brush = Brush.verticalGradient(colors = skyColors)
        )

        val dx = (drift - 0.5f) * w * 0.08f

        if (isClear && isDay) {
            val sunCenter = Offset(w * 0.82f + dx * 0.3f, h * 0.13f)
            // Warm solar halo near upper right
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF3C7).copy(alpha = 0.40f),
                        Color(0xFFFFD88A).copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = sunCenter,
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = sunCenter
            )
            // Soft diagonal sunbeams drifting subtly with cloud phase
            for (beam in 0..3) {
                val sway = sin((drift * 2f * PI + beam * 1.1).toDouble()).toFloat() * 0.03f
                val beamPath = Path().apply {
                    val startX = sunCenter.x - w * (0.04f + beam * 0.06f)
                    val endSpread = w * (0.24f + beam * 0.18f + sway)
                    moveTo(startX, sunCenter.y)
                    lineTo(startX - w * 0.06f, sunCenter.y + h * 0.02f)
                    lineTo(startX - endSpread - w * 0.14f, h * 0.64f)
                    lineTo(startX - endSpread + w * 0.02f, h * 0.64f)
                    close()
                }
                drawPath(
                    path = beamPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFF5D6).copy(alpha = 0.11f),
                            Color(0xFFFFE4A3).copy(alpha = 0.03f),
                            Color.Transparent
                        ),
                        startY = sunCenter.y,
                        endY = h * 0.64f
                    )
                )
            }
        } else if (weatherCode <= 2 && !isDay) {
            // Soft lunar glow + twinkling starfield
            val starOpacityScale = if (isClear) 1.0f else 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFC7DCFF).copy(alpha = 0.24f * starOpacityScale),
                        Color(0xFF7BA4E8).copy(alpha = 0.07f * starOpacityScale),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.78f, h * 0.15f),
                    radius = w * 0.55f
                ),
                radius = w * 0.55f,
                center = Offset(w * 0.78f, h * 0.15f)
            )
            val starSeeds = listOf(
                0.09f to 0.06f, 0.21f to 0.14f, 0.36f to 0.08f, 0.52f to 0.11f,
                0.67f to 0.07f, 0.85f to 0.09f, 0.14f to 0.22f, 0.31f to 0.26f,
                0.48f to 0.21f, 0.62f to 0.27f, 0.77f to 0.24f, 0.92f to 0.19f,
                0.07f to 0.33f, 0.25f to 0.36f, 0.43f to 0.32f, 0.69f to 0.35f,
                0.88f to 0.31f, 0.18f to 0.42f
            )
            starSeeds.forEachIndexed { idx, (sx, sy) ->
                val wave = sin((drift * 4f * PI + idx * 1.15).toDouble()).toFloat()
                val twinkle = (0.38f + 0.42f * (wave * 0.5f + 0.5f)) * starOpacityScale
                drawCircle(
                    color = Color(0xFFEAF2FF).copy(alpha = twinkle.coerceIn(0.12f, 0.88f)),
                    radius = if (idx % 4 == 0) 2.8f else if (idx % 2 == 0) 2.0f else 1.4f,
                    center = Offset(w * sx, h * sy)
                )
            }
        }

        // Painterly misty cloud ridges (layered soft radial puffs + undulating cloud billows)
        val cloudAlphaScale = if (isClear) 0.24f else 0.74f
        val puffs = listOf(
            Triple(Offset(w * 0.24f + dx, h * 0.08f), w * 0.58f, cloudTintDark.copy(alpha = 0.52f * cloudAlphaScale)),
            Triple(Offset(w * 0.78f - dx * 0.8f, h * 0.14f), w * 0.64f, cloudTintLight.copy(alpha = 0.34f * cloudAlphaScale)),
            Triple(Offset(w * 0.48f + dx * 0.6f, h * 0.24f), w * 0.75f, cloudTintLight.copy(alpha = 0.28f * cloudAlphaScale)),
            Triple(Offset(w * 0.16f - dx * 0.5f, h * 0.36f), w * 0.62f, cloudTintDark.copy(alpha = 0.30f * cloudAlphaScale)),
            Triple(Offset(w * 0.85f + dx * 0.5f, h * 0.46f), w * 0.72f, cloudTintLight.copy(alpha = 0.36f * cloudAlphaScale)),
            Triple(Offset(w * 0.32f - dx * 0.4f, h * 0.62f), w * 0.78f, cloudTintLight.copy(alpha = 0.30f * cloudAlphaScale)),
            Triple(Offset(w * 0.74f + dx * 0.4f, h * 0.78f), w * 0.82f, cloudTintLight.copy(alpha = 0.26f * cloudAlphaScale))
        )

        puffs.forEach { (center, radius, color) ->
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color, color.copy(alpha = color.alpha * 0.45f), Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }

        // Soft undulating cloud wave ridges matching Pixel Weather's volumetric haze
        drawCloudWave(
            yBase = h * 0.17f,
            amplitude = h * 0.032f,
            phase = dx * 0.008f,
            topColor = cloudTintDark.copy(alpha = 0.35f * cloudAlphaScale),
            bottomColor = Color.Transparent
        )
        drawCloudWave(
            yBase = h * 0.38f,
            amplitude = h * 0.042f,
            phase = -dx * 0.006f + 1.4f,
            topColor = cloudTintLight.copy(alpha = 0.22f * cloudAlphaScale),
            bottomColor = Color.Transparent
        )

        // Distant sheet-lightning flash pulse during thunderstorms
        if (isStorm) {
            val flashIntensity = when {
                lightningPhase in 0.76f..0.79f -> (1f - kotlin.math.abs(lightningPhase - 0.775f) / 0.015f) * 0.24f
                lightningPhase in 0.81f..0.835f -> (1f - kotlin.math.abs(lightningPhase - 0.8225f) / 0.0125f) * 0.16f
                else -> 0f
            }.coerceAtLeast(0f)
            if (flashIntensity > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFDCEBFF).copy(alpha = flashIntensity),
                            Color(0xFF9AC2FF).copy(alpha = flashIntensity * 0.35f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.68f, h * 0.16f),
                        radius = w * 0.85f
                    ),
                    radius = w * 0.85f,
                    center = Offset(w * 0.68f, h * 0.16f)
                )
            }
        }

        // Layered falling snowflakes for winter precipitation
        if (isSnow) {
            for (i in 0..32) {
                val depth = if (i % 3 == 0) 1.0f else if (i % 2 == 0) 0.7f else 0.45f
                val speed = 0.55f + depth * 0.45f
                val baseX = ((i * 0.173f) % 1.0f) * w
                val sway = sin((particlePhase * 2f * PI + i * 0.85).toDouble()).toFloat() * (14f * depth)
                val y = (((i * 0.137f) + particlePhase * speed) % 1.0f) * h
                val x = (baseX + sway + w) % w
                drawCircle(
                    color = Color(0xFFEAF4FF).copy(alpha = 0.18f + 0.32f * depth),
                    radius = 2.0f + depth * 2.6f,
                    center = Offset(x, y)
                )
            }
        } else if (isRain || isStorm) {
            // Dual-layer angled atmospheric rain streaks
            val streakCount = if (isStorm) 32 else 22
            for (i in 0 until streakCount) {
                val isForeground = i % 3 == 0
                val speed = if (isForeground) 2.0f else 1.3f
                val xFrac = ((i * 0.113f + (if (isForeground) 0.04f else 0f)) - particlePhase * 0.18f + 2f) % 1.0f
                val yFrac = ((i * 0.197f) + particlePhase * speed) % 1.0f
                val x = xFrac * w
                val y = yFrac * h
                val length = if (isForeground) 42f else 26f
                val slant = if (isStorm) 14f else 9f
                val alpha = if (isStorm) (if (isForeground) 0.24f else 0.13f) else (if (isForeground) 0.18f else 0.10f)
                drawLine(
                    color = Color(0xFFCCE4FF).copy(alpha = alpha),
                    start = Offset(x, y),
                    end = Offset(x - slant, y + length),
                    strokeWidth = if (isForeground) 2.2f else 1.4f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun DrawScope.drawCloudWave(
    yBase: Float,
    amplitude: Float,
    phase: Float,
    topColor: Color,
    bottomColor: Color
) {
    val path = Path().apply {
        moveTo(0f, yBase)
        val steps = 28
        for (i in 0..steps) {
            val frac = i.toFloat() / steps
            val x = frac * size.width
            val y = yBase +
                sin(frac * 2.4 * PI + phase).toFloat() * amplitude +
                cos(frac * 4.2 * PI - phase * 0.7f).toFloat() * (amplitude * 0.45f)
            lineTo(x, y)
        }
        lineTo(size.width, yBase + amplitude * 4.5f)
        lineTo(0f, yBase + amplitude * 4.5f)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(topColor, bottomColor),
            startY = yBase - amplitude,
            endY = yBase + amplitude * 4.5f
        )
    )
}

/**
 * Material 3 Expressive scalloped cookie shape (used for Pixel Weather's UV Index tile).
 */
fun scallopedCookieShape(
    lobes: Int = 12,
    depthFraction: Float = 0.075f
): Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseR = size.minDimension / 2f
    val innerR = baseR * (1f - depthFraction)
    val amp = baseR * depthFraction
    val samples = lobes * 16

    for (i in 0..samples) {
        val theta = (i.toDouble() / samples.toDouble()) * 2.0 * PI
        val r = innerR + amp * (0.5 + 0.5 * cos(lobes * theta)).toFloat()
        val x = cx + (r * cos(theta)).toFloat()
        val y = cy + (r * sin(theta)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Creates a smooth scalloped path directly inside a DrawScope (used for the Visibility inner wave disc).
 */
fun buildScallopedPath(
    cx: Float,
    cy: Float,
    outerRadius: Float,
    lobes: Int = 16,
    depthFraction: Float = 0.055f
): Path {
    val path = Path()
    val amp = outerRadius * depthFraction
    val meanR = outerRadius - amp
    val samples = lobes * 14
    for (i in 0..samples) {
        val theta = (i.toDouble() / samples.toDouble()) * 2.0 * PI
        val r = meanR + amp * cos(lobes * theta).toFloat()
        val x = cx + (r * cos(theta)).toFloat()
        val y = cy + (r * sin(theta)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/**
 * Crisp multi-tone expressive weather icon drawn on Canvas to match Google Weather's
 * clean outline-cloud + colored sun/moon/raindrop visual style.
 */
@Composable
fun ExpressiveWeatherGlyph(
    weatherCode: Int,
    isDay: Boolean = true,
    size: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = (w * 0.075f).coerceIn(2f, 4.5f)
        val cloudStroke = Color(0xFFBFC8D4)

        when {
            weatherCode == 0 -> {
                if (isDay) {
                    drawSunScallop(
                        cx = w * 0.5f,
                        cy = h * 0.5f,
                        radius = w * 0.36f,
                        color = PixelSunGold
                    )
                } else {
                    drawCrescentMoon(
                        cx = w * 0.5f,
                        cy = h * 0.5f,
                        radius = w * 0.33f,
                        color = PixelRainBlue
                    )
                }
            }

            weatherCode in 1..2 -> {
                if (isDay) {
                    drawSunScallop(
                        cx = w * 0.37f,
                        cy = h * 0.36f,
                        radius = w * 0.24f,
                        color = PixelSunGold
                    )
                } else {
                    drawCrescentMoon(
                        cx = w * 0.34f,
                        cy = h * 0.34f,
                        radius = w * 0.22f,
                        color = PixelRainBlue
                    )
                }
                drawOutlineCloud(
                    cx = w * 0.56f,
                    cy = h * 0.62f,
                    scale = w * 0.42f,
                    strokeColor = cloudStroke,
                    strokeWidth = strokeW,
                    fillColor = Color(0xFF0A0D12)
                )
            }

            weatherCode in 3..48 -> {
                drawOutlineCloud(
                    cx = w * 0.5f,
                    cy = h * 0.56f,
                    scale = w * 0.46f,
                    strokeColor = cloudStroke,
                    strokeWidth = strokeW,
                    fillColor = Color.Transparent
                )
            }

            weatherCode in 95..99 -> {
                drawOutlineCloud(
                    cx = w * 0.5f,
                    cy = h * 0.44f,
                    scale = w * 0.43f,
                    strokeColor = cloudStroke,
                    strokeWidth = strokeW,
                    fillColor = Color.Transparent
                )
                val bolt = Path().apply {
                    moveTo(w * 0.54f, h * 0.54f)
                    lineTo(w * 0.41f, h * 0.72f)
                    lineTo(w * 0.52f, h * 0.72f)
                    lineTo(w * 0.44f, h * 0.92f)
                    lineTo(w * 0.63f, h * 0.67f)
                    lineTo(w * 0.52f, h * 0.67f)
                    close()
                }
                drawPath(bolt, color = PixelSunGold)
            }

            else -> {
                // Rain / Snow / Showers
                drawOutlineCloud(
                    cx = w * 0.5f,
                    cy = h * 0.44f,
                    scale = w * 0.44f,
                    strokeColor = cloudStroke,
                    strokeWidth = strokeW,
                    fillColor = Color.Transparent
                )
                val dropColor = if (weatherCode in 71..77 || weatherCode in 85..86) {
                    Color(0xFFDCEBFF)
                } else {
                    PixelRainBlue
                }
                drawCircle(color = dropColor, radius = w * 0.068f, center = Offset(w * 0.36f, h * 0.74f))
                drawCircle(color = dropColor, radius = w * 0.068f, center = Offset(w * 0.51f, h * 0.83f))
                drawCircle(color = dropColor, radius = w * 0.068f, center = Offset(w * 0.64f, h * 0.74f))
            }
        }
    }
}

private fun DrawScope.drawSunScallop(
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color
) {
    val path = buildScallopedPath(cx, cy, radius, lobes = 10, depthFraction = 0.08f)
    drawPath(path = path, color = color)
}

private fun DrawScope.drawCrescentMoon(
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color
) {
    val path = Path().apply {
        val steps = 36
        for (i in 0..steps) {
            val a = -0.35 * PI + (i.toDouble() / steps) * 1.45 * PI
            val x = cx + (radius * cos(a)).toFloat()
            val y = cy + (radius * sin(a)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        for (i in steps downTo 0) {
            val a = -0.35 * PI + (i.toDouble() / steps) * 1.45 * PI
            val x = cx + radius * 0.36f + (radius * 0.76f * cos(a)).toFloat()
            val y = cy - radius * 0.14f + (radius * 0.76f * sin(a)).toFloat()
            lineTo(x, y)
        }
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawOutlineCloud(
    cx: Float,
    cy: Float,
    scale: Float,
    strokeColor: Color,
    strokeWidth: Float,
    fillColor: Color
) {
    val path = Path().apply {
        val left = cx - scale * 0.85f
        val right = cx + scale * 0.85f
        val bottom = cy + scale * 0.42f
        val rLeft = scale * 0.34f
        val rTop = scale * 0.46f
        val rRight = scale * 0.30f

        moveTo(left + rLeft * 0.7f, bottom)
        cubicTo(
            left - rLeft * 0.3f, bottom,
            left - rLeft * 0.35f, bottom - rLeft * 1.55f,
            cx - scale * 0.34f, bottom - rLeft * 1.52f
        )
        cubicTo(
            cx - scale * 0.25f, bottom - rTop * 2.15f,
            cx + scale * 0.36f, bottom - rTop * 2.08f,
            cx + scale * 0.40f, bottom - rRight * 1.55f
        )
        cubicTo(
            right + rRight * 0.28f, bottom - rRight * 1.45f,
            right + rRight * 0.24f, bottom,
            right - rRight * 0.45f, bottom
        )
        close()
    }
    if (fillColor != Color.Transparent) {
        drawPath(path = path, color = fillColor)
    }
    drawPath(
        path = path,
        color = strokeColor,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
