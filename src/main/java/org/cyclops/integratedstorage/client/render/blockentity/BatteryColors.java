package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.util.FastColor;

/**
 * Color computations for the contents of batteries.
 * @author rubensworks
 */
public final class BatteryColors {

    public static final int WHITE = 0xFFFFFFFF;

    private BatteryColors() {

    }

    /**
     * @param abgrPixels Pixels in the ABGR format of native images.
     * @return The opaque ARGB average of the pixels, weighted by their alpha, or white if no pixel is visible.
     */
    public static int average(int[] abgrPixels) {
        long alpha = 0;
        long red = 0;
        long green = 0;
        long blue = 0;
        for (int pixel : abgrPixels) {
            int a = FastColor.ABGR32.alpha(pixel);
            alpha += a;
            red += (long) FastColor.ABGR32.red(pixel) * a;
            green += (long) FastColor.ABGR32.green(pixel) * a;
            blue += (long) FastColor.ABGR32.blue(pixel) * a;
        }
        if (alpha == 0) {
            return WHITE;
        }
        return FastColor.ARGB32.color(255, Math.round((float) red / alpha), Math.round((float) green / alpha), Math.round((float) blue / alpha));
    }

    /**
     * @param colors ARGB colors.
     * @param weights The non-negative weight of each color.
     * @param count The number of colors to blend.
     * @return The opaque ARGB weighted average of the colors, or white if the weights are zero.
     */
    public static int blend(int[] colors, long[] weights, int count) {
        double total = 0;
        double red = 0;
        double green = 0;
        double blue = 0;
        for (int i = 0; i < count; i++) {
            double weight = weights[i];
            total += weight;
            red += FastColor.ARGB32.red(colors[i]) * weight;
            green += FastColor.ARGB32.green(colors[i]) * weight;
            blue += FastColor.ARGB32.blue(colors[i]) * weight;
        }
        if (total <= 0) {
            return WHITE;
        }
        return FastColor.ARGB32.color(255, (int) Math.round(red / total), (int) Math.round(green / total), (int) Math.round(blue / total));
    }

    /**
     * @param color An ARGB color.
     * @param tint An ARGB tint.
     * @return The opaque ARGB color multiplied by the tint.
     */
    public static int multiply(int color, int tint) {
        return FastColor.ARGB32.color(255,
                FastColor.ARGB32.red(color) * FastColor.ARGB32.red(tint) / 255,
                FastColor.ARGB32.green(color) * FastColor.ARGB32.green(tint) / 255,
                FastColor.ARGB32.blue(color) * FastColor.ARGB32.blue(tint) / 255);
    }

}
