package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import static org.cyclops.integratedstorage.client.render.blockentity.BatteryFocus.DELAY_TICKS;
import static org.cyclops.integratedstorage.client.render.blockentity.BatteryFocus.MORPH_TICKS;
import static org.junit.Assert.assertEquals;

/**
 * @author rubensworks
 */
public class TestBatteryFocus {

    private static final float EPSILON = 1e-5F;
    private static final BlockPos A = new BlockPos(1, 2, 3);
    private static final BlockPos B = new BlockPos(4, 5, 6);

    @Test
    public void testNotFocused() {
        BatteryFocus focus = new BatteryFocus();
        assertEquals(0, focus.getMorph(A, 100, 0), EPSILON);
        assertEquals(0, focus.getDrumTime(A, 100, 0), EPSILON);
        focus.update(B, 0);
        assertEquals(0, focus.getMorph(A, 100, 0), EPSILON);
    }

    @Test
    public void testFocus() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 100);
        assertEquals(0, focus.getMorph(A, 100 + DELAY_TICKS, 0), EPSILON);
        assertEquals(0.5F, focus.getMorph(A, 100 + DELAY_TICKS + MORPH_TICKS / 2, 0), EPSILON);
        assertEquals(1, focus.getMorph(A, 100 + DELAY_TICKS + MORPH_TICKS, 0), EPSILON);
        assertEquals(1, focus.getMorph(A, 10000, 0), EPSILON);
    }

    @Test
    public void testFocusPartialTicks() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 0);
        assertEquals(0.5F / MORPH_TICKS, focus.getMorph(A, DELAY_TICKS, 0.5F), EPSILON);
    }

    @Test
    public void testFocusSameBlockKeepsStart() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 0);
        focus.update(new BlockPos(1, 2, 3), 50);
        assertEquals(1, focus.getMorph(A, DELAY_TICKS + MORPH_TICKS, 0), EPSILON);
    }

    @Test
    public void testDrumTime() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 100);
        assertEquals(0, focus.getDrumTime(A, 100 + DELAY_TICKS + MORPH_TICKS, 0), EPSILON);
        assertEquals(10.25F, focus.getDrumTime(A, 110 + DELAY_TICKS + MORPH_TICKS, 0.25F), EPSILON);
    }

    @Test
    public void testLeave() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 0);
        long left = DELAY_TICKS + MORPH_TICKS + 30;
        focus.update(null, left);
        assertEquals(1, focus.getMorph(A, left, 0), EPSILON);
        assertEquals(0.5F, focus.getMorph(A, left + MORPH_TICKS / 2, 0), EPSILON);
        assertEquals(0, focus.getMorph(A, left + MORPH_TICKS, 0), EPSILON);
        // The drum stops where it was
        assertEquals(30, focus.getDrumTime(A, left + 2, 0.5F), EPSILON);
    }

    @Test
    public void testLeaveDuringMorph() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 0);
        focus.update(null, DELAY_TICKS + MORPH_TICKS / 2);
        assertEquals(0.5F, focus.getMorph(A, DELAY_TICKS + MORPH_TICKS / 2, 0), EPSILON);
        assertEquals(0, focus.getMorph(A, DELAY_TICKS + MORPH_TICKS, 0), EPSILON);
    }

    @Test
    public void testLeaveDuringDelay() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 0);
        focus.update(null, DELAY_TICKS - 1);
        assertEquals(0, focus.getMorph(A, DELAY_TICKS - 1, 0), EPSILON);
    }

    @Test
    public void testSwitch() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 0);
        long switched = DELAY_TICKS + MORPH_TICKS;
        focus.update(B, switched);
        assertEquals(1, focus.getMorph(A, switched, 0), EPSILON);
        assertEquals(0, focus.getMorph(B, switched, 0), EPSILON);
        assertEquals(0, focus.getMorph(A, switched + MORPH_TICKS, 0), EPSILON);
        assertEquals(1, focus.getMorph(B, switched + DELAY_TICKS + MORPH_TICKS, 0), EPSILON);
    }

}
