package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.util.ARGB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @author rubensworks
 */
public class TestBatteryColors {

    @Test
    public void testAverageSingle() {
        assertEquals(0xFF102030, BatteryColors.average(new int[]{ARGB.color(255, 0x10, 0x20, 0x30)}));
    }

    @Test
    public void testAverageReadsArgb() {
        assertEquals(0xFFFF0000, BatteryColors.average(new int[]{0xFFFF0000}));
        assertEquals(0xFF0000FF, BatteryColors.average(new int[]{0xFF0000FF}));
    }

    @Test
    public void testAverageWeightedByAlpha() {
        int color = BatteryColors.average(new int[]{ARGB.color(255, 200, 0, 0), ARGB.color(85, 0, 0, 200), ARGB.color(0, 0, 255, 0)});
        assertEquals(255, ARGB.alpha(color));
        assertEquals(150, ARGB.red(color));
        assertEquals(0, ARGB.green(color));
        assertEquals(50, ARGB.blue(color));
    }

    @Test
    public void testAverageInvisible() {
        assertEquals(BatteryColors.WHITE, BatteryColors.average(new int[]{ARGB.color(0, 10, 20, 30)}));
        assertEquals(BatteryColors.WHITE, BatteryColors.average(new int[0]));
    }

    @Test
    public void testMultiply() {
        assertEquals(0xFF102030, BatteryColors.multiply(0xFF102030, 0xFFFFFFFF));
        assertEquals(0xFF800000, BatteryColors.multiply(0xFFFF8000, 0xFF800000));
        // The alpha of the tint is ignored
        assertEquals(0xFF102030, BatteryColors.multiply(0xFF102030, 0x00FFFFFF));
    }

}
