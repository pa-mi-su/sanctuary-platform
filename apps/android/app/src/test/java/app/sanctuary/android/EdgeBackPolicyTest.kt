package app.sanctuary.android

import org.junit.Assert.*
import org.junit.Test

class EdgeBackPolicyTest {
    @Test fun acceptsShortEdgeSwipeButRejectsScrollAndInteriorCarouselSwipes() {
        assertTrue(completesLeftEdgeBack(0f, 50f, 4f))
        assertTrue(completesLeftEdgeBack(24f, 48f, -20f))
        assertFalse(completesLeftEdgeBack(80f, 150f, 0f))
        assertFalse(completesLeftEdgeBack(0f, 20f, 0f))
        assertFalse(completesLeftEdgeBack(0f, 60f, 100f))
        assertFalse(completesLeftEdgeBack(0f, -70f, 0f))
    }
}
