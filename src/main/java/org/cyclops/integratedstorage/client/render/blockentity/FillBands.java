package org.cyclops.integratedstorage.client.render.blockentity;

/**
 * Divides the fill height of a battery over stacked bands, one for each of its largest entries.
 * @author rubensworks
 */
public final class FillBands {

    private static final float[] NONE = new float[0];

    private FillBands() {
    }

    /**
     * Divide a height over bands, in proportion to their quantities, where each band is at least a minimum height.
     * If not all bands fit at the minimum height, the smallest ones are left out.
     * The heights always add up to the given height, so a single band can be lower than the minimum.
     * @param quantities The positive quantities of the bands, largest first.
     * @param height The total height.
     * @param minHeight The minimum height of a band.
     * @return The heights of the bands that are shown, in the same order.
     */
    public static float[] divide(long[] quantities, float height, float minHeight) {
        if (quantities.length == 0 || height <= 0) {
            return NONE;
        }
        int count = Math.max(1, Math.min(quantities.length, (int) (height / minHeight + 1e-4F)));
        float[] heights = new float[count];
        // The smallest bands are raised to the minimum one by one, taking height from the larger bands
        int raised = 0;
        while (true) {
            int free = count - raised;
            double total = 0;
            for (int i = 0; i < free; i++) {
                total += quantities[i];
            }
            float freeHeight = height - raised * minHeight;
            for (int i = 0; i < free; i++) {
                heights[i] = (float) (freeHeight * (quantities[i] / total));
            }
            if (free > 1 && heights[free - 1] < minHeight) {
                raised++;
            } else {
                break;
            }
        }
        for (int i = count - raised; i < count; i++) {
            heights[i] = minHeight;
        }
        return heights;
    }

}
