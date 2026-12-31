package com.example.desktop.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Full-bleed themed canvas backdrop:
 * - Atmospheric Glass: deep twilight vertical gradient + soft cyan/indigo radial atmospheric glow.
 * - Aero Telemetry: matte carbon-graphite with subtle precision telemetry dot grid.
 * - Daylight Nordic: serene warm porcelain mist vertical gradient.
 */
@Composable
fun SkyPulseCanvasBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val t = LocalSkyPulseTokens.current
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(t.canvasTop, t.canvasBottom))
        )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Atmospheric ambient radial glow (strongest in Glass, subtle in Nordic/Aero)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(t.ambientGlowPrimary, Color.Transparent),
                    center = Offset(w * 0.16f, h * 0.04f),
                    radius = (w * 0.62f).coerceAtLeast(360f)
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(t.ambientGlowSecondary, Color.Transparent),
                    center = Offset(w * 0.86f, h * 0.14f),
                    radius = (w * 0.50f).coerceAtLeast(300f)
                )
            )

            // Precision dot-grid backdrop for Aero Telemetry
            if (t.showAeroGrid) {
                val spacing = 26.dp.toPx()
                val dotColor = Color(0x1694A3B8)
                var x = spacing * 0.5f
                while (x < w) {
                    var y = spacing * 0.5f
                    while (y < h) {
                        drawCircle(dotColor, radius = 1.15f, center = Offset(x, y))
                        y += spacing
                    }
                    x += spacing
                }
            }
        }
        content()
    }
}

/**
 * Primary themed surface card used across all 6 desktop screens.
 */
@Composable
fun SkyPulseCard(
    modifier: Modifier = Modifier,
    isHero: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val t = LocalSkyPulseTokens.current
    val shape = RoundedCornerShape(t.cardRadius)
    val borderBrush = Brush.verticalGradient(
        listOf(t.cardTopHighlight, t.cardBorder)
    )
    val bgModifier = if (isHero) {
        Modifier.background(
            brush = Brush.linearGradient(
                colors = listOf(t.heroGradStart, t.heroGradEnd)
            ),
            shape = shape
        )
    } else {
        Modifier.background(color = t.cardBg, shape = shape)
    }

    Column(
        modifier = modifier
            .then(
                if (t.cardShadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = t.cardShadowElevation,
                        shape = shape,
                        ambientColor = Color(0x140F172A),
                        spotColor = Color(0x140F172A)
                    )
                } else Modifier
            )
            .clip(shape)
            .then(bgModifier)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Nested subtle sub-panel (metric tiles, station rows, commute boxes, network rows).
 */
@Composable
fun SkyPulseSubCard(
    modifier: Modifier = Modifier,
    accentBorder: Color? = null,
    backgroundColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val t = LocalSkyPulseTokens.current
    val shape = RoundedCornerShape(t.subRadius)
    Column(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor ?: t.cardSubtleBg)
            .border(1.dp, accentBorder ?: t.cardBorder, shape)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Clean selectable pill chip replacing muddy Material3 default tonal chips.
 */
@Composable
fun SkyPulsePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: (@Composable () -> Unit)? = null
) {
    val t = LocalSkyPulseTokens.current
    val shape = RoundedCornerShape(t.pillRadius)
    Surface(
        shape = shape,
        color = if (selected) t.accentSoft else t.cardSubtleBg,
        border = BorderStroke(1.dp, if (selected) t.accentBorder else t.cardBorder),
        modifier = modifier.clip(shape).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            leadingContent?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else BodyFontFamily,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) t.accentText else t.textSecondary,
                maxLines = 1
            )
        }
    }
}

/**
 * Crisp semantic status badge (Trusted, Good, Outlier, AES-256-GCM, 55% • 12 STN).
 */
@Composable
fun SkyPulseBadge(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    borderColor: Color = Color.Transparent,
    modifier: Modifier = Modifier
) {
    val t = LocalSkyPulseTokens.current
    val shape = RoundedCornerShape(t.pillRadius)
    Surface(
        shape = shape,
        color = backgroundColor,
        border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = TelemetryMonoFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * Section title that adapts to Aero Telemetry's uppercase cockpit headers vs Glass/Nordic clean headings.
 */
@Composable
fun SkyPulseSectionTitle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val t = LocalSkyPulseTokens.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (t.preferMonoNumbers) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = TelemetryMonoFamily,
                    letterSpacing = 0.9.sp,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = t.textPrimary
            )
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = t.textPrimary
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = t.textMuted
            )
        }
    }
}
