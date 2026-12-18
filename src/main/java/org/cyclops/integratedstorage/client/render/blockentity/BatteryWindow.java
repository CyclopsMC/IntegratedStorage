package org.cyclops.integratedstorage.client.render.blockentity;

import java.util.List;

/**
 * The window in the side texture of a battery, through which its contents are rendered.
 * @param spans Rectangles of texture pixels that together form the window.
 * @author rubensworks
 */
public record BatteryWindow(List<Span> spans) {

    public static final int TEXTURE_SIZE = 16;

    public BatteryWindow {
        if (spans.isEmpty()) {
            throw new IllegalArgumentException("A window needs at least one span");
        }
        spans = List.copyOf(spans);
    }

    /**
     * @return The height of the bottom of the window, as a fraction of the block height.
     */
    public float getMinY() {
        return (float) spans.stream().mapToDouble(Span::getMinY).min().orElseThrow();
    }

    /**
     * @return The height of the top of the window, as a fraction of the block height.
     */
    public float getMaxY() {
        return (float) spans.stream().mapToDouble(Span::getMaxY).max().orElseThrow();
    }

    /**
     * @return The left of the window, as a fraction of the face width as seen from outside the block.
     */
    public float getMinX() {
        return (float) spans.stream().mapToDouble(Span::getMinX).min().orElseThrow();
    }

    /**
     * @return The right of the window, as a fraction of the face width as seen from outside the block.
     */
    public float getMaxX() {
        return (float) spans.stream().mapToDouble(Span::getMaxX).max().orElseThrow();
    }

    /**
     * A rectangle of texture pixels, where y goes down from the top of the texture.
     * @param top The first row.
     * @param bottom The row below the last row.
     * @param left The first column, from the left as seen from outside the block.
     * @param right The column after the last column.
     */
    public record Span(int top, int bottom, int left, int right) {

        public Span {
            if (top < 0 || bottom > TEXTURE_SIZE || top >= bottom || left < 0 || right > TEXTURE_SIZE || left >= right) {
                throw new IllegalArgumentException("Invalid span " + top + ".." + bottom + " x " + left + ".." + right);
            }
        }

        public float getMinX() {
            return (float) left / TEXTURE_SIZE;
        }

        public float getMaxX() {
            return (float) right / TEXTURE_SIZE;
        }

        public float getMinY() {
            return (float) (TEXTURE_SIZE - bottom) / TEXTURE_SIZE;
        }

        public float getMaxY() {
            return (float) (TEXTURE_SIZE - top) / TEXTURE_SIZE;
        }

    }

}
