package com.crowdmasterarcade

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GraphicsCheckTest {
    @Test
    fun instancingNeedsOpenGl33() {
        assertFalse(GraphicsCheck.supportsInstancing(3, 2))
        assertFalse(GraphicsCheck.supportsInstancing(2, 1))
        assertTrue(GraphicsCheck.supportsInstancing(3, 3))
        assertTrue(GraphicsCheck.supportsInstancing(4, 1))
    }
}
