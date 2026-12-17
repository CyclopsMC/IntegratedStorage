package org.cyclops.integratedstorage.client.render.blockentity;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * @author rubensworks
 */
public class TestIconCarousel {

    private static final float DELTA = 0.0001F;
    private static final int PERIOD = IconCarousel.PERIOD_TICKS;
    private static final int HOLD = IconCarousel.HOLD_TICKS;

    @Test
    public void testPositionSingle() {
        assertEquals(0, IconCarousel.getPosition(12345, 0.5F, 0), DELTA);
        assertEquals(0, IconCarousel.getPosition(12345, 0.5F, 1), DELTA);
    }

    @Test
    public void testPositionHold() {
        assertEquals(0, IconCarousel.getPosition(0, 0, 3), DELTA);
        assertEquals(0, IconCarousel.getPosition(HOLD - 1, 0.9F, 3), DELTA);
        assertEquals(1, IconCarousel.getPosition(PERIOD, 0, 3), DELTA);
        assertEquals(2, IconCarousel.getPosition(2 * PERIOD + 5, 0, 3), DELTA);
    }

    @Test
    public void testPositionTurn() {
        assertEquals(0.5F, IconCarousel.getPosition(HOLD + IconCarousel.TURN_TICKS / 2, 0, 3), DELTA);
        float early = IconCarousel.getPosition(HOLD + 1, 0, 3);
        float late = IconCarousel.getPosition(PERIOD - 1, 0, 3);
        assertTrue(early > 0 && early < 0.5F);
        assertTrue(late > 0.5F && late < 1);
        // The turn ends where the next hold starts
        assertEquals(1, IconCarousel.getPosition(PERIOD - 1, 1, 3), DELTA);
    }

    @Test
    public void testPositionWraps() {
        assertEquals(0, IconCarousel.getPosition(3L * PERIOD, 0, 3), DELTA);
        assertEquals(1, IconCarousel.getPosition(1_000_000L * 3 * PERIOD + PERIOD, 0, 3), DELTA);
        assertEquals(2, IconCarousel.getPosition(-PERIOD, 0, 3), DELTA);
    }

    @Test
    public void testOffset() {
        assertEquals(0, IconCarousel.getOffset(2, 2, 5), DELTA);
        assertEquals(1, IconCarousel.getOffset(3, 2, 5), DELTA);
        assertEquals(-1, IconCarousel.getOffset(1, 2, 5), DELTA);
        assertEquals(-0.5F, IconCarousel.getOffset(2, 2.5F, 5), DELTA);
        // Offsets wrap around the drum
        assertEquals(1, IconCarousel.getOffset(0, 4, 5), DELTA);
        assertEquals(-1, IconCarousel.getOffset(4, 5, 5), DELTA);
        assertEquals(-2, IconCarousel.getOffset(0, 2, 4), DELTA);
    }

    @Test
    public void testVisible() {
        assertTrue(IconCarousel.isVisible(0, 5));
        assertTrue(IconCarousel.isVisible(1, 5));
        assertTrue(IconCarousel.isVisible(-1.4F, 5));
        assertFalse(IconCarousel.isVisible(1.5F, 5));
        assertFalse(IconCarousel.isVisible(-2, 5));
    }

    @Test
    public void testVisibleTwo() {
        assertTrue(IconCarousel.isVisible(0.9F, 2));
        assertFalse(IconCarousel.isVisible(1, 2));
        assertFalse(IconCarousel.isVisible(-1, 2));
    }

    @Test
    public void testDrumFitsInWindow() {
        float height = 10;
        float size = IconCarousel.getFaceSize(height);
        float apothem = IconCarousel.getApothem(size);
        assertEquals(5, size, DELTA);
        float max = 0;
        for (float angle = 0; angle < Math.PI / 2; angle += 0.01F) {
            max = Math.max(max, apothem * (float) Math.sin(angle) + size / 2 * (float) Math.cos(angle));
        }
        assertTrue(max <= height / 2 + DELTA);
        assertTrue(max >= height / 2 - 0.01F);
    }

}
