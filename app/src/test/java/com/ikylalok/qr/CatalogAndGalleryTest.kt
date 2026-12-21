package com.ikylalok.qr

import com.ikylalok.qr.data.ArtworksCatalog
import com.ikylalok.qr.ui.home.GalleryMode
import com.ikylalok.qr.ui.home.HomeGalleryEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun galleryEngineStepsAllFiveModesCleanly() {
        val engine = HomeGalleryEngine(1080f, 2400f, 411f)
        for (mode in GalleryMode.entries) {
            engine.targetModeIdx = mode.ordinal
            for (frame in 0 until 20) {
                engine.step(0.016f)
            }
            for (i in 0 until engine.totalCards) {
                assertFalse("NaN projX in $mode", engine.projX[i].isNaN())
                assertFalse("NaN projY in $mode", engine.projY[i].isNaN())
                assertFalse("NaN alpha in $mode", engine.alphaArr[i].isNaN())
            }
            assertTrue(
                "Expected visible cards in $mode",
                engine.frontCount + engine.backCount > 0,
            )
        }
    }
}
