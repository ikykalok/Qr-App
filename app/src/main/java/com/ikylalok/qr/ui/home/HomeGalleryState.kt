package com.ikylalok.qr.ui.home

import com.ikylalok.qr.data.ArtworksCatalog
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class GalleryMode(val id: String, val label: String) {
    SPIRAL("spiral", "Spiral"),
    ORBIT("orbit", "Orbit"),
    HELIX("helix", "Helix"),
    TUNNEL("tunnel", "Tunnel"),
    WAVE("wave", "Wave"),
}

private const val TOTAL_CARDS = ArtworksCatalog.TOTAL_ARTWORKS
private const val ITEM_SIZE = 100f
private const val AUTO_ROTATE_DEG = 4.6f
private const val DEPTH_FOG = 0.55f
private const val PARALLAX_STRENGTH = 1f
private const val FLOAT_PCT = 100f
private const val SPIRAL_RADIUS_FACTOR = 0.74f
private const val SPIRAL_SCALE = 1.24f
private const val ORBIT_RADIUS_FACTOR = 1.42f
private const val ORBIT_SCALE = 0.78f
const val ORBIT_ZOOM_MIN = -1.25f
const val ORBIT_ZOOM_MAX = 0.85f
private const val ORBIT_ZOOM_DEFAULT = -0.55f
const val GENERIC_ZOOM_MIN = -0.55f
const val GENERIC_ZOOM_MAX = 0.45f
private val GOLDEN_ANGLE = (PI * (3.0 - sqrt(5.0))).toFloat()
private const val DEPTH_JITTER = 0.4f
private const val PARALLAX_ORIGIN_X = 90f
private const val PARALLAX_ORIGIN_Y = 60f
private const val PARALLAX_CAMERA = 18f
const val PARALLAX_TITLE = 6f

private class Rng(seed: Int) {
    private var s: UInt = seed.toUInt()
    fun next(): Float {
        s = s + 1831565813u
        var t = s
        t = (t xor (t shr 15)) * (t or 1u)
        t = t xor (t + ((t xor (t shr 7)) * (t or 61u)))
        val out = (t xor (t shr 14))
        return out.toDouble().div(4294967296.0).toFloat()
    }
}

private fun buildInterleavedSequence(): IntArray {
    val originals = IntArray(48) { it }
    val additionsCount = max(0, TOTAL_CARDS - 48)
    val additions = IntArray(additionsCount) { 48 + it }

    val rngA = Rng(7919)
    for (i in originals.lastIndex downTo 1) {
        val j = floor(rngA.next() * (i + 1)).toInt()
        val tmp = originals[i]
        originals[i] = originals[j]
        originals[j] = tmp
    }

    val rngB = Rng(4242)
    for (i in additions.lastIndex downTo 1) {
        val j = floor(rngB.next() * (i + 1)).toInt()
        val tmp = additions[i]
        additions[i] = additions[j]
        additions[j] = tmp
    }

    val seq = IntArray(TOTAL_CARDS)
    var si = 0
    var oi = 0
    var ai = 0
    while (oi < originals.size || ai < additions.size) {
        if (oi < originals.size) {
            seq[si++] = originals[oi++]
        }
        val batch = if (ai + 3 <= additions.size) {
            if (si % 7 == 0) 4 else 3
        } else {
            additions.size - ai
        }
        var k = 0
        while (k < batch && ai < additions.size) {
            seq[si++] = additions[ai++]
            k++
        }
    }
    return seq
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun wrapMod(valF: Float, mod: Float): Float {
    val r = valF % mod
    return if (r < 0f) r + mod else r
}

class ResponsiveConfig(
    val fov: Float,
    val cameraDistance: Float,
    val ringRadius: Float,
    val rowSpacing: Float,
    val cardSize: Float,
    val perRing: Int,
)

fun getResponsiveConfig(widthDp: Float): ResponsiveConfig {
    if (widthDp <= 600f) {
        return ResponsiveConfig(
            fov = 70f,
            cameraDistance = 7.5f,
            ringRadius = 4.5f,
            rowSpacing = 5.8f,
            cardSize = 1.15f,
            perRing = 10,
        )
    }
    if (widthDp < 900f) {
        return ResponsiveConfig(
            fov = 60f,
            cameraDistance = 11f,
            ringRadius = 6.5f,
            rowSpacing = 5f,
            cardSize = 1.48f,
            perRing = 12,
        )
    }
    return ResponsiveConfig(
        fov = 50f,
        cameraDistance = 13f,
        ringRadius = 7.8f,
        rowSpacing = 7f,
        cardSize = 1.68f,
        perRing = 12,
    )
}

class GalleryCard(
    val index: Int,
    val row: Int,
    val slot: Int,
    val globeY: Float,
    val globeRadius: Float,
    val globeAngle: Float,
    val spiralAngle: Float,
    val spiralBaseY: Float,
    val sourceIndex: Int,
    val depth: Float,
    val floatDuration: Float,
    val floatDelay: Float,
    val floatTilt: Float,
)

class HomeGalleryEngine(
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    viewportWidthDp: Float,
) {
    val totalCards = TOTAL_CARDS
    private val sequence = buildInterleavedSequence()

    var viewportW = viewportWidthPx
        private set
    var viewportH = viewportHeightPx
        private set
    var cfg = getResponsiveConfig(viewportWidthDp)
        private set
    var numRings = 0
        private set
    var perspective = 900f
        private set
    var unit = 100f
        private set
    var cardBasePx = 120f
        private set
    private var ringRadius = 4.5f
    private var spiralRadius = 3.33f
    private var orbitRadius = 6.39f
    private var totalHeight = 128f
    private var cards: Array<GalleryCard> = emptyArray()

    // Animation state
    var rotation = 0f
    var spinBoost = 1.4f
    var scroll = -10f
    var scrollTarget = 0f
    var orbitZoom = ORBIT_ZOOM_DEFAULT
    var orbitZoomTarget = ORBIT_ZOOM_DEFAULT
    var zoomOffset = 0f
    var zoomOffsetTarget = 0f
    var pointerX = 0f
    var pointerY = 0f
    var parallaxX = 0f
    var parallaxY = 0f
    var timeSec = 0f

    var targetModeIdx = 0
    val modeWeights = floatArrayOf(1f, 0f, 0f, 0f, 0f)

    // Preallocated zero-GC per-frame output buffers
    val projX = FloatArray(TOTAL_CARDS)
    val projY = FloatArray(TOTAL_CARDS)
    val worldZ = FloatArray(TOTAL_CARDS)
    val depthArr = FloatArray(TOTAL_CARDS)
    val projScale = FloatArray(TOTAL_CARDS)
    val alphaArr = FloatArray(TOTAL_CARDS)
    val fogArr = FloatArray(TOTAL_CARDS)
    val floatYArr = FloatArray(TOTAL_CARDS)
    val floatRotDegArr = FloatArray(TOTAL_CARDS)
    val backIndices = IntArray(TOTAL_CARDS)
    val frontIndices = IntArray(TOTAL_CARDS)
    var backCount = 0
        private set
    var frontCount = 0
        private set

    init {
        resize(viewportWidthPx, viewportHeightPx, viewportWidthDp, resetIntro = true)
    }

    fun resize(widthPx: Float, heightPx: Float, widthDp: Float, resetIntro: Boolean = false) {
        viewportW = max(1f, widthPx)
        viewportH = max(1f, heightPx)
        cfg = getResponsiveConfig(widthDp)
        val perRing = cfg.perRing
        numRings = (totalCards + perRing - 1) / perRing
        perspective = viewportH / 2f / tan((cfg.fov * PI / 360.0)).toFloat()
        unit = perspective / cfg.cameraDistance
        val cardSize = cfg.cardSize * (ITEM_SIZE / 100f).coerceIn(0.6f, 1.3f)
        cardBasePx = cardSize * unit
        ringRadius = cfg.ringRadius
        spiralRadius = ringRadius * SPIRAL_RADIUS_FACTOR
        orbitRadius = ringRadius * ORBIT_RADIUS_FACTOR
        totalHeight = (totalCards.toFloat() / perRing) * cfg.rowSpacing

        cards = Array(totalCards) { idx ->
            val r = idx / perRing
            val s = idx % perRing
            val crng = Rng(r * 131 + s * 977 + 5)
            val globeY = 1f - (2f * (idx + 0.5f)) / totalCards
            GalleryCard(
                index = idx,
                row = r,
                slot = s,
                globeY = globeY,
                globeRadius = sqrt(max(0f, 1f - globeY * globeY)),
                globeAngle = idx * GOLDEN_ANGLE,
                spiralAngle = (s.toFloat() / perRing) * (2f * PI.toFloat()),
                spiralBaseY = (idx.toFloat() / totalCards - 0.5f) * totalHeight,
                sourceIndex = sequence[idx],
                depth = (crng.next() * 2f - 1f) * DEPTH_JITTER * cardSize * (FLOAT_PCT / 100f),
                floatDuration = 6f + crng.next() * 4f,
                floatDelay = crng.next() * 10f,
                floatTilt = (if (crng.next() < 0.5f) -1f else 1f) * (0.6f + crng.next() * 0.9f),
            )
        }
        if (resetIntro) {
            rotation = (PI / perRing).toFloat()
            scroll = -10f
            scrollTarget = 0f
            spinBoost = 1.4f
        }
    }

    fun sourceIndexAt(cardIdx: Int): Int = cards[cardIdx].sourceIndex

    fun initialPrioritySourceIndices(limit: Int = 36): List<Int> {
        // Prioritize cards closest to center in initial Spiral state
        return cards
            .sortedBy { abs(it.spiralBaseY) }
            .take(limit)
            .map { it.sourceIndex }
    }

    fun step(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, 0.05f)
        timeSec += dt
        val baseRotSpeed = (AUTO_ROTATE_DEG * PI / 180.0).toFloat()

        val scrollEase = 1f - exp(-10f * dt)
        val dScroll = (scrollTarget - scroll) * scrollEase
        val parallaxEase = 1f - exp(-4f * dt)

        parallaxX += (pointerX * PARALLAX_STRENGTH - parallaxX) * parallaxEase
        parallaxY += (pointerY * PARALLAX_STRENGTH - parallaxY) * parallaxEase

        rotation += (baseRotSpeed + spinBoost) * dt
        scroll += dScroll
        orbitZoom += (orbitZoomTarget - orbitZoom) * (1f - exp(-5f * dt))
        zoomOffset += (zoomOffsetTarget - zoomOffset) * (1f - exp(-5f * dt))
        spinBoost *= 0.92f.pow(dt * 60f)

        val blendRate = 1f - exp(-3.8f * dt)
        var weightSum = 0f
        for (i in 0 until 5) {
            val target = if (i == targetModeIdx) 1f else 0f
            modeWeights[i] += (target - modeWeights[i]) * blendRate
            if (abs(target - modeWeights[i]) < 0.0008f) modeWeights[i] = target
            weightSum += modeWeights[i]
        }
        if (weightSum > 0f) {
            for (i in 0 until 5) modeWeights[i] /= weightSum
        }

        val orbitWeight = modeWeights[1]
        val orbitFade = 1f - ((orbitZoom - ORBIT_ZOOM_DEFAULT) / (ORBIT_ZOOM_MAX * 0.6f - ORBIT_ZOOM_DEFAULT))
            .coerceIn(0f, 1f) * orbitWeight

        val originShiftX = -parallaxX * PARALLAX_ORIGIN_X
        val originShiftY = -parallaxY * PARALLAX_ORIGIN_Y
        val camShiftX = -parallaxX * PARALLAX_CAMERA
        val camShiftY = -parallaxY * PARALLAX_CAMERA
        val centerX = viewportW * 0.5f
        val centerY = viewportH * 0.5f

        backCount = 0
        frontCount = 0

        for (idx in 0 until totalCards) {
            val card = cards[idx]
            var bx = 0f
            var by = 0f
            var bz = 0f
            var bDepth = 0f
            var bReach = 0f
            var bScale = 0f
            var bExtraOp = 0f

            for (m in 0 until 5) {
                val w = modeWeights[m]
                if (w <= 0.0005f) continue
                computeSingleMode(m, card)
                bx += tmpX * w
                by += tmpY * w
                bz += tmpZ * w
                bDepth += tmpDepth * w
                bReach += tmpReach * w
                bScale += tmpScale * w
                bExtraOp += tmpExtraOp * w
            }
            bReach = max(1f, bReach)

            val distUnits = (perspective - bz) / unit
            val rawOpacity = ((distUnits - 1.2f) / 2.3f).coerceIn(0f, 1f) * bExtraOp
            if (rawOpacity <= 0.015f || distUnits <= 0.25f) {
                alphaArr[idx] = 0f
                continue
            }

            val perspFactor = perspective / (perspective - bz)
            val screenX = centerX + originShiftX + (bx + camShiftX - originShiftX) * perspFactor
            val screenY = centerY + originShiftY + (by + camShiftY - originShiftY) * perspFactor
            val finalScale = bScale * perspFactor
            val halfSize = cardBasePx * finalScale * 0.55f

            // Frustum visibility culling
            if (screenX + halfSize < 0f || screenX - halfSize > viewportW ||
                screenY + halfSize < 0f || screenY - halfSize > viewportH
            ) {
                alphaArr[idx] = 0f
                continue
            }

            val floatPhase = (2f * PI.toFloat()) * ((timeSec + card.floatDelay) / card.floatDuration)
            val sinFloat = sin(floatPhase)
            floatYArr[idx] = sinFloat * (cardBasePx * finalScale * 0.024f)
            floatRotDegArr[idx] = sinFloat * card.floatTilt

            projX[idx] = screenX
            projY[idx] = screenY
            worldZ[idx] = bz
            depthArr[idx] = bDepth
            projScale[idx] = finalScale
            alphaArr[idx] = rawOpacity

            val norm = ((1f - bDepth / bReach) * 0.5f).coerceIn(0f, 1f)
            fogArr[idx] = DEPTH_FOG * orbitFade * norm.pow(1.5f)

            if (bDepth >= 0f) {
                frontIndices[frontCount++] = idx
            } else {
                backIndices[backCount++] = idx
            }
        }

        // Insertion sort by Z ascending (painter's order: farthest to nearest)
        sortIndicesByZ(backIndices, backCount)
        sortIndicesByZ(frontIndices, frontCount)
    }

    private fun sortIndicesByZ(indices: IntArray, count: Int) {
        for (i in 1 until count) {
            val key = indices[i]
            val keyZ = worldZ[key]
            var j = i - 1
            while (j >= 0 && worldZ[indices[j]] > keyZ) {
                indices[j + 1] = indices[j]
                j--
            }
            indices[j + 1] = key
        }
    }

    private var tmpX = 0f
    private var tmpY = 0f
    private var tmpZ = 0f
    private var tmpDepth = 0f
    private var tmpReach = 1f
    private var tmpScale = 1f
    private var tmpExtraOp = 1f

    private fun computeSingleMode(modeIdx: Int, card: GalleryCard) {
        val perRing = cfg.perRing
        when (modeIdx) {
            0 -> {
                // SPIRAL
                val sAngle = card.spiralAngle + rotation
                val sRad = (spiralRadius + card.depth) * unit
                val rawY = card.spiralBaseY + scroll
                val halfH = totalHeight * 0.5f
                val wrappedY = wrapMod(rawY + halfH, totalHeight) - halfH
                val x = sin(sAngle) * sRad
                val y = wrappedY * unit
                val depth = cos(sAngle) * sRad
                val z = depth + zoomOffset * perspective
                val yAbs = abs(y)
                val fadeStart = viewportH * 0.54f
                val fadeEnd = viewportH * 0.78f
                val extraOp = when {
                    yAbs >= fadeEnd -> 0f
                    yAbs <= fadeStart -> 1f
                    else -> 1f - (yAbs - fadeStart) / (fadeEnd - fadeStart)
                }
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = sRad
                tmpScale = SPIRAL_SCALE; tmpExtraOp = extraOp
            }
            1 -> {
                // ORBIT
                val gAngle = card.globeAngle + rotation
                val gRad = (orbitRadius + card.depth) * unit
                val x = sin(gAngle) * card.globeRadius * gRad
                val y = -card.globeY * gRad
                val depth = cos(gAngle) * card.globeRadius * gRad
                val z = depth + orbitZoom * perspective
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = gRad
                tmpScale = ORBIT_SCALE; tmpExtraOp = 1f
            }
            2 -> {
                // HELIX
                val strand = card.index % 2
                val step = card.index / 2
                val totalSteps = (totalCards + 1) / 2
                val helixHeight = totalSteps * cfg.rowSpacing * 0.28f
                val baseY = (step.toFloat() / totalSteps - 0.5f) * helixHeight
                val halfH = helixHeight * 0.5f
                val wrappedY = wrapMod(baseY + scroll * 1.15f + halfH, helixHeight) - halfH
                val angle = step * 0.44f + strand * PI.toFloat() + rotation * 1.1f
                val hRad = (ringRadius * 0.8f + card.depth * 0.6f) * unit
                val x = sin(angle) * hRad
                val y = wrappedY * unit
                val depth = cos(angle) * hRad
                val z = depth + zoomOffset * perspective
                val yAbs = abs(y)
                val fadeStart = viewportH * 0.54f
                val fadeEnd = viewportH * 0.78f
                val extraOp = when {
                    yAbs >= fadeEnd -> 0f
                    yAbs <= fadeStart -> 1f
                    else -> 1f - (yAbs - fadeStart) / (fadeEnd - fadeStart)
                }
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = hRad
                tmpScale = 1.08f; tmpExtraOp = extraOp
            }
            3 -> {
                // TUNNEL
                val zProgress = wrapMod(card.row.toFloat() / numRings + scroll * 0.014f, 1f)
                val zWorld = (-7.6f + zProgress * 8.2f) * perspective
                val tAngle = (card.slot.toFloat() / perRing) * (2f * PI.toFloat()) + card.row * 0.28f + rotation * 0.7f
                val radialJitter = if (card.slot % 2 == 0) 0.32f else -0.22f
                val tRad = (ringRadius * 1.02f + radialJitter + card.depth * 0.5f) * unit
                val x = sin(tAngle) * tRad
                val y = cos(tAngle) * tRad * 0.78f
                val z = zWorld + zoomOffset * perspective * 0.65f
                val depth = z + 0.12f * perspective
                val zInPersp = z / perspective
                val extraOp = if (zInPersp < -2.45f) {
                    0f
                } else {
                    smoothstep(-2.45f, -1.65f, zInPersp) * (1f - smoothstep(0.84f, 1f, zProgress))
                }
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = tRad
                tmpScale = 1.04f; tmpExtraOp = extraOp
            }
            else -> {
                // WAVE
                val rows = 4
                val cols = (totalCards + rows - 1) / rows
                val row = card.index % rows
                val col = card.index / rows
                val u = wrapMod(col.toFloat() / cols + scroll * 0.008f + rotation * 0.015f, 1f)
                val spreadX = ringRadius * 11.2f * unit
                val x = (u - 0.5f) * spreadX
                val phase = (u - 0.5f) * PI.toFloat() * 9.5f + row * 1.1f + rotation * 0.65f
                val y = ((row - 1.5f) * cfg.rowSpacing * 0.44f + sin(phase) * cfg.rowSpacing * 0.34f) * unit
                val reach = ringRadius * 0.72f * unit
                val depth = cos(phase) * (ringRadius * 0.68f + card.depth * 0.45f) * unit
                val z = depth + zoomOffset * perspective
                val xAbs = abs(x)
                val xFadeStart = viewportW * 0.48f
                val xFadeEnd = viewportW * 0.7f
                val edgeWrap = min(u, 1f - u)
                val screenFade = when {
                    xAbs >= xFadeEnd -> 0f
                    xAbs <= xFadeStart -> 1f
                    else -> 1f - (xAbs - xFadeStart) / (xFadeEnd - xFadeStart)
                }
                val extraOp = screenFade * (edgeWrap / 0.03f).coerceIn(0f, 1f)
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = reach
                tmpScale = 1.0f; tmpExtraOp = extraOp
            }
        }
    }

    fun hitTestSourceIndex(tapX: Float, tapY: Float): Int? {
        // Check front layer nearest-to-farthest first, then back layer
        for (i in (frontCount - 1) downTo 0) {
            val idx = frontIndices[i]
            val half = cardBasePx * projScale[idx] * 0.5f
            val cy = projY[idx] + floatYArr[idx]
            if (abs(tapX - projX[idx]) <= half && abs(tapY - cy) <= half) {
                return cards[idx].sourceIndex
            }
        }
        for (i in (backCount - 1) downTo 0) {
            val idx = backIndices[i]
            val half = cardBasePx * projScale[idx] * 0.5f
            val cy = projY[idx] + floatYArr[idx]
            if (abs(tapX - projX[idx]) <= half && abs(tapY - cy) <= half) {
                return cards[idx].sourceIndex
            }
        }
        return null
    }

    fun mostCenteredSourceIndex(): Int {
        var bestSource = cards[0].sourceIndex
        var bestScore = Float.MAX_VALUE
        val cx = viewportW * 0.5f
        val cy = viewportH * 0.5f
        for (i in 0 until frontCount) {
            val idx = frontIndices[i]
            val score = hypot(projX[idx] - cx, projY[idx] - cy) - depthArr[idx] * 0.25f
            if (score < bestScore) {
                bestScore = score
                bestSource = cards[idx].sourceIndex
            }
        }
        if (frontCount == 0) {
            for (i in 0 until backCount) {
                val idx = backIndices[i]
                val score = hypot(projX[idx] - cx, projY[idx] - cy)
                if (score < bestScore) {
                    bestScore = score
                    bestSource = cards[idx].sourceIndex
                }
            }
        }
        return bestSource
    }
}
