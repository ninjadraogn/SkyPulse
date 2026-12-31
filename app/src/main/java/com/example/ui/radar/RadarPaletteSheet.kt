package com.example.ui.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.weather.CURATED_ACCESSIBLE_SWATCHES
import com.example.data.weather.PaletteColorSlot
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.RadarPalettePreset
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarPaletteSheet(
    config: RadarColorPaletteConfig,
    onUpdateConfig: (RadarColorPaletteConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSlot by remember { mutableStateOf<PaletteColorSlot?>(PaletteColorSlot.RADAR_HEAVY) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Palette,
                    contentDescription = null,
                    tint = PixelWarmPeach,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Radar & Storm Color Palette",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Colorblind-safe presets, non-color track shapes & custom layer swatches",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            // Live Interactive Preview of Radar Echoes, Velocity Pair & Storm Tracking Geometry
            RadarPaletteLivePreviewCard(config = config)

            // Colorblind-Friendly Presets Section
            Text(
                text = "COLORBLIND-FRIENDLY PRESETS",
                style = MaterialTheme.typography.labelSmall,
                color = PixelWarmPeach,
                fontWeight = FontWeight.Bold
            )

            if (config.preset == RadarPalettePreset.CUSTOM) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PixelWarmPeach.copy(alpha = 0.16f),
                    border = BorderStroke(1.2.dp, PixelWarmPeach),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Custom Palette Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Fine-tuned below — select any preset to switch or keep customizing",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RadarPalettePreset.entries
                    .filter { it != RadarPalettePreset.CUSTOM }
                    .forEach { preset ->
                        val previewPreset = remember(preset) {
                            RadarColorPaletteConfig.forPreset(preset)
                        }
                        val isSelected = config.preset == preset
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isSelected) Color(0xFF1F242D) else PixelCardBlack,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.10f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateConfig(
                                        RadarColorPaletteConfig.forPreset(
                                            preset = preset,
                                            distinctSeverityPatterns = config.distinctSeverityPatterns,
                                            highContrastOutlines = config.highContrastOutlines
                                        )
                                    )
                                }
                                .testTag("palette_preset_${preset.name}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = preset.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (preset.isColorblindSafe) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = Color.White.copy(alpha = 0.12f)
                                                ) {
                                                    Text(
                                                        text = "CVD Safe",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = PixelWarmPeach,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f)
                                        )
                                    }
                                    if (isSelected) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(PixelWarmPeach)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Selected palette",
                                                tint = Color(0xFF1F1309),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                                // 4-Stop Radar Ramp + 4 Storm Severity Swatch Dots
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                Brush.horizontalGradient(
                                                    previewPreset.radarStopsArgb.map { Color(it) }
                                                )
                                            )
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf(
                                            previewPreset.stormPrecipCellArgb,
                                            previewPreset.stormConvectiveArgb,
                                            previewPreset.stormSevereArgb,
                                            previewPreset.stormTornadoArgb
                                        ).forEach { argb ->
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(argb))
                                                    .border(1.dp, Color.Black.copy(alpha = 0.6f), CircleShape)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
            }

            // Accessibility Visual Cues Beyond Color
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "NON-COLOR VISUAL CUES",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmPeach,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "Distinct Severity Shapes & Line Styles",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Tornado: solid + diamond • Severe: dashed + square • Heavy: dotted + circle",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                        Switch(
                            checked = config.distinctSeverityPatterns,
                            onCheckedChange = { enabled ->
                                onUpdateConfig(config.copy(distinctSeverityPatterns = enabled))
                            },
                            modifier = Modifier.testTag("palette_toggle_distinct_patterns")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "High-Contrast Dark Halos",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Adds dark casing around storm tracks and markers for satellite & bright maps",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                        Switch(
                            checked = config.highContrastOutlines,
                            onCheckedChange = { enabled ->
                                onUpdateConfig(config.copy(highContrastOutlines = enabled))
                            },
                            modifier = Modifier.testTag("palette_toggle_contrast_halos")
                        )
                    }
                }
            }

            // Custom Per-Slot Color Editor
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "CUSTOMIZE INDIVIDUAL LAYER COLORS",
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any radar intensity stop, Doppler velocity channel, or storm severity tier below to assign a custom color.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )

                    val sections = listOf("Radar Layers", "Storm Tracking")
                    sections.forEach { sectionName ->
                        Text(
                            text = sectionName,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        val slots = PaletteColorSlot.entries.filter { it.section == sectionName }
                        slots.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { slot ->
                                    val isSlotActive = selectedSlot == slot
                                    val slotColor = Color(config.valueForSlot(slot))
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isSlotActive) Color(0xFF262D38) else Color(0xFF141821),
                                        border = BorderStroke(
                                            width = if (isSlotActive) 1.5.dp else 1.dp,
                                            color = if (isSlotActive) PixelWarmPeach else Color.White.copy(alpha = 0.10f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clickable {
                                                selectedSlot = if (isSlotActive) null else slot
                                            }
                                            .testTag("palette_slot_${slot.name}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(slotColor)
                                                    .border(1.2.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                            )
                                            Text(
                                                text = slot.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // 12-Swatch Curated Accessible Picker Grid for the Selected Slot
                    val activeSlot = selectedSlot
                    if (activeSlot != null) {
                        val currentArgb = config.valueForSlot(activeSlot)
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF161C27),
                            border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Pick Color for ${activeSlot.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PixelWarmPeach,
                                    fontWeight = FontWeight.SemiBold
                                )
                                CURATED_ACCESSIBLE_SWATCHES.chunked(4).forEach { rowSwatches ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        rowSwatches.forEach { swatch ->
                                            val isPicked = currentArgb == swatch.argb
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .minimumInteractiveComponentSize()
                                                    .clickable {
                                                        onUpdateConfig(
                                                            config.withCustomSlot(activeSlot, swatch.argb)
                                                        )
                                                    }
                                                    .padding(vertical = 4.dp)
                                                    .testTag("palette_swatch_${swatch.name.replace(" ", "_").lowercase()}")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(swatch.argb))
                                                        .border(
                                                            width = if (isPicked) 2.5.dp else 1.dp,
                                                            color = if (isPicked) Color.White else Color.Black.copy(alpha = 0.55f),
                                                            shape = CircleShape
                                                        )
                                                ) {
                                                    if (isPicked) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = "${swatch.name} selected",
                                                            tint = Color(0xFF0A0F18),
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text(
                                                    text = swatch.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isPicked) Color.White else Color.White.copy(alpha = 0.7f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Reset Action
            OutlinedButton(
                onClick = {
                    onUpdateConfig(
                        RadarColorPaletteConfig.forPreset(RadarPalettePreset.CLASSIC_NWS)
                    )
                },
                shape = RoundedCornerShape(100.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("palette_reset_default_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reset to Standard NWS")
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun RadarPaletteLivePreviewCard(config: RadarColorPaletteConfig) {
    val radarColors = config.radarStopsArgb.map { Color(it) }
    val tornadoColor = Color(config.stormTornadoArgb)
    val severeColor = Color(config.stormSevereArgb)
    val inboundColor = Color(config.velocityInboundArgb)
    val outboundColor = Color(config.velocityOutboundArgb)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF07111F),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .testTag("palette_live_preview_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Subtle radar range ring background
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = h * 0.42f,
                    center = Offset(w * 0.5f, h * 0.52f),
                    style = Stroke(width = 1.2f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = h * 0.78f,
                    center = Offset(w * 0.5f, h * 0.52f),
                    style = Stroke(width = 1.0f)
                )

                // Simulated 4-tier precipitation echo cell on left/center
                val cellCenter = Offset(w * 0.27f, h * 0.54f)
                drawCircle(
                    color = radarColors[0].copy(alpha = 0.48f),
                    radius = h * 0.42f,
                    center = cellCenter
                )
                drawCircle(
                    color = radarColors[1].copy(alpha = 0.65f),
                    radius = h * 0.30f,
                    center = Offset(cellCenter.x + w * 0.02f, cellCenter.y - h * 0.02f)
                )
                drawCircle(
                    color = radarColors[2].copy(alpha = 0.80f),
                    radius = h * 0.19f,
                    center = Offset(cellCenter.x + w * 0.03f, cellCenter.y - h * 0.03f)
                )
                drawCircle(
                    color = radarColors[3].copy(alpha = 0.94f),
                    radius = h * 0.095f,
                    center = Offset(cellCenter.x + w * 0.035f, cellCenter.y - h * 0.035f)
                )

                // Sample Tornado Vector Cone & Track (upper path)
                val torStart = Offset(w * 0.31f, h * 0.48f)
                val torMid = Offset(w * 0.57f, h * 0.34f)
                val torEnd = Offset(w * 0.83f, h * 0.24f)
                val torCone = Path().apply {
                    moveTo(torStart.x, torStart.y)
                    lineTo(torEnd.x - 4f, torEnd.y - 16f)
                    lineTo(torEnd.x + 4f, torEnd.y + 18f)
                    close()
                }
                drawPath(path = torCone, color = tornadoColor.copy(alpha = 0.20f))
                drawPath(
                    path = torCone,
                    color = tornadoColor.copy(alpha = 0.68f),
                    style = Stroke(width = 1.8f)
                )
                if (config.highContrastOutlines) {
                    drawLine(
                        color = Color(0xFF040811).copy(alpha = 0.9f),
                        start = torStart,
                        end = torEnd,
                        strokeWidth = 6.5f,
                        cap = StrokeCap.Round
                    )
                }
                drawLine(
                    color = tornadoColor,
                    start = torStart,
                    end = torEnd,
                    strokeWidth = 3.2f,
                    cap = StrokeCap.Round
                )
                // Tornado core double ring
                drawCircle(
                    color = tornadoColor,
                    radius = 10f,
                    center = torStart,
                    style = Stroke(width = 2f)
                )
                drawCircle(color = Color.White, radius = 4.5f, center = torStart)
                // Diamond waypoint when distinct patterns enabled, else circle
                listOf(torMid, torEnd).forEach { pt ->
                    if (config.distinctSeverityPatterns) {
                        val diamond = Path().apply {
                            moveTo(pt.x, pt.y - 6.5f)
                            lineTo(pt.x + 6.5f, pt.y)
                            lineTo(pt.x, pt.y + 6.5f)
                            lineTo(pt.x - 6.5f, pt.y)
                            close()
                        }
                        drawPath(diamond, color = Color.White)
                        drawPath(diamond, color = tornadoColor, style = Stroke(width = 2.2f))
                    } else {
                        drawCircle(color = Color.White, radius = 5f, center = pt)
                        drawCircle(color = tornadoColor, radius = 3.2f, center = pt)
                    }
                }

                // Sample Severe Cell Vector Track (lower path)
                val sevStart = Offset(w * 0.36f, h * 0.74f)
                val sevMid = Offset(w * 0.61f, h * 0.68f)
                val sevEnd = Offset(w * 0.84f, h * 0.60f)
                val sevDash = if (config.distinctSeverityPatterns) {
                    PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                } else null
                if (config.highContrastOutlines) {
                    drawLine(
                        color = Color(0xFF040811).copy(alpha = 0.88f),
                        start = sevStart,
                        end = sevEnd,
                        strokeWidth = 5.6f,
                        cap = StrokeCap.Round
                    )
                }
                drawLine(
                    color = severeColor,
                    start = sevStart,
                    end = sevEnd,
                    strokeWidth = 2.8f,
                    cap = StrokeCap.Round,
                    pathEffect = sevDash
                )
                listOf(sevMid, sevEnd).forEach { pt ->
                    if (config.distinctSeverityPatterns) {
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(pt.x - 5f, pt.y - 5f),
                            size = Size(10f, 10f)
                        )
                        drawRect(
                            color = severeColor,
                            topLeft = Offset(pt.x - 5f, pt.y - 5f),
                            size = Size(10f, 10f),
                            style = Stroke(width = 2f)
                        )
                    } else {
                        drawCircle(color = Color.White, radius = 4.5f, center = pt)
                        drawCircle(color = severeColor, radius = 3f, center = pt)
                    }
                }
            }

            // Top-left active preset pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF060C16).copy(alpha = 0.88f),
                border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = "LIVE PREVIEW • ${config.statusBadge()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PixelWarmPeach,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Bottom-right Doppler Velocity Inbound <-> Outbound swatch indicator
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF060C16).copy(alpha = 0.88f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "Vel -kt",
                        style = MaterialTheme.typography.labelSmall,
                        color = inboundColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(inboundColor, Color(0xFF64748B), outboundColor)
                                )
                            )
                    )
                    Text(
                        text = "+kt",
                        style = MaterialTheme.typography.labelSmall,
                        color = outboundColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
