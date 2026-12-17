package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.util.FastColor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * @author rubensworks
 */
public class TestBatteryColors {

    private static int abgr(int a, int r, int g, int b) {
        return FastColor.ABGR32.color(a, b, g, r);
    }

    @Test
    public void testAverageSingle() {
        assertEquals(0xFF102030, BatteryColors.average(new int[]{abgr(255, 0x10, 0x20, 0x30)}));
    }

    @Test
    public void testAverageReadsNativeImageFormat() {
        // Red is in the lowest byte of native image pixels
        assertEquals(0xFFFF0000, BatteryColors.average(new int[]{0xFF0000FF}));
    }

    @Test
    public void testAverageWeightedByAlpha() {
        int color = BatteryColors.average(new int[]{abgr(255, 200, 0, 0), abgr(85, 0, 0, 200), abgr(0, 0, 255, 0)});
        assertEquals(255, FastColor.ARGB32.alpha(color));
        assertEquals(150, FastColor.ARGB32.red(color));
        assertEquals(0, FastColor.ARGB32.green(color));
        assertEquals(50, FastColor.ARGB32.blue(color));
    }

    @Test
    public void testAverageInvisible() {
        assertEquals(BatteryColors.WHITE, BatteryColors.average(new int[]{abgr(0, 10, 20, 30)}));
        assertEquals(BatteryColors.WHITE, BatteryColors.average(new int[0]));
    }

    @Test
    public void testBlend() {
        int color = BatteryColors.blend(new int[]{0xFFC80000, 0xFF0000C8, 0xFF00FF00}, new long[]{3, 1, 0}, 3);
        assertEquals(0xFF960032, color);
    }

    @Test
    public void testBlendCount() {
        assertEquals(0xFFC80000, BatteryColors.blend(new int[]{0xFFC80000, 0xFF0000C8}, new long[]{3, 1}, 1));
    }

    @Test
    public void testBlendLargeWeights() {
        int color = BatteryColors.blend(new int[]{0xFF000000, 0xFFFFFFFF}, new long[]{Long.MAX_VALUE, Long.MAX_VALUE}, 2);
        assertEquals(0xFF808080, color);
    }

    @Test
    public void testBlendNoWeight() {
        assertEquals(BatteryColors.WHITE, BatteryColors.blend(new int[]{0xFF123456}, new long[]{0}, 1));
        assertEquals(BatteryColors.WHITE, BatteryColors.blend(new int[0], new long[0], 0));
    }

    @Test
    public void testMultiply() {
        assertEquals(0xFF102030, BatteryColors.multiply(0xFF102030, 0xFFFFFFFF));
        assertEquals(0xFF800000, BatteryColors.multiply(0xFFFF8000, 0xFF800000));
        // The alpha of the tint is ignored
        assertEquals(0xFF102030, BatteryColors.multiply(0xFF102030, 0x00FFFFFF));
    }

}
