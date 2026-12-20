package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.cyclops.integrateddynamics.client.render.blockentity.RenderBlockEntityFillLevelBase;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Base renderer for the contents of batteries, which are only shown within the window of their side faces.
 * Battery items are rendered by {@link ItemStackBlockEntityIngredientBatteryRender} with the same renderer.
 * Faces of placed batteries that cannot be seen are skipped.
 * @param <S> The render state type.
 * @author rubensworks
 */
public abstract class RenderBlockEntityIngredientBatteryBase<S extends RenderBlockEntityIngredientBatteryBase.RenderState>
        extends RenderBlockEntityFillLevelBase<BlockEntityIngredientBattery, S> {

    // Contents are rendered just in front of the faces, and overlays in front of the contents
    public static final float OFFSET_CONTENTS = 0.001F;
    public static final float OFFSET_OVERLAY = 0.002F;
    // The same order as Direction.Plane.HORIZONTAL
    protected static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    protected static final List<Direction> SIDES_LIST = List.of(SIDES);
    // Only used on the render thread
    private static final Vector3f POSITION = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();

    private final BatteryWindow window;
    private final float fillHeightMin;
    private final float fillHeightMax;
    // Only used on the main thread
    private final BlockPos.MutableBlockPos neighborPos = new BlockPos.MutableBlockPos();

    protected RenderBlockEntityIngredientBatteryBase(BatteryWindow window) {
        this.window = window;
        this.fillHeightMin = window.getMinY();
        this.fillHeightMax = window.getMaxY();
    }

    /**
     * @return The window in the side faces.
     */
    protected BatteryWindow getWindow() {
        return window;
    }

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
    public void extractRenderState(BlockEntityIngredientBattery battery, S state, float partialTicks, Vec3 cameraPosition,
                                   @Nullable ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(battery, state, breakProgress);
        state.placed = true;
        state.summary = battery.getContentSummary();
        state.fillFraction = getFillFraction(battery);
        state.creative = battery.isCreative();
        List<Direction> sides = new ArrayList<>(SIDES.length);
        if (state.fillFraction > 0) {
            Level level = battery.getLevel();
            for (Direction side : SIDES) {
                if (isSideVisible(battery, side, cameraPosition)) {
                    sides.add(side);
                    state.lights.put(side, getLight(battery, side));
                    state.shades[side.get2DDataValue()] = level instanceof BlockAndTintGetter tintGetter ? tintGetter.cardinalLighting().byFace(side) : 1F;
                }
            }
        }
        state.sides = sides;
        extractContents(battery.getLevel(), state, partialTicks);
    }

    /**
     * Fill a render state for a battery item, of which all sides are shown.
     * @param summary The summary of the contents.
     * @param fill How full the battery is, between 0 and 1.
     * @param creative If a creative battery.
     * @param level The level in which the item is rendered.
     * @return The render state.
     */
    public S createItemRenderState(ContentSummary summary, float fill, boolean creative, @Nullable Level level) {
        S state = createRenderState();
        state.placed = false;
        state.summary = summary;
        state.fillFraction = fill;
        state.creative = creative;
        state.sides = SIDES_LIST;
        extractContents(level, state, 0);
        return state;
    }

    /**
     * Fill the parts of the render state that are specific to the contents.
     * This is called on the main thread, after the common parts were filled.
     * @param level The level, which is null for items outside of a level.
     * @param state The render state.
     * @param partialTicks The partial ticks.
     */
    protected void extractContents(@Nullable Level level, S state, float partialTicks) {

    }

    /**
     * @param state A render state.
     * @return If the rendered contents change over time, so that cached renders of items must be redrawn every frame.
     */
    public boolean isAnimated(S state) {
        return false;
    }

    @Override
    public void submit(S state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera) {
        submitContents(state, poseStack, submitNodeCollector, 0);
    }

    /**
     * Render the contents of a placed battery or of a battery item, in a block space of one by one.
     * @param state The render state.
     * @param poseStack The pose stack.
     * @param submitNodeCollector The node collector.
     * @param itemLight The packed light value, which is only used for items, as placed batteries use the light in front of each face.
     */
    public abstract void submitContents(S state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int itemLight);

    /**
     * Like the faces of the block model, faces of placed batteries are hidden if they point away from the camera,
     * or if they are covered by their neighbour.
     * @param battery The placed battery.
     * @param side A horizontal face.
     * @param camera The camera position.
     * @return If the contents behind the face can be seen.
     */
    protected boolean isSideVisible(BlockEntityIngredientBattery battery, Direction side, Vec3 camera) {
        if (battery.getLevel() == null) {
            return true;
        }
        BlockPos pos = battery.getBlockPos();
        // The distance of the camera in front of the face
        double distance = switch (side) {
            case NORTH -> pos.getZ() - camera.z;
            case SOUTH -> camera.z - (pos.getZ() + 1);
            case WEST -> pos.getX() - camera.x;
            case EAST -> camera.x - (pos.getX() + 1);
            default -> 1;
        };
        if (distance <= 0) {
            return false;
        }
        return Block.shouldRenderFace(battery.getLevel(), pos, battery.getBlockState(),
                battery.getLevel().getBlockState(neighborPos.setWithOffset(pos, side)), side);
    }

    @Override
    protected int getLight(BlockEntityIngredientBattery battery, Direction side) {
        return LevelRenderer.getLightCoords(battery.getLevel(), neighborPos.setWithOffset(battery.getBlockPos(), side));
    }

    /**
     * @param state The render state.
     * @param side A face.
     * @param itemLight The packed light value of items.
     * @return The packed light value of the face.
     */
    protected int getLight(S state, Direction side, int itemLight) {
        return state.placed ? state.lights.get(side) : itemLight;
    }

    /**
     * Placed batteries are shaded like the faces of their block, while items are lit by their normals,
     * as their faces can point anywhere.
     * @param state The render state.
     * @param sprite The sprite to render.
     * @return The render type of the contents.
     */
    protected RenderType getRenderType(S state, TextureAtlasSprite sprite) {
        return state.placed ? RenderTypes.text(sprite.atlasLocation()) : RenderTypes.entityTranslucentCullItemTarget(sprite.atlasLocation());
    }

    @Override
    protected float getFillHeightMin() {
        return fillHeightMin;
    }

    @Override
    protected float getFillHeightMax() {
        return fillHeightMax;
    }

    /**
     * @param state The render state.
     * @param side A face.
     * @param color An ARGB color.
     * @return The color, shaded like the face of the block model.
     */
    protected int getShadedColor(S state, Direction side, int color) {
        float shade = state.placed ? state.shades[side.get2DDataValue()] : 1F;
        return ARGB.color(ARGB.alpha(color),
                (int) (ARGB.red(color) * shade),
                (int) (ARGB.green(color) * shade),
                (int) (ARGB.blue(color) * shade));
    }

    /**
     * Render a band of a sprite within the window of a side face, from one height to another.
     * The band shows the part of the sprite at the same position, so that stacked bands combine into one sprite.
     * @param poseStack The pose stack.
     * @param submitNodeCollector The node collector.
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
    public static void renderWindowBand(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, RenderType renderType, Direction side,
                                        BatteryWindow window, float minY, float maxY, float offset, TextureAtlasSprite sprite,
                                        int color, int light) {
        submitNodeCollector.submitCustomGeometry(poseStack, renderType, (pose, vb) -> {
            List<BatteryWindow.Span> spans = window.spans();
            for (int i = 0; i < spans.size(); i++) {
                BatteryWindow.Span span = spans.get(i);
                float y0 = Math.max(minY, span.getMinY());
                float y1 = Math.min(maxY, span.getMaxY());
                if (y1 > y0) {
                    renderQuad(vb, pose, side, span.getMinX(), span.getMaxX(), y0, y1, offset, sprite, color, light);
                }
            }
        });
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
        pose.transformNormal(side.getStepX(), side.getStepY(), side.getStepZ(), NORMAL);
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
            case NORTH -> pose.pose().transformPosition(1 - x, y, -offset, POSITION);
            case SOUTH -> pose.pose().transformPosition(x, y, 1 + offset, POSITION);
            case WEST -> pose.pose().transformPosition(-offset, y, x, POSITION);
            case EAST -> pose.pose().transformPosition(1 + offset, y, 1 - x, POSITION);
            default -> throw new IllegalArgumentException("Windows are only in side faces, not in " + side);
        }
        vb.addVertex(POSITION.x, POSITION.y, POSITION.z, color, u, v, OverlayTexture.NO_OVERLAY, light, NORMAL.x, NORMAL.y, NORMAL.z);
    }

    public static class RenderState extends RenderBlockEntityFillLevelBase.RenderState {
        public ContentSummary summary = ContentSummary.EMPTY;
        public boolean creative;
        // False for battery items
        public boolean placed;
        // Indexed by the 2D data value of the side
        public final float[] shades = {1F, 1F, 1F, 1F};
    }

}
