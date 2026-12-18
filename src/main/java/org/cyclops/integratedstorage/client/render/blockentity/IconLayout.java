package org.cyclops.integratedstorage.client.render.blockentity;

import java.util.ArrayList;
import java.util.List;

/**
 * Places icons in a rectangle, sized by their quantity.
 * @author rubensworks
 */
public final class IconLayout {

    private IconLayout() {

    }

    /**
     * Divide a rectangle into one cell per quantity, with an area that is proportional to it,
     * and place the largest square icon that fits in the middle of each cell.
     * The rectangle is split into two groups of consecutive quantities, which are split further in the same way.
     * Of all ways to split, the one with the largest total icon area is used,
     * so that the icons are as large as possible.
     * Earlier quantities are placed at the bottom or left.
     * @param quantities Non-negative quantities, in descending order.
     * @param count The number of quantities to place.
     * @param x The left of the rectangle.
     * @param y The bottom of the rectangle.
     * @param width The width of the rectangle.
     * @param height The height of the rectangle.
     * @param minSize The smallest size of an icon. Smaller icons are left out.
     * @return The icons, in the order of the quantities.
     */
    public static List<Icon> layout(long[] quantities, int count, float x, float y, float width, float height, float minSize) {
        List<Icon> icons = new ArrayList<>(count);
        if (count > 0 && sum(quantities, 0, count) > 0) {
            place(quantities, 0, count, x, y, width, height, minSize, icons);
        }
        return icons;
    }

    private static double sum(long[] quantities, int from, int to) {
        double sum = 0;
        for (int i = from; i < to; i++) {
            sum += quantities[i];
        }
        return sum;
    }

    private static float getIconSize(float width, float height, float minSize) {
        float size = Math.min(width, height);
        return size + 1e-4F >= minSize ? size : 0;
    }

    /**
     * @return The largest total icon area of the quantities from one index to another in a rectangle.
     */
    private static double score(long[] quantities, int from, int to, float width, float height, float minSize) {
        if (to - from == 1) {
            float size = getIconSize(width, height, minSize);
            return size * size;
        }
        double best = -1;
        double total = sum(quantities, from, to);
        for (int split = from + 1; split < to; split++) {
            float fraction = total <= 0 ? 0 : (float) (sum(quantities, from, split) / total);
            best = Math.max(best, score(quantities, from, split, width, height * fraction, minSize)
                    + score(quantities, split, to, width, height * (1 - fraction), minSize));
            best = Math.max(best, score(quantities, from, split, width * fraction, height, minSize)
                    + score(quantities, split, to, width * (1 - fraction), height, minSize));
        }
        return best;
    }

    private static void place(long[] quantities, int from, int to, float x, float y, float width, float height, float minSize,
                              List<Icon> icons) {
        if (to - from == 1) {
            float size = getIconSize(width, height, minSize);
            if (size > 0) {
                icons.add(new Icon(from, x + (width - size) / 2, y + (height - size) / 2, size));
            }
            return;
        }
        double best = -1;
        int bestSplit = from + 1;
        boolean bestHorizontal = true;
        double total = sum(quantities, from, to);
        for (int split = from + 1; split < to; split++) {
            float fraction = total <= 0 ? 0 : (float) (sum(quantities, from, split) / total);
            double horizontal = score(quantities, from, split, width, height * fraction, minSize)
                    + score(quantities, split, to, width, height * (1 - fraction), minSize);
            double vertical = score(quantities, from, split, width * fraction, height, minSize)
                    + score(quantities, split, to, width * (1 - fraction), height, minSize);
            if (horizontal > best) {
                best = horizontal;
                bestSplit = split;
                bestHorizontal = true;
            }
            if (vertical > best) {
                best = vertical;
                bestSplit = split;
                bestHorizontal = false;
            }
        }
        float fraction = total <= 0 ? 0 : (float) (sum(quantities, from, bestSplit) / total);
        if (bestHorizontal) {
            float firstHeight = height * fraction;
            place(quantities, from, bestSplit, x, y, width, firstHeight, minSize, icons);
            place(quantities, bestSplit, to, x, y + firstHeight, width, height - firstHeight, minSize, icons);
        } else {
            float firstWidth = width * fraction;
            place(quantities, from, bestSplit, x, y, firstWidth, height, minSize, icons);
            place(quantities, bestSplit, to, x + firstWidth, y, width - firstWidth, height, minSize, icons);
        }
    }

    /**
     * A placed icon.
     * @param index The index of its quantity.
     * @param x The left.
     * @param y The bottom.
     * @param size The width and height.
     */
    public record Icon(int index, float x, float y, float size) {

    }

}
