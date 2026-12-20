package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.cyclops.integratedstorage.client.render.blockentity.BatteryFocus.DELAY_TICKS;
import static org.cyclops.integratedstorage.client.render.blockentity.BatteryFocus.FADE_TICKS;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @author rubensworks
 */
public class TestBatteryFocus {

    private static final float EPSILON = 1e-5F;
    private static final BlockPos A = new BlockPos(1, 2, 3);
    private static final BlockPos B = new BlockPos(4, 5, 6);

    private static BatteryFocus focused(BlockPos pos, double time) {
        BatteryFocus focus = new BatteryFocus();
        focus.update(pos, time - DELAY_TICKS - FADE_TICKS);
        assertEquals(1, focus.getFocus(pos, time), EPSILON);
        return focus;
    }

    @Test
    public void testNotFocused() {
        BatteryFocus focus = new BatteryFocus();
        assertEquals(0, focus.getFocus(A, 100), EPSILON);
        focus.update(B, 0);
        assertEquals(0, focus.getFocus(A, 100), EPSILON);
    }

    @Test
    public void testFadeIn() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 100);
        assertEquals(0, focus.getFocus(A, 100 + DELAY_TICKS), EPSILON);
        assertEquals(0.5F, focus.getFocus(A, 100 + DELAY_TICKS + FADE_TICKS / 2F), EPSILON);
        assertEquals(1, focus.getFocus(A, 100 + DELAY_TICKS + FADE_TICKS), EPSILON);
        assertEquals(1, focus.getFocus(A, 10000), EPSILON);
    }

    @Test
    public void testFadeInPartialTicks() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 100.5);
        assertEquals(0.25F, focus.getFocus(A, 100.5 + DELAY_TICKS + FADE_TICKS / 4F), EPSILON);
    }

    @Test
    public void testSameBlockKeepsStart() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 100);
        focus.update(A, 105);
        assertEquals(1, focus.getFocus(A, 100 + DELAY_TICKS + FADE_TICKS), EPSILON);
    }

    @Test
    public void testFadeOut() {
        BatteryFocus focus = focused(A, 200);
        focus.update(null, 200);
        assertEquals(1, focus.getFocus(A, 200), EPSILON);
        assertEquals(0.5F, focus.getFocus(A, 200 + FADE_TICKS / 2F), EPSILON);
        assertEquals(0, focus.getFocus(A, 200 + FADE_TICKS), EPSILON);
        assertEquals(0, focus.getFocus(A, 10000), EPSILON);
    }

    @Test
    public void testLookAwayDuringDelay() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 100);
        focus.update(B, 100 + DELAY_TICKS - 1);
        assertEquals(0, focus.getFocus(A, 100 + DELAY_TICKS + FADE_TICKS), EPSILON);
        assertEquals(0, focus.getFadeCount());
    }

    @Test
    public void testLookAwayDuringFadeIn() {
        BatteryFocus focus = new BatteryFocus();
        focus.update(A, 100);
        double leave = 100 + DELAY_TICKS + FADE_TICKS * 0.4;
        float before = focus.getFocus(A, leave);
        focus.update(null, leave);
        assertEquals(0.4F, before, EPSILON);
        assertEquals(before, focus.getFocus(A, leave), EPSILON);
        assertEquals(0.2F, focus.getFocus(A, leave + FADE_TICKS * 0.2), EPSILON);
        assertEquals(0, focus.getFocus(A, leave + FADE_TICKS * 0.4), EPSILON);
    }

    @Test
    public void testLookBackDuringFadeOut() {
        BatteryFocus focus = focused(A, 200);
        focus.update(null, 200);
        double back = 200 + FADE_TICKS * 0.3;
        float before = focus.getFocus(A, back);
        focus.update(A, back);
        // It continues from where it was, without waiting
        assertEquals(0.7F, before, EPSILON);
        assertEquals(before, focus.getFocus(A, back), EPSILON);
        assertEquals(0.9F, focus.getFocus(A, back + FADE_TICKS * 0.2), EPSILON);
        assertEquals(1, focus.getFocus(A, back + FADE_TICKS * 0.3), EPSILON);
        assertEquals(0, focus.getFadeCount());
    }

    @Test
    public void testLookBackAfterFadeOut() {
        BatteryFocus focus = focused(A, 200);
        focus.update(null, 200);
        focus.update(A, 200 + FADE_TICKS);
        assertEquals(0, focus.getFocus(A, 200 + FADE_TICKS + DELAY_TICKS), EPSILON);
        assertEquals(0.5F, focus.getFocus(A, 200 + FADE_TICKS + DELAY_TICKS + FADE_TICKS / 2F), EPSILON);
    }

    @Test
    public void testSwitch() {
        BatteryFocus focus = focused(A, 200);
        focus.update(B, 200);
        assertEquals(0.5F, focus.getFocus(A, 200 + FADE_TICKS / 2F), EPSILON);
        assertEquals(0, focus.getFocus(B, 200 + DELAY_TICKS), EPSILON);
        assertEquals(1, focus.getFocus(B, 200 + DELAY_TICKS + FADE_TICKS), EPSILON);
        assertEquals(0, focus.getFocus(A, 200 + DELAY_TICKS + FADE_TICKS), EPSILON);
    }

    @Test
    public void testSeveralFades() {
        BatteryFocus focus = focused(A, 200);
        focus.update(B, 200);
        double away = 200 + DELAY_TICKS + FADE_TICKS * 0.2;
        focus.update(null, away);
        assertEquals(2, focus.getFadeCount());
        assertEquals(1 - (DELAY_TICKS + FADE_TICKS * 0.2F) / FADE_TICKS, focus.getFocus(A, away), EPSILON);
        assertEquals(0.2F, focus.getFocus(B, away), EPSILON);
        assertEquals(0.1F, focus.getFocus(B, away + FADE_TICKS * 0.1), EPSILON);
        focus.update(null, away + FADE_TICKS * 0.2);
        assertEquals(0, focus.getFadeCount());
    }

    @Test
    public void testFadesAreRemoved() {
        BatteryFocus focus = focused(A, 200);
        focus.update(null, 200);
        assertEquals(1, focus.getFadeCount());
        focus.update(null, 200 + FADE_TICKS);
        assertEquals(0, focus.getFadeCount());
    }

}
