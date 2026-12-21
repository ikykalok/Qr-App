package com.ikylalok.qr

import com.ikylalok.qr.data.ArtworksCatalog
import com.ikylalok.qr.ui.home.GalleryMode
import com.ikylalok.qr.ui.home.HomeGalleryEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CatalogAndGalleryTest {
    @Test
    fun catalogHasAll222ValidArtworks() {
        assertEquals(222, ArtworksCatalog.TOTAL_ARTWORKS)
        assertEquals(222, ArtworksCatalog.artworks.size)
        val ids = ArtworksCatalog.artworks.map { it.id }
        assertEquals((1..222).toList(), ids)
        for (item in ArtworksCatalog.artworks) {
            assertTrue("Title blank for ${item.id}", item.title.isNotBlank())
            assertFalse("Bad generic title for ${item.id}", item.title.startsWith("Artwork "))
            assertTrue(item.thumbAssetPath.startsWith("visualcodes/thumbs/"))
            assertTrue(item.galleryAssetPath.startsWith("visualcodes/gallery/"))
            assertTrue(item.rawAssetPath.startsWith("visualcodes/artworks-raw/"))
        }
    }

    @Test
    fun galleryEngineStepsPortraitAndWideCleanly() {
        val configs = listOf(
            Triple(1080f, 2400f, 411f),
            Triple(1920f, 1080f, 1024f),
        )
        for ((w, h, dp) in configs) {
            val engine = HomeGalleryEngine(w, h, dp)
            engine.setSafePadding(140f, 260f)
            for (mode in GalleryMode.entries) {
                engine.targetModeIdx = mode.ordinal
                for (frame in 0 until 35) {
                    engine.step(0.016f)
                }
                for (i in 0 until engine.totalCards) {
                    assertFalse("NaN projX in $mode", engine.projX[i].isNaN())
                    assertFalse("NaN projY in $mode", engine.projY[i].isNaN())
                    assertFalse("NaN alpha in $mode", engine.alphaArr[i].isNaN())
                }
                assertTrue(
                    "Expected visible cards in $mode (${w}x${h})",
                    engine.frontCount + engine.backCount > 0,
                )
            }
        }
    }

    @Test
    fun portraitFlingMomentumDecaysAndArrestsOnTouchDown() {
        val engine = HomeGalleryEngine(1080f, 2400f, 411f)
        val density = 2.625f
        for (i in 0 until 30) engine.step(0.016f)

        val startScroll = engine.scroll
        engine.onDragStart()
        engine.onDragDelta(0f, 120f, density)
        engine.step(0.016f)
        assertTrue("Drag should advance scroll", engine.scroll > startScroll)

        engine.onFling(0f, 3200f, density)
        val peakVel = engine.scrollVelocity
        assertTrue("Fling should impart strong positive velocity", peakVel > 40f)

        val beforeCoast = engine.scroll
        for (i in 0 until 30) engine.step(0.016f)
        assertTrue("Fling coast should glide forward", engine.scroll > beforeCoast + 15f)
        assertTrue("Velocity should decay smoothly", engine.scrollVelocity < peakVel)

        // Touching down must immediately arrest momentum cleanly
        engine.onDragStart()
        assertEquals(0f, engine.scrollVelocity, 0.0001f)
        assertEquals(0f, engine.rotVelocity, 0.0001f)
        assertEquals(0f, engine.pitchVelocity, 0.0001f)
    }

    @Test
    fun orbitModeSupportsVerticalPitchAndHorizontalSpin() {
        val engine = HomeGalleryEngine(1080f, 2400f, 411f)
        engine.targetModeIdx = GalleryMode.ORBIT.ordinal
        for (i in 0 until 45) engine.step(0.016f)

        val initialPitch = engine.orbitPitch
        val initialRot = engine.rotation
        engine.onDragStart()
        engine.onDragDelta(160f, -180f, 2.625f)
        assertTrue("Horizontal drag should spin Orbit", abs(engine.rotation - initialRot) > 0.1f)
        assertTrue("Vertical drag should pitch Orbit", abs(engine.orbitPitch - initialPitch) > 0.1f)

        engine.onFling(1400f, -1600f, 2.625f)
        assertTrue("Orbit fling should set pitchVelocity", abs(engine.pitchVelocity) > 0.5f)
        assertTrue("Orbit fling should set rotVelocity", abs(engine.rotVelocity) > 0.5f)
    }
}
