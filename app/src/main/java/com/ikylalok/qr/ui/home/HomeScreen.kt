package com.ikylalok.qr.ui.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FloatExponentialDecaySpec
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.Job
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
    val coroutineScope = rememberCoroutineScope()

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

        val engine = remember {
            HomeGalleryEngine(widthPx, heightPx, widthDp)
        }

        LaunchedEffect(widthPx, heightPx, widthDp) {
            engine.resize(widthPx, heightPx, widthDp)
        }

        LaunchedEffect(mode) {
            engine.targetModeIdx = mode.ordinal
        }

        // Asynchronous priority preloading of all 222 lightweight WebP thumbs
        LaunchedEffect(Unit) {
            val priority = engine.initialPrioritySourceIndices(36)
            val prioritySet = priority.toHashSet()
            for (srcIdx in priority) {
                val art = ArtworksCatalog.artworks[srcIdx]
                ArtworkBitmapCache.loadThumb(context, art)
                thumbLoadTick++
            }
            for (idx in ArtworksCatalog.artworks.indices) {
                if (idx !in prioritySet) {
                    ArtworkBitmapCache.loadThumb(context, ArtworksCatalog.artworks[idx])
                    if (idx % 6 == 0) thumbLoadTick++
                }
            }
            thumbLoadTick++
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

        val shouldAnimate = !isLifecyclePaused && activeIndex == null && !browseOpen && !aboutOpen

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

        var flingJob by remember { mutableStateOf<Job?>(null) }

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
                                engine.orbitZoomTarget = (engine.orbitZoomTarget - 0.14f).coerceIn(ORBIT_ZOOM_MIN, ORBIT_ZOOM_MAX)
                            } else {
                                engine.scrollTarget += 0.9f
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            if (mode == GalleryMode.ORBIT) {
                                engine.orbitZoomTarget = (engine.orbitZoomTarget + 0.14f).coerceIn(ORBIT_ZOOM_MIN, ORBIT_ZOOM_MAX)
                            } else {
                                engine.scrollTarget -= 0.9f
                            }
                            true
                        }
                        Key.DirectionLeft -> {
                            engine.rotation -= 0.25f
                            engine.spinBoost = (engine.spinBoost - 0.5f).coerceIn(-2.6f, 2.6f)
                            true
                        }
                        Key.DirectionRight -> {
                            engine.rotation += 0.25f
                            engine.spinBoost = (engine.spinBoost + 0.5f).coerceIn(-2.6f, 2.6f)
                            true
                        }
                        Key.Enter, Key.Spacebar -> {
                            activeIndex = engine.mostCenteredSourceIndex()
                            true
                        }
                        else -> false
                    }
                }
                .pointerInput(mode) {
                    val decaySpec = FloatExponentialDecaySpec(frictionMultiplier = 2.6f)
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        flingJob?.cancel()
                        val tracker = VelocityTracker()
                        tracker.addPosition(firstDown.uptimeMillis, firstDown.position)

                        var totalDrag = 0f
                        var isTap = true
                        val touchSlop = viewConfiguration.touchSlop

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            val zoomChange = event.calculateZoom()
                            val pan = event.calculatePan()

                            if (pressed.size >= 2 && abs(zoomChange - 1f) > 0.002f) {
                                isTap = false
                                val deltaZoom = (zoomChange - 1f) * 1.4f
                                if (engine.modeWeights[1] > 0.5f) {
                                    engine.orbitZoomTarget = (engine.orbitZoomTarget + deltaZoom)
                                        .coerceIn(ORBIT_ZOOM_MIN, ORBIT_ZOOM_MAX)
                                } else {
                                    engine.zoomOffsetTarget = (engine.zoomOffsetTarget + deltaZoom * 0.65f)
                                        .coerceIn(GENERIC_ZOOM_MIN, GENERIC_ZOOM_MAX)
                                }
                            } else if (pan != Offset.Zero) {
                                totalDrag += pan.getDistance()
                                if (totalDrag > touchSlop) isTap = false

                                val primary = pressed.first()
                                tracker.addPosition(primary.uptimeMillis, primary.position)

                                val dy = -pan.y * 2.2f
                                val dx = -pan.x * 1.4f
                                if (engine.modeWeights[1] > 0.5f) {
                                    engine.rotation -= dx * 0.0025f
                                    engine.orbitZoomTarget = (engine.orbitZoomTarget + dy * 0.0011f)
                                        .coerceIn(ORBIT_ZOOM_MIN, ORBIT_ZOOM_MAX)
                                } else {
                                    engine.scrollTarget -= (dy + dx) * 0.0048f
                                }
                                engine.spinBoost = (engine.spinBoost + (dy + dx) * 0.0036f)
                                    .coerceIn(-2.4f, 2.4f)
                            }

                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }

                        if (isTap) {
                            val hitIdx = engine.hitTestSourceIndex(firstDown.position.x, firstDown.position.y)
                            if (hitIdx != null) {
                                activeIndex = hitIdx
                            }
                        } else {
                            val velocity = tracker.calculateVelocity()
                            val vx = velocity.x
                            val vy = velocity.y
                            if (abs(vy) > 80f || abs(vx) > 80f) {
                                flingJob = coroutineScope.launch {
                                    var prevTime = 0L
                                    val startVal = 0f
                                    var lastDispY = 0f
                                    var lastDispX = 0f
                                    val animY = Animatable(startVal)
                                    val animX = Animatable(startVal)
                                    launch {
                                        animY.animateDecay(vy, decaySpec) {
                                            val delta = value - lastDispY
                                            lastDispY = value
                                            val dy = -delta * 1.6f
                                            if (engine.modeWeights[1] > 0.5f) {
                                                engine.orbitZoomTarget = (engine.orbitZoomTarget + dy * 0.0008f)
                                                    .coerceIn(ORBIT_ZOOM_MIN, ORBIT_ZOOM_MAX)
                                            } else {
                                                engine.scrollTarget -= dy * 0.004f
                                            }
                                        }
                                    }
                                    launch {
                                        animX.animateDecay(vx, decaySpec) {
                                            val delta = value - lastDispX
                                            lastDispX = value
                                            val dx = -delta * 1.2f
                                            engine.spinBoost = (engine.spinBoost + dx * 0.0025f)
                                                .coerceIn(-2.4f, 2.4f)
                                        }
                                    }
                                    val _unused = prevTime
                                }
                            }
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
                val titleOffsetX = (engine.parallaxX * PARALLAX_TITLE)
                val titleOffsetY = (engine.parallaxY * PARALLAX_TITLE)
                val displaySize = when {
                    widthDp >= 900f -> 68.sp
                    widthDp >= 600f -> 54.sp
                    else -> 42.sp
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
