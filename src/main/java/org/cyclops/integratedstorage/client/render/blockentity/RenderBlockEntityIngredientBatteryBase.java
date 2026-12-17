package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import org.cyclops.integrateddynamics.client.render.blockentity.RenderBlockEntityFillLevelBase;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.joml.Matrix4f;

/**
 * Base renderer for the contents of batteries, which are only shown within the window of their side faces.
 * @author rubensworks
 */
public abstract class RenderBlockEntityIngredientBatteryBase extends RenderBlockEntityFillLevelBase<BlockEntityIngredientBattery> {

    // Contents are rendered just in front of the faces, and overlays in front of the contents
    public static final float OFFSET_CONTENTS = 0.001F;
    public static final float OFFSET_OVERLAY = 0.002F;

    /**
     * @return The window in the side faces.
     */
    protected abstract BatteryWindow getWindow();

    @Override
    protected float getFillFraction(BlockEntityIngredientBattery battery) {
        return (float) battery.getContentSummary().getFill(battery.getCapacity());
    }

    @Override
    protected float getFillHeightMin() {
        return getWindow().getMinY();
    }

    @Override
    protected float getFillHeightMax() {
        return getWindow().getMaxY();
    }

    /**
     * @param battery The battery.
     * @param side A face.
     * @param color An ARGB color.
     * @return The color, shaded like the face of the block model.
     */
    protected int getShadedColor(BlockEntityIngredientBattery battery, Direction side, int color) {
        float shade = battery.getLevel() == null ? 1F : battery.getLevel().getShade(side, true);
        return FastColor.ARGB32.color(FastColor.ARGB32.alpha(color),
                (int) (FastColor.ARGB32.red(color) * shade),
                (int) (FastColor.ARGB32.green(color) * shade),
                (int) (FastColor.ARGB32.blue(color) * shade));
    }

    /**
     * Render a band of a sprite within the window of a side face, from one height to another.
     * The band shows the part of the sprite at the same position, so that stacked bands combine into one sprite.
     * @param poseStack The pose stack.
     * @param buffer The buffer source.
     * @param side A horizontal face.
     * @param window The window in the face.
     * @param minY The bottom of the band, as a fraction of the block height.
     * @param maxY The top of the band, as a fraction of the block height.
     * @param offset The distance in front of the face.
     * @param sprite The sprite to render.
     * @param color The ARGB color with which the sprite is tinted.
     * @param light The packed light value.
     */
    public static void renderWindowBand(PoseStack poseStack, MultiBufferSource buffer, Direction side, BatteryWindow window,
                                        float minY, float maxY, float offset, TextureAtlasSprite sprite, int color, int light) {
        VertexConsumer vb = buffer.getBuffer(RenderType.text(sprite.atlasLocation()));
        Matrix4f matrix = poseStack.last().pose();
        for (BatteryWindow.Span span : window.spans()) {
            float y0 = Math.max(minY, span.getMinY());
            float y1 = Math.min(maxY, span.getMaxY());
            if (y1 > y0) {
                renderQuad(vb, matrix, side, span.getMinX(), span.getMaxX(), y0, y1, offset, sprite, color, light);
            }
        }
    }

    /**
     * Render a rectangle of a sprite on a side face, at the same position in the sprite.
     * @param vb The vertex consumer.
     * @param matrix The pose.
     * @param side A horizontal face.
     * @param x0 The left, as a fraction of the face width as seen from outside the block.
     * @param x1 The right.
     * @param y0 The bottom, as a fraction of the block height.
     * @param y1 The top.
     * @param offset The distance in front of the face.
     * @param sprite The sprite to render.
     * @param color The ARGB color with which the sprite is tinted.
     * @param light The packed light value.
     */
    public static void renderQuad(VertexConsumer vb, Matrix4f matrix, Direction side, float x0, float x1, float y0, float y1,
                                  float offset, TextureAtlasSprite sprite, int color, int light) {
        float u0 = sprite.getU(x0);
        float u1 = sprite.getU(x1);
        float vTop = sprite.getV(1 - y1);
        float vBottom = sprite.getV(1 - y0);
        // Counter-clockwise as seen from outside the block
        addVertex(vb, matrix, side, x0, y0, offset).setColor(color).setUv(u0, vBottom).setLight(light);
        addVertex(vb, matrix, side, x1, y0, offset).setColor(color).setUv(u1, vBottom).setLight(light);
        addVertex(vb, matrix, side, x1, y1, offset).setColor(color).setUv(u1, vTop).setLight(light);
        addVertex(vb, matrix, side, x0, y1, offset).setColor(color).setUv(u0, vTop).setLight(light);
    }

    private static VertexConsumer addVertex(VertexConsumer vb, Matrix4f matrix, Direction side, float x, float y, float offset) {
        return switch (side) {
            case NORTH -> vb.addVertex(matrix, 1 - x, y, -offset);
            case SOUTH -> vb.addVertex(matrix, x, y, 1 + offset);
            case WEST -> vb.addVertex(matrix, -offset, y, x);
            case EAST -> vb.addVertex(matrix, 1 + offset, y, 1 - x);
            default -> throw new IllegalArgumentException("Windows are only in side faces, not in " + side);
        };
    }

}
