package com.ikylalok.qr.ui.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ikylalok.qr.data.ArtworksCatalog
import com.ikylalok.qr.ui.bitmap.ArtworkBitmapCache
import com.ikylalok.qr.ui.components.Backdrop
import com.ikylalok.qr.ui.theme.GeneralSansFontFamily
import com.ikylalok.qr.ui.theme.QrColors
import com.ikylalok.qr.ui.theme.monoTextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    onOpenStudio: (artworkId: Int?) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    var mode by remember { mutableStateOf(GalleryMode.SPIRAL) }
    var activeIndex by remember { mutableStateOf<Int?>(null) }
    var browseOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var isLifecyclePaused by remember { mutableStateOf(false) }

    // Frame tick counter triggers Canvas invalidation cleanly at 60-120fps
    var frameTick by remember { mutableIntStateOf(0) }
    var thumbLoadTick by remember { mutableIntStateOf(0) }

    val introAlpha = remember { Animatable(0f) }
    val introScale = remember { Animatable(1.04f) }

    LaunchedEffect(Unit) {
        launch { introAlpha.animateTo(1f, tween(800)) }
        launch { introScale.animateTo(1f, tween(1100)) }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isLifecyclePaused = when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> true
                Lifecycle.Event.ON_RESUME -> false
                else -> isLifecyclePaused
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(QrColors.Lilac),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val widthDp = maxWidth.value
        val isWide = widthDp >= 810f

        val safeInsets = WindowInsets.safeDrawing
        val topInsetPx = safeInsets.getTop(density) + with(density) { 52.dp.toPx() }
        val bottomInsetPx = safeInsets.getBottom(density) + with(density) { if (isWide) 64.dp.toPx() else 96.dp.toPx() }

        val engine = remember {
            HomeGalleryEngine(widthPx, heightPx, widthDp)
        }

        LaunchedEffect(widthPx, heightPx, widthDp, topInsetPx, bottomInsetPx) {
            engine.resize(widthPx, heightPx, widthDp)
            engine.setSafePadding(topInsetPx, bottomInsetPx)
        }

        LaunchedEffect(mode) {
            engine.targetModeIdx = mode.ordinal
        }

        // Asynchronous priority + directional preloading of all 222 lightweight WebP thumbs
        LaunchedEffect(Unit) {
            val priority = engine.initialPrioritySourceIndices(40)
            val loadedSet = HashSet<Int>(ArtworksCatalog.TOTAL_ARTWORKS)
            for (srcIdx in priority) {
                val art = ArtworksCatalog.artworks[srcIdx]
                ArtworkBitmapCache.loadThumb(context, art)
                loadedSet.add(srcIdx)
                thumbLoadTick++
            }
            val visibleScratch = ArrayList<Int>(32)
            for (idx in ArtworksCatalog.artworks.indices) {
                if (idx !in loadedSet) {
                    // Interleave any visible/near-camera cards ahead of background fill
                    engine.collectNearCameraSourceIndices(visibleScratch, 24)
                    for (visIdx in visibleScratch) {
                        if (visIdx !in loadedSet) {
                            ArtworkBitmapCache.loadThumb(context, ArtworksCatalog.artworks[visIdx])
                            loadedSet.add(visIdx)
                            thumbLoadTick++
                        }
                    }
                    if (idx !in loadedSet) {
                        ArtworkBitmapCache.loadThumb(context, ArtworksCatalog.artworks[idx])
                        loadedSet.add(idx)
                        if (loadedSet.size % 6 == 0) thumbLoadTick++
                    }
                }
            }
            thumbLoadTick++
        }

        val shouldAnimate = !isLifecyclePaused && activeIndex == null && !browseOpen && !aboutOpen

        // Keep upcoming visible cards warm during fast flings/mode switches
        LaunchedEffect(mode, shouldAnimate) {
            val visibleScratch = ArrayList<Int>(28)
            while (isActive && shouldAnimate) {
                if (abs(engine.scrollVelocity) > 2f || abs(engine.rotVelocity) > 0.5f) {
                    engine.collectNearCameraSourceIndices(visibleScratch, 24)
                    var loadedAny = false
                    for (srcIdx in visibleScratch) {
                        val art = ArtworksCatalog.artworks[srcIdx]
                        if (ArtworkBitmapCache.getThumbImmediate(art.id) == null) {
                            ArtworkBitmapCache.loadThumb(context, art)
                            loadedAny = true
                        }
                    }
                    if (loadedAny) thumbLoadTick++
                }
                delay(120)
            }
        }

        // Optional accelerometer parallax (gracefully no-op if unavailable)
        DisposableEffect(context) {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (sm == null || sensor == null) {
                onDispose {}
            } else {
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val gx = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                        val gy = ((event.values[1] - 4.5f) / 9.81f).coerceIn(-1f, 1f)
                        engine.pointerX = -gx * 0.45f
                        engine.pointerY = gy * 0.45f
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
                onDispose { sm.unregisterListener(listener) }
            }
        }

        LaunchedEffect(shouldAnimate) {
            if (!shouldAnimate) return@LaunchedEffect
            var lastNanos = 0L
            while (isActive) {
                withFrameNanos { nanos ->
                    if (lastNanos == 0L) {
                        lastNanos = nanos
                    }
                    val dt = (nanos - lastNanos) / 1_000_000_000f
                    lastNanos = nanos
                    engine.step(dt)
                    frameTick++
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (activeIndex != null || browseOpen || aboutOpen) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.One -> { mode = GalleryMode.SPIRAL; true }
                        Key.Two -> { mode = GalleryMode.ORBIT; true }
                        Key.Three -> { mode = GalleryMode.HELIX; true }
                        Key.Four -> { mode = GalleryMode.TUNNEL; true }
                        Key.Five -> { mode = GalleryMode.WAVE; true }
                        Key.DirectionUp -> {
                            if (mode == GalleryMode.ORBIT) {
                                engine.pitchVelocity = (engine.pitchVelocity + 2.2f).coerceIn(-10f, 10f)
                            } else {
                                engine.scrollTarget += 2.4f
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            if (mode == GalleryMode.ORBIT) {
                                engine.pitchVelocity = (engine.pitchVelocity - 2.2f).coerceIn(-10f, 10f)
                            } else {
                                engine.scrollTarget -= 2.4f
                            }
                            true
                        }
                        Key.DirectionLeft -> {
                            engine.rotation -= 0.28f
                            engine.rotVelocity = (engine.rotVelocity - 1.6f).coerceIn(-8f, 8f)
                            true
                        }
                        Key.DirectionRight -> {
                            engine.rotation += 0.28f
                            engine.rotVelocity = (engine.rotVelocity + 1.6f).coerceIn(-8f, 8f)
                            true
                        }
                        Key.Enter, Key.Spacebar -> {
                            activeIndex = engine.mostCenteredSourceIndex()
                            true
                        }
                        else -> false
                    }
                }
                .pointerInput(density.density) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        engine.onDragStart()
                        val tracker = VelocityTracker()
                        tracker.addPosition(firstDown.uptimeMillis, firstDown.position)

                        var totalDrag = 0f
                        var isTap = true
                        var didPinch = false
                        val touchSlop = viewConfiguration.touchSlop

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            val zoomChange = event.calculateZoom()
                            val pan = event.calculatePan()

                            if (pressed.size >= 2) {
                                if (abs(zoomChange - 1f) > 0.002f) {
                                    isTap = false
                                    didPinch = true
                                    engine.onPinchZoom(zoomChange)
                                }
                            } else if (!didPinch && pan != Offset.Zero) {
                                totalDrag += pan.getDistance()
                                if (totalDrag > touchSlop) isTap = false

                                val primary = pressed.first()
                                tracker.addPosition(primary.uptimeMillis, primary.position)
                                engine.onDragDelta(pan.x, pan.y, density.density)
                            }

                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }

                        if (isTap) {
                            engine.onDragEndWithoutFling()
                            val hitIdx = engine.hitTestSourceIndex(firstDown.position.x, firstDown.position.y)
                            if (hitIdx != null) {
                                activeIndex = hitIdx
                            }
                        } else if (!didPinch) {
                            val velocity = tracker.calculateVelocity()
                            engine.onFling(velocity.x, velocity.y, density.density)
                        } else {
                            engine.onDragEndWithoutFling()
                        }
                    }
                },
        ) {
            Backdrop()

            // LAYER 1 (z < 0): Distant QR cards behind hero typography
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = introAlpha.value
                        scaleX = introScale.value
                        scaleY = introScale.value
                    },
            ) {
                val _tick = frameTick + thumbLoadTick
                drawGalleryLayer(engine, isFront = false)
            }

            // LAYER 2 (z = 0): Hero typography between back and front layers
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isWide) 24.dp else 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                val _tick = frameTick
                val safeShiftY = (engine.topInsetPx - engine.bottomInsetPx) * 0.35f
                val titleOffsetX = (engine.parallaxX * PARALLAX_TITLE)
                val titleOffsetY = (engine.parallaxY * PARALLAX_TITLE) + safeShiftY
                val displaySize = when {
                    widthDp >= 900f -> 68.sp
                    widthDp >= 600f -> 54.sp
                    else -> 40.sp
                }
                Text(
                    text = "Turn your QR code into art.",
                    fontFamily = GeneralSansFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = displaySize,
                    lineHeight = displaySize,
                    letterSpacing = (-0.04).em,
                    color = QrColors.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .graphicsLayer {
                            translationX = titleOffsetX
                            translationY = titleOffsetY
                        },
                )
            }

            // LAYER 3 (z >= 0): Foreground QR cards gliding in front of hero typography
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = introAlpha.value
                        scaleX = introScale.value
                        scaleY = introScale.value
                    },
            ) {
                val _tick = frameTick + thumbLoadTick
                drawGalleryLayer(engine, isFront = true)
            }

            // Top & Bottom Chrome with edge-to-edge safe insets
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = if (isWide) 24.dp else 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top Navigation Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "QR",
                        style = monoTextStyle(size = 13.sp, weight = FontWeight.SemiBold, color = QrColors.Ink),
                    )

                    if (isWide) {
                        ModeSwitcherPill(mode = mode, onSelect = { mode = it }, compact = false)
                    }

                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(QrColors.Ink)
                            .clickable { onOpenStudio(null) }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Make your own",
                            style = monoTextStyle(size = 12.sp, weight = FontWeight.SemiBold, color = QrColors.Bone),
                        )
                    }
                }

                // Bottom Bar
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!isWide) {
                        ModeSwitcherPill(mode = mode, onSelect = { mode = it }, compact = true)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(QrColors.Panel.copy(alpha = 0.78f))
                                .border(1.dp, QrColors.Ink.copy(alpha = 0.08f), CircleShape)
                                .clickable { browseOpen = true }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "ALL ${ArtworksCatalog.TOTAL_ARTWORKS}",
                                style = monoTextStyle(size = 12.sp, weight = FontWeight.Medium, color = QrColors.Ink),
                            )
                        }

                        if (isWide) {
                            Text(
                                text = "DRAG OR USE ARROW KEYS TO EXPLORE QR CODES",
                                style = monoTextStyle(size = 11.sp, weight = FontWeight.Medium, color = QrColors.Ink),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { aboutOpen = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "ABOUT",
                                style = monoTextStyle(size = 12.sp, weight = FontWeight.Medium, color = QrColors.Ink),
                            )
                        }
                    }
                }
            }
        }

        // Modals
        AnimatedVisibility(
            visible = browseOpen,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            BrowseAllSheet(
                onDismiss = { browseOpen = false },
                onSelectArtwork = { idx -> activeIndex = idx },
                onEditArtwork = { artworkId ->
                    browseOpen = false
                    onOpenStudio(artworkId)
                },
            )
        }

        if (activeIndex != null) {
            LightboxOverlay(
                activeIndex = activeIndex!!,
                onChangeIndex = { activeIndex = it },
                onClose = { activeIndex = null },
                onEdit = { artworkId ->
                    activeIndex = null
                    browseOpen = false
                    onOpenStudio(artworkId)
                },
            )
        }

        if (aboutOpen) {
            AboutDialog(onDismiss = { aboutOpen = false })
        }
    }
}

@Composable
private fun ModeSwitcherPill(
    mode: GalleryMode,
    onSelect: (GalleryMode) -> Unit,
    compact: Boolean,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(QrColors.Panel.copy(alpha = 0.78f))
            .border(1.dp, QrColors.Ink.copy(alpha = 0.08f), CircleShape)
            .padding(if (compact) 3.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GalleryMode.entries.forEach { item ->
            val selected = mode == item
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) QrColors.Ink else Color.Transparent)
                    .clickable { onSelect(item) }
                    .padding(
                        PaddingValues(
                            horizontal = if (compact) 10.dp else 12.dp,
                            vertical = if (compact) 6.dp else 7.dp,
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.label.uppercase(),
                    style = monoTextStyle(
                        size = if (compact) 11.sp else 12.sp,
                        weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) QrColors.Bone else QrColors.Muted,
                    ),
                )
            }
        }
    }
}

private fun DrawScope.drawGalleryLayer(engine: HomeGalleryEngine, isFront: Boolean) {
    val indices = if (isFront) engine.frontIndices else engine.backIndices
    val count = if (isFront) engine.frontCount else engine.backCount
    val baseSize = engine.cardBasePx

    for (i in 0 until count) {
        val idx = indices[i]
        val alpha = engine.alphaArr[idx]
        if (alpha <= 0.015f) continue

        val sizePx = baseSize * engine.projScale[idx]
        if (sizePx < 2f) continue

        val cx = engine.projX[idx]
        val cy = engine.projY[idx] + engine.floatYArr[idx]
        val half = sizePx * 0.5f
        val left = cx - half
        val top = cy - half
        val corner = CornerRadius(sizePx * 0.075f, sizePx * 0.075f)

        val srcIdx = engine.sourceIndexAt(idx)
        val artwork = ArtworksCatalog.artworks[srcIdx]
        val bmp = ArtworkBitmapCache.getThumbImmediate(artwork.id)

        rotate(degrees = engine.floatRotDegArr[idx], pivot = Offset(cx, cy)) {
            // Subtle shadow
            drawRoundRect(
                color = QrColors.Ink.copy(alpha = 0.14f * alpha),
                topLeft = Offset(left, top + sizePx * 0.05f),
                size = Size(sizePx, sizePx),
                cornerRadius = corner,
            )

            // White card base
            drawRoundRect(
                color = QrColors.White.copy(alpha = alpha),
                topLeft = Offset(left, top),
                size = Size(sizePx, sizePx),
                cornerRadius = corner,
            )

            // Artwork thumbnail
            if (bmp != null) {
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(sizePx.roundToInt().coerceAtLeast(1), sizePx.roundToInt().coerceAtLeast(1)),
                    alpha = alpha,
                )
            }

            // Atmospheric lilac depth fog
            val fog = engine.fogArr[idx]
            if (fog > 0.01f) {
                drawRoundRect(
                    color = QrColors.Lilac.copy(alpha = (fog * alpha).coerceIn(0f, 1f)),
                    topLeft = Offset(left, top),
                    size = Size(sizePx, sizePx),
                    cornerRadius = corner,
                )
            }
        }
    }
}
