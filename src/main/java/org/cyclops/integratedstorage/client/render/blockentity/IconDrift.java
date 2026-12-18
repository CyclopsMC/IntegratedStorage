package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.util.Mth;

/**
 * Moves icons slowly around their place, so that they seem to float in the battery.
 * Icons shrink a little while they move, so that they stay within their own place.
 * All sizes are fractions of the size of an icon, so that icons keep their relative size and motion.
 * @author rubensworks
 */
public final class IconDrift {

    public static final float SHRINK = 0.1F;
    public static final float AMPLITUDE = SHRINK / 2;
    // Different periods for both directions, so that icons do not move along a line
    public static final int PERIOD_X = 70;
    public static final int PERIOD_Y = 50;
    // Spreads the phases of icons, so that they move independently
    private static final float PHASE_STEP = 0.618034F;

    private IconDrift() {

    }

    /**
     * @param t A value from 0 to 1.
     * @return The value, eased in and out.
     */
    public static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float wave(long time, float partialTicks, int period, float phase) {
        return Mth.sin((float) (2 * Math.PI * (((time % period) + partialTicks) / period + phase)));
    }

    /**
     * @param focus How much the player focuses on the battery, from 0 to 1.
     * @return The size of icons.
     */
    public static float getScale(float focus) {
        return 1 - SHRINK * ease(focus);
    }

    /**
     * @param index The index of an icon.
     * @param time The game time.
     * @param partialTicks The fraction of the current tick.
     * @param focus How much the player focuses on the battery, from 0 to 1.
     * @return How far the center of the icon moves to the right.
     */
    public static float getOffsetX(int index, long time, float partialTicks, float focus) {
        return AMPLITUDE * ease(focus) * wave(time, partialTicks, PERIOD_X, index * PHASE_STEP);
    }

    /**
     * @param index The index of an icon.
     * @param time The game time.
     * @param partialTicks The fraction of the current tick.
     * @param focus How much the player focuses on the battery, from 0 to 1.
     * @return How far the center of the icon moves up.
     */
    public static float getOffsetY(int index, long time, float partialTicks, float focus) {
        return AMPLITUDE * ease(focus) * wave(time, partialTicks, PERIOD_Y, index * PHASE_STEP * 2 + 0.25F);
    }

}
