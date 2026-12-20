package org.cyclops.integratedstorage.client.render.blockentity;

import org.junit.jupiter.api.Test;

import static org.cyclops.integratedstorage.client.render.blockentity.IconDrift.AMPLITUDE;
import static org.cyclops.integratedstorage.client.render.blockentity.IconDrift.PERIOD_X;
import static org.cyclops.integratedstorage.client.render.blockentity.IconDrift.PERIOD_Y;
import static org.cyclops.integratedstorage.client.render.blockentity.IconDrift.SHRINK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author rubensworks
 */
public class TestIconDrift {

    private static final float EPSILON = 1e-4F;

    @Test
    public void testEase() {
        assertEquals(0, IconDrift.ease(0), EPSILON);
        assertEquals(0.5F, IconDrift.ease(0.5F), EPSILON);
        assertEquals(1, IconDrift.ease(1), EPSILON);
        for (int i = 0; i < 100; i++) {
            assertTrue(IconDrift.ease((i + 1) / 100F) > IconDrift.ease(i / 100F));
        }
    }

    @Test
    public void testNoFocus() {
        assertEquals(1, IconDrift.getScale(0), EPSILON);
        for (int time = 0; time < PERIOD_X * PERIOD_Y; time += 7) {
            assertEquals(0, IconDrift.getOffsetX(1, time, 0.3F, 0), EPSILON);
            assertEquals(0, IconDrift.getOffsetY(1, time, 0.3F, 0), EPSILON);
        }
    }

    @Test
    public void testIconsStayInTheirPlace() {
        float scale = IconDrift.getScale(1);
        assertEquals(1 - SHRINK, scale, EPSILON);
        for (int index = 0; index < RenderBlockEntityItemBattery.MAX_ICONS; index++) {
            for (int time = 0; time < PERIOD_X * PERIOD_Y; time++) {
                for (float focus = 0; focus <= 1; focus += 0.25F) {
                    // The moved and shrunk icon stays within the square of the static icon
                    float halfSize = IconDrift.getScale(focus) / 2;
                    assertTrue(Math.abs(IconDrift.getOffsetX(index, time, 0.5F, focus)) + halfSize <= 0.5F + EPSILON);
                    assertTrue(Math.abs(IconDrift.getOffsetY(index, time, 0.5F, focus)) + halfSize <= 0.5F + EPSILON);
                }
            }
        }
    }

    @Test
    public void testIconsMove() {
        float maxX = 0;
        float maxY = 0;
        for (int time = 0; time < PERIOD_X * PERIOD_Y; time++) {
            maxX = Math.max(maxX, Math.abs(IconDrift.getOffsetX(0, time, 0, 1)));
            maxY = Math.max(maxY, Math.abs(IconDrift.getOffsetY(0, time, 0, 1)));
        }
        assertEquals(AMPLITUDE, maxX, 0.01F * AMPLITUDE);
        assertEquals(AMPLITUDE, maxY, 0.01F * AMPLITUDE);
    }

    @Test
    public void testIconsMoveIndependently() {
        assertNotEquals(IconDrift.getOffsetX(0, 10, 0, 1), IconDrift.getOffsetX(1, 10, 0, 1), EPSILON);
        assertNotEquals(IconDrift.getOffsetY(0, 10, 0, 1), IconDrift.getOffsetY(1, 10, 0, 1), EPSILON);
    }

    @Test
    public void testContinuous() {
        // Across ticks, the end of a period and large game times
        for (long time : new long[]{10, PERIOD_X - 1, PERIOD_Y - 1, PERIOD_X * PERIOD_Y - 1, 123_456_789_012L}) {
            assertEquals(IconDrift.getOffsetX(2, time, 1, 1), IconDrift.getOffsetX(2, time + 1, 0, 1), EPSILON);
            assertEquals(IconDrift.getOffsetY(2, time, 1, 1), IconDrift.getOffsetY(2, time + 1, 0, 1), EPSILON);
        }
    }

}
