package org.cyclops.integratedstorage.client.render.blockentity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @author rubensworks
 */
public class TestFillBands {

    private static final float MIN = 1F / 16;
    private static final float DELTA = 0.0001F;

    private static float sum(float[] heights) {
        float sum = 0;
        for (float height : heights) {
            sum += height;
        }
        return sum;
    }

    @Test
    public void testNone() {
        assertArrayEquals(new float[0], FillBands.divide(new long[0], 0.5F, MIN), DELTA);
    }

    @Test
    public void testEmptyHeight() {
        assertArrayEquals(new float[0], FillBands.divide(new long[]{10}, 0, MIN), DELTA);
    }

    @Test
    public void testSingle() {
        assertArrayEquals(new float[]{0.5F}, FillBands.divide(new long[]{10}, 0.5F, MIN), DELTA);
    }

    @Test
    public void testSingleBelowMinimum() {
        assertArrayEquals(new float[]{0.01F}, FillBands.divide(new long[]{10, 5}, 0.01F, MIN), DELTA);
    }

    @Test
    public void testProportional() {
        assertArrayEquals(new float[]{0.3F, 0.1F}, FillBands.divide(new long[]{30, 10}, 0.4F, MIN), DELTA);
    }

    @Test
    public void testMinimum() {
        assertArrayEquals(new float[]{0.75F - MIN, MIN}, FillBands.divide(new long[]{990, 10}, 0.75F, MIN), DELTA);
    }

    @Test
    public void testMinimumOfSeveralBands() {
        float[] heights = FillBands.divide(new long[]{1000, 10, 5, 1}, 0.75F, MIN);
        assertArrayEquals(new float[]{0.75F - 3 * MIN, MIN, MIN, MIN}, heights, DELTA);
    }

    @Test
    public void testMinimumTakesFromLargerBandsProportionally() {
        float[] heights = FillBands.divide(new long[]{60, 30, 1}, 0.5F, MIN);
        assertEquals(MIN, heights[2], DELTA);
        assertEquals(2, heights[0] / heights[1], DELTA);
        assertEquals(0.5F, sum(heights), DELTA);
    }

    @Test
    public void testSmallestBandsLeftOut() {
        float[] heights = FillBands.divide(new long[]{5, 4, 3, 2, 1}, 0.2F, MIN);
        assertArrayEquals(new float[]{0.2F - 2 * MIN, MIN, MIN}, heights, DELTA);
    }

    @Test
    public void testExactFit() {
        assertArrayEquals(new float[]{MIN, MIN, MIN}, FillBands.divide(new long[]{1, 1, 1}, 3 * MIN, MIN), DELTA);
    }

    @Test
    public void testEqual() {
        assertArrayEquals(new float[]{0.25F, 0.25F, 0.25F}, FillBands.divide(new long[]{7, 7, 7}, 0.75F, MIN), DELTA);
    }

    @Test
    public void testLargeQuantities() {
        float[] heights = FillBands.divide(new long[]{Long.MAX_VALUE, Long.MAX_VALUE}, 0.75F, MIN);
        assertArrayEquals(new float[]{0.375F, 0.375F}, heights, DELTA);
    }

    @Test
    public void testSumIsHeight() {
        long[][] cases = {{100, 50, 25, 12, 6, 3, 1, 1, 1}, {1000000, 1}, {3, 3, 2, 1}};
        for (long[] quantities : cases) {
            for (float height = 0.05F; height <= 0.75F; height += 0.05F) {
                assertEquals(height, sum(FillBands.divide(quantities, height, MIN)), DELTA);
            }
        }
    }

}
