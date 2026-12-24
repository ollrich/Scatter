package app.scatterto.data.bluesky

import app.scatterto.data.bluesky.ImageThumbnailer.Companion.sampleSizeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageThumbnailerTest {

    @Test fun smallImagesAreDecodedAsTheyAre() {
        assertEquals(1, sampleSizeFor(1200, 630, 1000))
        assertEquals(1, sampleSizeFor(300, 200, 1000))
    }

    @Test fun hugeImagesAreDecodedSmaller() {
        for ((width, height) in listOf(4000 to 3000, 30_000 to 30_000, 100_000 to 10)) {
            val longSide = maxOf(width, height) / sampleSizeFor(width, height, 1000)
            assertTrue("$width x $height wird $longSide", longSide in 1000..1999)
        }
    }
}
