package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import org.cyclops.integrateddynamics.client.render.blockentity.RenderBlockEntityFillLevelBase;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;

import javax.annotation.Nullable;

/**
 * Base renderer for the contents of batteries, which are only shown within the window of their side faces.
 * Battery items are rendered by {@link ItemStackBlockEntityIngredientBatteryRender} with the same renderer.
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

    /**
     * @param fill How full the battery is, between 0 and 1.
     * @return The height of the fill level, as a fraction of the block height.
     */
    protected float getFillHeight(float fill) {
        return getFillHeightMin() + Math.min(1F, fill) * (getFillHeightMax() - getFillHeightMin());
    }

    @Override
    public void render(BlockEntityIngredientBattery battery, float partialTicks, PoseStack poseStack, MultiBufferSource buffer,
                       int combinedLight, int combinedOverlay) {
        renderContents(battery, new Contents(battery.getContentSummary(), getFillFraction(battery), battery.isCreative()),
                partialTicks, poseStack, buffer, combinedLight);
    }

    /**
     * Render the contents of a placed battery or of a battery item, in a block space of one by one.
     * @param battery The placed battery, or null for an item.
     * @param contents The contents of the battery.
     * @param partialTicks The partial ticks.
     * @param poseStack The pose stack.
     * @param buffer The buffer source.
     * @param light The packed light value, which is only used for items, as placed batteries use the light in front of each face.
     */
    public abstract void renderContents(@Nullable BlockEntityIngredientBattery battery, Contents contents, float partialTicks,
                                        PoseStack poseStack, MultiBufferSource buffer, int light);

    /**
     * @param battery The placed battery, or null for an item.
     * @param side A face.
     * @param light The packed light value of items.
     * @return The packed light value of the face.
     */
    protected int getLight(@Nullable BlockEntityIngredientBattery battery, Direction side, int light) {
        return battery == null ? light : getLight(battery, side);
    }

    /**
     * Placed batteries are shaded like the faces of their block, while items are lit by their normals,
     * as their faces can point anywhere.
     * @param battery The placed battery, or null for an item.
     * @param sprite The sprite to render.
     * @return The render type of the contents.
     */
    protected RenderType getRenderType(@Nullable BlockEntityIngredientBattery battery, TextureAtlasSprite sprite) {
        return battery == null ? RenderType.entityTranslucentCull(sprite.atlasLocation()) : RenderType.text(sprite.atlasLocation());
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
     * @param battery The placed battery, or null for an item.
     * @param side A face.
     * @param color An ARGB color.
     * @return The color, shaded like the face of the block model.
     */
    protected int getShadedColor(@Nullable BlockEntityIngredientBattery battery, Direction side, int color) {
        float shade = battery == null || battery.getLevel() == null ? 1F : battery.getLevel().getShade(side, true);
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
     * @param renderType The render type.
     * @param side A horizontal face.
     * @param window The window in the face.
     * @param minY The bottom of the band, as a fraction of the block height.
     * @param maxY The top of the band, as a fraction of the block height.
     * @param offset The distance in front of the face.
     * @param sprite The sprite to render.
     * @param color The ARGB color with which the sprite is tinted.
     * @param light The packed light value.
     */
    public static void renderWindowBand(PoseStack poseStack, MultiBufferSource buffer, RenderType renderType, Direction side,
                                        BatteryWindow window, float minY, float maxY, float offset, TextureAtlasSprite sprite,
                                        int color, int light) {
        VertexConsumer vb = buffer.getBuffer(renderType);
        PoseStack.Pose pose = poseStack.last();
        for (BatteryWindow.Span span : window.spans()) {
            float y0 = Math.max(minY, span.getMinY());
            float y1 = Math.min(maxY, span.getMaxY());
            if (y1 > y0) {
                renderQuad(vb, pose, side, span.getMinX(), span.getMaxX(), y0, y1, offset, sprite, color, light);
            }
        }
    }

    /**
     * Render a rectangle of a sprite on a side face, at the same position in the sprite.
     * @param vb The vertex consumer.
     * @param pose The pose.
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
    public static void renderQuad(VertexConsumer vb, PoseStack.Pose pose, Direction side, float x0, float x1, float y0, float y1,
                                  float offset, TextureAtlasSprite sprite, int color, int light) {
        float u0 = sprite.getU(x0);
        float u1 = sprite.getU(x1);
        float vTop = sprite.getV(1 - y1);
        float vBottom = sprite.getV(1 - y0);
        // Counter-clockwise as seen from outside the block
        addVertex(vb, pose, side, x0, y0, offset, color, u0, vBottom, light);
        addVertex(vb, pose, side, x1, y0, offset, color, u1, vBottom, light);
        addVertex(vb, pose, side, x1, y1, offset, color, u1, vTop, light);
        addVertex(vb, pose, side, x0, y1, offset, color, u0, vTop, light);
    }

    // The overlay and normal are only used by render types that have them
    private static void addVertex(VertexConsumer vb, PoseStack.Pose pose, Direction side, float x, float y, float offset,
                                  int color, float u, float v, int light) {
        switch (side) {
            case NORTH -> vb.addVertex(pose, 1 - x, y, -offset);
            case SOUTH -> vb.addVertex(pose, x, y, 1 + offset);
            case WEST -> vb.addVertex(pose, -offset, y, x);
            case EAST -> vb.addVertex(pose, 1 + offset, y, 1 - x);
            default -> throw new IllegalArgumentException("Windows are only in side faces, not in " + side);
        }
        vb.setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
    }

    /**
     * The contents of a battery to render.
     * @param summary The summary of the contents.
     * @param fill How full the battery is, between 0 and 1.
     * @param creative If a creative battery.
     */
    public record Contents(ContentSummary summary, float fill, boolean creative) {

    }

}
