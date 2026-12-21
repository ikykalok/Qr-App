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
private const val AUTO_ROTATE_DEG = 4.6f
private const val DEPTH_FOG = 0.55f
private const val PARALLAX_STRENGTH = 1f
private val GOLDEN_ANGLE = (PI * (3.0 - sqrt(5.0))).toFloat()
private const val DEPTH_JITTER = 0.36f
private const val PARALLAX_ORIGIN_X = 64f
private const val PARALLAX_ORIGIN_Y = 48f
private const val PARALLAX_CAMERA = 14f
const val PARALLAX_TITLE = 6f

const val ORBIT_ZOOM_MIN = -0.95f
const val ORBIT_ZOOM_MAX = 0.78f
const val GENERIC_ZOOM_MIN = -0.55f
const val GENERIC_ZOOM_MAX = 0.45f

private const val MAX_SCROLL_VEL = 165f
private const val MAX_ROT_VEL = 14f
private const val MAX_PITCH_VEL = 11f

private class Rng(seed: Int) {
    private var s: UInt = seed.toUInt()
    fun next(): Float {
        s += 1831565813u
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
    val isPortrait: Boolean,
    val fov: Float,
    val perRing: Int,
    val cardSize: Float,
    val spiralRadius: Float,
    val spiralRowSpacing: Float,
    val spiralScale: Float,
    val orbitRadius: Float,
    val orbitScale: Float,
    val orbitDefaultZoom: Float,
    val helixRadius: Float,
    val helixRowSpacing: Float,
    val helixScale: Float,
    val tunnelRadiusX: Float,
    val tunnelRadiusY: Float,
    val tunnelScale: Float,
    val waveRows: Int,
    val waveSpreadX: Float,
    val waveRowSpacing: Float,
    val waveAmpY: Float,
    val waveDepth: Float,
    val waveScale: Float,
)

fun getResponsiveConfig(widthPx: Float, heightPx: Float, widthDp: Float): ResponsiveConfig {
    val isPortrait = widthPx < heightPx
    if (isPortrait && widthDp <= 600f) {
        val aspect = (heightPx / max(1f, widthPx)).coerceIn(1.35f, 2.4f)
        val tunnelAspectY = (aspect * 0.72f).coerceIn(1.25f, 1.62f)
        return ResponsiveConfig(
            isPortrait = true,
            fov = 62f,
            perRing = 9,
            cardSize = 1.08f,
            spiralRadius = 2.42f,
            spiralRowSpacing = 2.85f,
            spiralScale = 1.12f,
            orbitRadius = 2.75f,
            orbitScale = 0.72f,
            orbitDefaultZoom = -0.18f,
            helixRadius = 2.12f,
            helixRowSpacing = 1.48f,
            helixScale = 1.02f,
            tunnelRadiusX = 2.52f,
            tunnelRadiusY = 2.52f * tunnelAspectY,
            tunnelScale = 0.98f,
            waveRows = 6,
            waveSpreadX = 16.5f,
            waveRowSpacing = 1.62f,
            waveAmpY = 1.52f,
            waveDepth = 2.15f,
            waveScale = 0.94f,
        )
    }
    if (widthDp < 900f) {
        return ResponsiveConfig(
            isPortrait = isPortrait,
            fov = 58f,
            perRing = 11,
            cardSize = 1.32f,
            spiralRadius = 3.8f,
            spiralRowSpacing = 3.8f,
            spiralScale = 1.18f,
            orbitRadius = 4.6f,
            orbitScale = 0.76f,
            orbitDefaultZoom = -0.42f,
            helixRadius = 3.3f,
            helixRowSpacing = 1.55f,
            helixScale = 1.05f,
            tunnelRadiusX = 4.1f,
            tunnelRadiusY = if (isPortrait) 5.2f else 3.3f,
            tunnelScale = 1.0f,
            waveRows = if (isPortrait) 5 else 4,
            waveSpreadX = 32f,
            waveRowSpacing = 2.0f,
            waveAmpY = 1.7f,
            waveDepth = 3.2f,
            waveScale = 0.98f,
        )
    }
    return ResponsiveConfig(
        isPortrait = isPortrait,
        fov = 50f,
        perRing = 12,
        cardSize = 1.64f,
        spiralRadius = 5.6f,
        spiralRowSpacing = 6.6f,
        spiralScale = 1.24f,
        orbitRadius = 10.6f,
        orbitScale = 0.78f,
        orbitDefaultZoom = -0.55f,
        helixRadius = 6.1f,
        helixRowSpacing = 1.95f,
        helixScale = 1.08f,
        tunnelRadiusX = 7.8f,
        tunnelRadiusY = 6.1f,
        tunnelScale = 1.04f,
        waveRows = 4,
        waveSpreadX = 82f,
        waveRowSpacing = 3.05f,
        waveAmpY = 2.35f,
        waveDepth = 5.2f,
        waveScale = 1.0f,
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
    var topInsetPx = 0f
        private set
    var bottomInsetPx = 0f
        private set
    var cfg = getResponsiveConfig(viewportWidthPx, viewportHeightPx, viewportWidthDp)
        private set
    var numRings = 0
        private set
    var perspective = 900f
        private set
    var unit = 100f
        private set
    var cardBasePx = 120f
        private set
    private var totalHeight = 70f
    private var cards: Array<GalleryCard> = emptyArray()

    // Animation & inertial touch physics state
    var rotation = 0f
    var orbitPitch = 0f
    var scroll = -8f
    var scrollTarget = 0f
    var scrollVelocity = 0f
    var rotVelocity = 0f
    var pitchVelocity = 0f
    var isUserDragging = false

    var orbitZoom = cfg.orbitDefaultZoom
    var orbitZoomTarget = cfg.orbitDefaultZoom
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

    fun setSafePadding(topPx: Float, bottomPx: Float) {
        topInsetPx = topPx.coerceAtLeast(0f)
        bottomInsetPx = bottomPx.coerceAtLeast(0f)
    }

    fun resize(widthPx: Float, heightPx: Float, widthDp: Float, resetIntro: Boolean = false) {
        viewportW = max(1f, widthPx)
        viewportH = max(1f, heightPx)
        val prevDefaultZoom = cfg.orbitDefaultZoom
        cfg = getResponsiveConfig(viewportW, viewportH, widthDp)
        val perRing = cfg.perRing
        numRings = (totalCards + perRing - 1) / perRing

        val refSpan = if (cfg.isPortrait) max(viewportW, viewportH * 0.72f) else viewportH
        perspective = refSpan / (2f * tan((cfg.fov * PI / 360.0)).toFloat())
        unit = if (cfg.isPortrait) {
            min(viewportW * 0.145f, viewportH * 0.085f)
        } else {
            perspective / 11.5f
        }

        cardBasePx = cfg.cardSize * unit
        totalHeight = (totalCards.toFloat() / perRing) * cfg.spiralRowSpacing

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
                depth = (crng.next() * 2f - 1f) * DEPTH_JITTER * cfg.cardSize,
                floatDuration = 6f + crng.next() * 4f,
                floatDelay = crng.next() * 10f,
                floatTilt = (if (crng.next() < 0.5f) -1f else 1f) * (0.6f + crng.next() * 0.9f),
            )
        }
        if (resetIntro) {
            rotation = (PI / perRing).toFloat()
            scroll = -7f
            scrollTarget = 0f
            rotVelocity = 1.6f
            orbitZoom = cfg.orbitDefaultZoom
            orbitZoomTarget = cfg.orbitDefaultZoom
        } else if (abs(orbitZoomTarget - prevDefaultZoom) < 0.05f) {
            orbitZoomTarget = cfg.orbitDefaultZoom
        }
    }

    fun onDragStart() {
        isUserDragging = true
        scrollVelocity = 0f
        rotVelocity = 0f
        pitchVelocity = 0f
        scrollTarget = scroll
    }

    fun onDragDelta(panXPx: Float, panYPx: Float, density: Float) {
        val d = density.coerceAtLeast(1f)
        val dpX = panXPx / d
        val dpY = panYPx / d
        val isOrbit = modeWeights[1] > 0.5f
        val isWave = modeWeights[4] > 0.5f

        if (isOrbit) {
            // 360° omnidirectional sphere grab
            rotation += dpX * 0.0085f
            orbitPitch -= dpY * 0.0085f
        } else if (isWave) {
            scrollTarget += (dpX * 0.088f + dpY * 0.078f)
            rotation += dpX * 0.0045f
        } else {
            scrollTarget += dpY * 0.095f
            rotation += dpX * 0.0075f
        }
    }

    fun onFling(vxPxPerSec: Float, vyPxPerSec: Float, density: Float) {
        isUserDragging = false
        val d = density.coerceAtLeast(1f)
        val vxDp = vxPxPerSec / d
        val vyDp = vyPxPerSec / d
        val isOrbit = modeWeights[1] > 0.5f
        val isWave = modeWeights[4] > 0.5f

        fun boosted(vDp: Float, gain: Float): Float {
            val av = abs(vDp)
            if (av < 45f) return 0f
            val boost = 1f + (av / 1350f).coerceAtMost(1.85f)
            return vDp * gain * boost
        }

        if (isOrbit) {
            val rotImp = boosted(vxDp, 0.0068f)
            val pitchImp = boosted(-vyDp, 0.0068f)
            rotVelocity = (rotVelocity * 0.4f + rotImp).coerceIn(-MAX_ROT_VEL, MAX_ROT_VEL)
            pitchVelocity = (pitchVelocity * 0.4f + pitchImp).coerceIn(-MAX_PITCH_VEL, MAX_PITCH_VEL)
        } else if (isWave) {
            val scrollImp = boosted(vxDp * 0.85f + vyDp * 0.78f, 0.082f)
            val rotImp = boosted(vxDp, 0.0038f)
            scrollVelocity = (scrollVelocity * 0.45f + scrollImp).coerceIn(-MAX_SCROLL_VEL, MAX_SCROLL_VEL)
            rotVelocity = (rotVelocity * 0.4f + rotImp).coerceIn(-MAX_ROT_VEL, MAX_ROT_VEL)
        } else {
            val scrollImp = boosted(vyDp, 0.086f)
            val rotImp = boosted(vxDp, 0.0062f)
            scrollVelocity = (scrollVelocity * 0.45f + scrollImp).coerceIn(-MAX_SCROLL_VEL, MAX_SCROLL_VEL)
            rotVelocity = (rotVelocity * 0.4f + rotImp).coerceIn(-MAX_ROT_VEL, MAX_ROT_VEL)
        }
    }

    fun onDragEndWithoutFling() {
        isUserDragging = false
    }

    fun onPinchZoom(zoomFactor: Float) {
        if (abs(zoomFactor - 1f) <= 0.001f) return
        val deltaZoom = (zoomFactor - 1f) * 1.35f
        if (modeWeights[1] > 0.5f) {
            orbitZoomTarget = (orbitZoomTarget + deltaZoom).coerceIn(ORBIT_ZOOM_MIN, ORBIT_ZOOM_MAX)
        } else {
            zoomOffsetTarget = (zoomOffsetTarget + deltaZoom * 0.65f).coerceIn(GENERIC_ZOOM_MIN, GENERIC_ZOOM_MAX)
        }
    }

    fun sourceIndexAt(cardIdx: Int): Int = cards[cardIdx].sourceIndex

    fun initialPrioritySourceIndices(limit: Int = 40): List<Int> {
        return cards
            .sortedBy { abs(it.spiralBaseY) }
            .take(limit)
            .map { it.sourceIndex }
    }

    fun collectNearCameraSourceIndices(out: MutableList<Int>, limit: Int = 28) {
        out.clear()
        val totalVis = frontCount + backCount
        if (totalVis == 0) return
        var added = 0
        for (i in (frontCount - 1) downTo 0) {
            out.add(cards[frontIndices[i]].sourceIndex)
            added++
            if (added >= limit) return
        }
        for (i in (backCount - 1) downTo 0) {
            out.add(cards[backIndices[i]].sourceIndex)
            added++
            if (added >= limit) return
        }
    }

    fun step(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, 0.05f)
        timeSec += dt
        val baseRotSpeed = (AUTO_ROTATE_DEG * PI / 180.0).toFloat()

        if (!isUserDragging) {
            if (abs(scrollVelocity) > 0.01f) {
                scrollTarget += scrollVelocity * dt
                scrollVelocity *= exp(-2.35f * dt)
            } else {
                scrollVelocity = 0f
            }

            if (abs(rotVelocity) > 0.002f) {
                rotVelocity *= exp(-2.55f * dt)
            } else {
                rotVelocity = 0f
            }

            if (abs(pitchVelocity) > 0.002f) {
                orbitPitch += pitchVelocity * dt
                pitchVelocity *= exp(-2.75f * dt)
            } else {
                pitchVelocity = 0f
            }
        }

        // Tight finger tracking during active drag, silky follow during coast
        val scrollFollow = 1f - exp((if (isUserDragging) -28f else -16f) * dt)
        scroll += (scrollTarget - scroll) * scrollFollow

        val parallaxEase = 1f - exp(-4f * dt)
        parallaxX += (pointerX * PARALLAX_STRENGTH - parallaxX) * parallaxEase
        parallaxY += (pointerY * PARALLAX_STRENGTH - parallaxY) * parallaxEase

        rotation += (if (isUserDragging) 0f else baseRotSpeed + rotVelocity) * dt

        orbitZoom += (orbitZoomTarget - orbitZoom) * (1f - exp(-7f * dt))
        zoomOffset += (zoomOffsetTarget - zoomOffset) * (1f - exp(-7f * dt))

        val blendRate = 1f - exp(-4.2f * dt)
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

        // Smoothly return orbitPitch toward 0 when not in Orbit mode
        val orbitWeight = modeWeights[1]
        if (orbitWeight < 0.2f && abs(orbitPitch) > 0.001f) {
            orbitPitch *= exp(-4.5f * dt)
        }

        val orbitFade = 1f - ((orbitZoom - cfg.orbitDefaultZoom) / (ORBIT_ZOOM_MAX * 0.6f - cfg.orbitDefaultZoom))
            .coerceIn(0f, 1f) * orbitWeight

        val originShiftX = -parallaxX * PARALLAX_ORIGIN_X
        val originShiftY = -parallaxY * PARALLAX_ORIGIN_Y
        val camShiftX = -parallaxX * PARALLAX_CAMERA
        val camShiftY = -parallaxY * PARALLAX_CAMERA
        val centerX = viewportW * 0.5f
        val safeCenterShift = (topInsetPx - bottomInsetPx) * 0.35f
        val centerY = viewportH * 0.5f + safeCenterShift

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
            val rawOpacity = ((distUnits - 1.15f) / 2.2f).coerceIn(0f, 1f) * bExtraOp
            if (rawOpacity <= 0.015f || distUnits <= 0.35f || perspective - bz <= 40f) {
                alphaArr[idx] = 0f
                continue
            }

            val perspFactor = perspective / (perspective - bz)
            val screenX = centerX + originShiftX + (bx + camShiftX - originShiftX) * perspFactor
            val screenY = centerY + originShiftY + (by + camShiftY - originShiftY) * perspFactor
            val finalScale = bScale * perspFactor
            val halfSize = cardBasePx * finalScale * 0.58f

            // Frustum visibility culling
            if (screenX + halfSize < 0f || screenX - halfSize > viewportW ||
                screenY + halfSize < 0f || screenY - halfSize > viewportH
            ) {
                alphaArr[idx] = 0f
                continue
            }

            val floatPhase = (2f * PI.toFloat()) * ((timeSec + card.floatDelay) / card.floatDuration)
            val sinFloat = sin(floatPhase)
            floatYArr[idx] = sinFloat * (cardBasePx * finalScale * 0.022f)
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

        // Painter's order sort by Z ascending (farthest to nearest)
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
                // SPIRAL: portrait-proportioned continuous cylinder wrapping seamlessly
                val sAngle = card.spiralAngle + rotation
                val sRad = (cfg.spiralRadius + card.depth * 0.55f) * unit
                val rawY = card.spiralBaseY + scroll
                val halfH = totalHeight * 0.5f
                val wrappedY = wrapMod(rawY + halfH, totalHeight) - halfH
                val x = sin(sAngle) * sRad
                val y = wrappedY * unit
                val depth = cos(sAngle) * sRad
                val z = depth + zoomOffset * perspective
                val yAbs = abs(y)
                val fadeStart = viewportH * 0.46f
                val fadeEnd = viewportH * 0.66f
                val extraOp = when {
                    yAbs >= fadeEnd -> 0f
                    yAbs <= fadeStart -> 1f
                    else -> 1f - (yAbs - fadeStart) / (fadeEnd - fadeStart)
                }
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = sRad
                tmpScale = cfg.spiralScale; tmpExtraOp = extraOp
            }
            1 -> {
                // ORBIT: 222-point Fibonacci sphere with 360° X/Y touch pitch + rotation
                val gAngle = card.globeAngle + rotation
                val gRad = (cfg.orbitRadius + card.depth * 0.55f) * unit
                val x = sin(gAngle) * card.globeRadius * gRad
                val y0 = -card.globeY * gRad
                val z0 = cos(gAngle) * card.globeRadius * gRad

                val cosP = cos(orbitPitch)
                val sinP = sin(orbitPitch)
                val y = y0 * cosP - z0 * sinP
                val depth = y0 * sinP + z0 * cosP

                val z = depth + orbitZoom * perspective
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = gRad
                tmpScale = cfg.orbitScale; tmpExtraOp = 1f
            }
            2 -> {
                // HELIX: Tall, sleek portrait double-strand DNA helix
                val strand = card.index % 2
                val step = card.index / 2
                val totalSteps = (totalCards + 1) / 2
                val helixHeight = totalSteps * cfg.helixRowSpacing
                val baseY = (step.toFloat() / totalSteps - 0.5f) * helixHeight
                val halfH = helixHeight * 0.5f
                val wrappedY = wrapMod(baseY + scroll * 1.1f + halfH, helixHeight) - halfH
                val angle = step * 0.48f + strand * PI.toFloat() + rotation * 1.1f
                val hRad = (cfg.helixRadius + card.depth * 0.45f) * unit
                val x = sin(angle) * hRad
                val y = wrappedY * unit
                val depth = cos(angle) * hRad
                val z = depth + zoomOffset * perspective
                val yAbs = abs(y)
                val fadeStart = viewportH * 0.46f
                val fadeEnd = viewportH * 0.66f
                val extraOp = when {
                    yAbs >= fadeEnd -> 0f
                    yAbs <= fadeStart -> 1f
                    else -> 1f - (yAbs - fadeStart) / (fadeEnd - fadeStart)
                }
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = hRad
                tmpScale = cfg.helixScale; tmpExtraOp = extraOp
            }
            3 -> {
                // TUNNEL: Aspect-aware elliptical concentric portal rings
                val zProgress = wrapMod(card.row.toFloat() / numRings + scroll * 0.014f, 1f)
                val zWorld = (-6.4f + zProgress * 7.0f) * perspective
                val tAngle = (card.slot.toFloat() / perRing) * (2f * PI.toFloat()) + card.row * 0.28f + rotation * 0.75f
                val radialJitter = if (card.slot % 2 == 0) 0.16f else -0.12f
                val tRadX = (cfg.tunnelRadiusX + radialJitter + card.depth * 0.35f) * unit
                val tRadY = (cfg.tunnelRadiusY + radialJitter * 1.3f + card.depth * 0.35f) * unit
                val x = sin(tAngle) * tRadX
                val y = cos(tAngle) * tRadY
                val z = zWorld + zoomOffset * perspective * 0.65f
                val depth = z + 0.12f * perspective
                val zInPersp = z / perspective
                val extraOp = if (zInPersp < -2.45f) {
                    0f
                } else {
                    smoothstep(-2.45f, -1.6f, zInPersp) * (1f - smoothstep(0.84f, 1f, zProgress))
                }
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = max(tRadX, tRadY)
                tmpScale = cfg.tunnelScale; tmpExtraOp = extraOp
            }
            else -> {
                // WAVE: Portrait-calibrated multi-tier kinetic sinusoidal ribbon
                val rows = cfg.waveRows
                val cols = (totalCards + rows - 1) / rows
                val row = card.index % rows
                val col = card.index / rows
                val u = wrapMod(col.toFloat() / cols + scroll * 0.0085f + rotation * 0.015f, 1f)
                val spreadX = cfg.waveSpreadX * unit
                val x = (u - 0.5f) * spreadX
                val phaseCycles = if (cfg.isPortrait) 5.5f else 9.5f
                val phase = (u - 0.5f) * PI.toFloat() * phaseCycles + row * 1.05f + rotation * 0.65f
                val rowMid = (rows - 1) * 0.5f
                val y = ((row - rowMid) * cfg.waveRowSpacing + sin(phase) * cfg.waveAmpY) * unit
                val reach = cfg.waveDepth * unit
                val depth = cos(phase) * (cfg.waveDepth + card.depth * 0.4f) * unit
                val z = depth + zoomOffset * perspective
                val xAbs = abs(x)
                val xFadeStart = viewportW * 0.44f
                val xFadeEnd = viewportW * 0.64f
                val edgeWrap = min(u, 1f - u)
                val screenFade = when {
                    xAbs >= xFadeEnd -> 0f
                    xAbs <= xFadeStart -> 1f
                    else -> 1f - (xAbs - xFadeStart) / (xFadeEnd - xFadeStart)
                }
                val extraOp = screenFade * (edgeWrap / 0.03f).coerceIn(0f, 1f)
                tmpX = x; tmpY = y; tmpZ = z; tmpDepth = depth; tmpReach = reach
                tmpScale = cfg.waveScale; tmpExtraOp = extraOp
            }
        }
    }

    fun hitTestSourceIndex(tapX: Float, tapY: Float): Int? {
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
