package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.util.ARGB;

/**
 * Color computations for the contents of batteries.
 * @author rubensworks
 */
public final class BatteryColors {

    public static final int WHITE = 0xFFFFFFFF;

    private BatteryColors() {

    }

    /**
     * @param pixels ARGB pixels.
     * @return The opaque ARGB average of the pixels, weighted by their alpha, or white if no pixel is visible.
     */
    public static int average(int[] pixels) {
        long alpha = 0;
        long red = 0;
        long green = 0;
        long blue = 0;
        for (int pixel : pixels) {
            int a = ARGB.alpha(pixel);
            alpha += a;
            red += (long) ARGB.red(pixel) * a;
            green += (long) ARGB.green(pixel) * a;
            blue += (long) ARGB.blue(pixel) * a;
        }
        if (alpha == 0) {
            return WHITE;
        }
        return ARGB.color(255, Math.round((float) red / alpha), Math.round((float) green / alpha), Math.round((float) blue / alpha));
    }

    /**
     * @param color An ARGB color.
     * @param tint An ARGB tint.
     * @return The opaque ARGB color multiplied by the tint.
     */
    public static int multiply(int color, int tint) {
        return ARGB.color(255,
                ARGB.red(color) * ARGB.red(tint) / 255,
                ARGB.green(color) * ARGB.green(tint) / 255,
                ARGB.blue(color) * ARGB.blue(tint) / 255);
    }

}
