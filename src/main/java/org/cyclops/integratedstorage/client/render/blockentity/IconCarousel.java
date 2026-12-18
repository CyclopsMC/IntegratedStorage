package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.util.Mth;

/**
 * A carousel that shows icons one after another on the faces of a turning drum,
 * whose axis is horizontal and parallel to the face it is shown on.
 * @author rubensworks
 */
public final class IconCarousel {

    public static final int FACES = 6;
    // The angle between two faces of the drum
    public static final float STEP = (float) (2 * Math.PI / FACES);
    public static final int HOLD_TICKS = 40;
    public static final int TURN_TICKS = 12;
    public static final int PERIOD_TICKS = HOLD_TICKS + TURN_TICKS;

    private IconCarousel() {

    }

    /**
     * The drum shows each icon for a while, and then turns to the next one.
     * @param ticks The time in ticks.
     * @param partialTicks The fraction of the current tick.
     * @param count The number of icons on the drum.
     * @return The index of the icon in front, with a fraction while turning to the next one.
     */
    public static float getPosition(long ticks, float partialTicks, int count) {
        if (count <= 1) {
            return 0;
        }
        long turns = Math.floorDiv(ticks, PERIOD_TICKS);
        return Math.floorMod(turns, count) + ease(Mth.clamp((Math.floorMod(ticks, PERIOD_TICKS) + partialTicks - HOLD_TICKS) / TURN_TICKS, 0, 1));
    }

    /**
     * @param t A fraction of a movement, from 0 to 1.
     * @return The fraction of the distance, which starts and ends slowly.
     */
    public static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    /**
     * @param index The index of an icon.
     * @param position The position of the drum.
     * @param count The number of icons on the drum.
     * @return The number of faces between the icon and the front of the drum, at least -count/2 and less than count/2.
     *         Icons below the front have a negative offset.
     */
    public static float getOffset(int index, float position, int count) {
        float offset = index - position;
        return offset - count * (float) Math.floor((offset + count / 2F) / count);
    }

    /**
     * @param offset The offset of an icon from the front of the drum.
     * @param count The number of icons on the drum.
     * @return If the icon faces the viewer.
     */
    public static boolean isVisible(float offset, int count) {
        // With two icons, the one that is not in front would be shown both above and below it
        return Math.abs(offset * STEP) < Math.PI / 2 - 1e-3 && (count > 2 || Math.abs(offset) < 1);
    }

    /**
     * @param height The height of the window in which the drum is shown.
     * @return The size of the faces of the largest drum that fits in the window while turning.
     */
    public static float getFaceSize(float height) {
        return height * (float) Math.sin(STEP / 2);
    }

    /**
     * @param faceSize The size of the faces of a drum.
     * @return The distance between the axis of the drum and the middle of its faces.
     */
    public static float getApothem(float faceSize) {
        return faceSize / 2 / (float) Math.tan(STEP / 2);
    }

}
