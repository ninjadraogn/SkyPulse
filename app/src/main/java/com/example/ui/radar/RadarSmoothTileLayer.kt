package com.example.ui.radar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.RadarTileColorRemapper
import com.example.data.weather.RadarTileRemapMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Double-buffered smooth radar tile renderer that prevents disappearing/blinking between frames
 * and optionally remaps reflectivity/velocity pixels into the user's colorblind-friendly palette
 * off the main thread before crossfading.
 */
@Composable
fun SmoothRadarTile(
    tileUrl: String?,
    imageLoader: ImageLoader,
    opacity: Float,
    modifier: Modifier = Modifier,
    paletteConfig: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    remapMode: RadarTileRemapMode = RadarTileRemapMode.REFLECTIVITY,
    crossfadeDurationMs: Int = 220,
    onLoadError: ((String?) -> Unit)? = null
) {
    val context = LocalContext.current
    var baseBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var incomingBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val incomingAlpha = remember { Animatable(0f) }
    val paletteSig = remember(paletteConfig) { paletteConfig.paletteSignature() }

    LaunchedEffect(tileUrl, paletteSig, remapMode) {
        if (tileUrl == null) {
            baseBitmap = null
            incomingBitmap = null
            incomingAlpha.snapTo(0f)
            return@LaunchedEffect
        }

        val request = ImageRequest.Builder(context)
            .data(tileUrl)
            .memoryCacheKey(tileUrl)
            .diskCacheKey(tileUrl)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .allowHardware(false)
            .build()

        val result = try {
            imageLoader.execute(request)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            onLoadError?.invoke(e.message)
            return@LaunchedEffect
        }

        when (result) {
            is SuccessResult -> {
                val decoded = withContext(Dispatchers.Default) {
                    runCatching {
                        val rawBitmap = result.drawable.toBitmap(config = Bitmap.Config.ARGB_8888)
                        val finalBitmap = if (paletteConfig.requiresTileRemapping && remapMode != RadarTileRemapMode.NONE) {
                            val w = rawBitmap.width
                            val h = rawBitmap.height
                            val remapped = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            val pixels = IntArray(w * h)
                            rawBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                            RadarTileColorRemapper.remapArgbBuffer(pixels, remapMode, paletteConfig)
                            remapped.setPixels(pixels, 0, w, 0, 0, w, h)
                            remapped
                        } else {
                            rawBitmap
                        }
                        finalBitmap.asImageBitmap()
                    }.getOrNull()
                } ?: return@LaunchedEffect

                if (baseBitmap == null) {
                    // First frame for this tile: fade in cleanly from 0 -> 1
                    incomingBitmap = decoded
                    incomingAlpha.snapTo(0f)
                    incomingAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = crossfadeDurationMs, easing = FastOutSlowInEasing)
                    )
                    baseBitmap = decoded
                    incomingBitmap = null
                    incomingAlpha.snapTo(0f)
                } else {
                    // If a previous crossfade was mostly finished when interrupted, promote it first to avoid any jump
                    val prevIncoming = incomingBitmap
                    if (prevIncoming != null && incomingAlpha.value >= 0.45f) {
                        baseBitmap = prevIncoming
                    }
                    // Keep old frame visible underneath while incoming frame crossfades smoothly on top
                    incomingBitmap = decoded
                    incomingAlpha.snapTo(0f)
                    incomingAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = crossfadeDurationMs, easing = FastOutSlowInEasing)
                    )
                    baseBitmap = decoded
                    incomingBitmap = null
                    incomingAlpha.snapTo(0f)
                }
            }
            is ErrorResult -> {
                // Keep existing baseBitmap visible so a transient tile miss never flashes blank
                onLoadError?.invoke(result.throwable.message)
            }
        }
    }

    Box(modifier = modifier.alpha(opacity)) {
        val settled = baseBitmap
        if (settled != null) {
            Image(
                bitmap = settled,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }
        val incoming = incomingBitmap
        if (incoming != null) {
            Image(
                bitmap = incoming,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(incomingAlpha.value)
            )
        }
    }
}

/**
 * Background viewport tile prefetcher that warms Coil's RAM and disk caches for every radar frame
 * in the visible 3x3 / 5x5 grid so timeline animation glides smoothly at 60fps without popping.
 */
@Composable
fun PrefetchRadarViewportTiles(
    frameUrlBuilders: List<(Int, Int, Int) -> String>,
    extraLayerUrlBuilders: List<(Int, Int, Int) -> String?>,
    zoomLevel: Int,
    baseTileX: Int,
    baseTileY: Int,
    imageLoader: ImageLoader
) {
    val context = LocalContext.current

    LaunchedEffect(frameUrlBuilders, extraLayerUrlBuilders, zoomLevel, baseTileX, baseTileY) {
        val maxTiles = 1 shl zoomLevel
        val coords = buildList {
            // Prioritize center 3x3 tiles first, then outer ring of 5x5
            for (radius in listOf(0, 1, 2)) {
                for (dy in -radius..radius) {
                    for (dx in -radius..radius) {
                        if (kotlin.math.max(kotlin.math.abs(dx), kotlin.math.abs(dy)) != radius) continue
                        val tx = ((baseTileX + dx) % maxTiles + maxTiles) % maxTiles
                        val ty = baseTileY + dy
                        if (ty in 0 until maxTiles) {
                            add(tx to ty)
                        }
                    }
                }
            }
        }

        // Enqueue single-station multi-radar tiles first
        extraLayerUrlBuilders.forEach { builder ->
            coords.forEach { (tx, ty) ->
                val url = builder(zoomLevel, tx, ty) ?: return@forEach
                imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(url)
                        .memoryCacheKey(url)
                        .diskCacheKey(url)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .allowHardware(false)
                        .build()
                )
            }
        }

        // Enqueue timeline frames (newest first so immediate playback hits warm cache)
        frameUrlBuilders.asReversed().forEach { builder ->
            coords.forEach { (tx, ty) ->
                val url = builder(zoomLevel, tx, ty)
                imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(url)
                        .memoryCacheKey(url)
                        .diskCacheKey(url)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .allowHardware(false)
                        .build()
                )
            }
        }
    }
}
