package org.cyclops.integratedstorage.client.render.blockentity;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.cyclops.cyclopscore.helper.IModHelpers;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Renders the fill level of an item battery in the color of its largest item type,
 * and the icons of its largest item types, in the window of its side faces.
 * The icons of the battery that the player looks at slowly float around their place.
 * The layout of icons is kept until the summary is replaced.
 * Creative batteries only show the icons, in front of their own window.
 * @author rubensworks
 */
public class RenderBlockEntityItemBattery extends RenderBlockEntityIngredientBatteryBase<RenderBlockEntityItemBattery.RenderState> {

    // The window in the side texture, without its corners
    public static final BatteryWindow WINDOW = new BatteryWindow(List.of(
            new BatteryWindow.Span(3, 4, 5, 11),
            new BatteryWindow.Span(4, 12, 4, 12),
            new BatteryWindow.Span(12, 13, 5, 11)
    ));
    public static final Identifier TEXTURE_FILL = Identifier.fromNamespaceAndPath(Reference.MOD_ID, "block/item_battery_fill");
    // The inner shadow of the window, which stays visible in front of the contents
    public static final Identifier TEXTURE_SHADE = Identifier.fromNamespaceAndPath(Reference.MOD_ID, "block/item_battery_shade");
    public static final int MAX_ICONS = 4;
    private static final float WINDOW_X = WINDOW.getMinX();
    private static final float WINDOW_WIDTH = WINDOW.getMaxX() - WINDOW_X;
    private static final float WINDOW_HEIGHT = WINDOW.getMaxY() - WINDOW.getMinY();
    // One pixel, so that small amounts remain visible
    public static final float MIN_BAND_HEIGHT = 1F / BatteryWindow.TEXTURE_SIZE;
    // Icons are placed in the filled part of the window, which is at least this high so that the icons remain visible
    public static final float MIN_ICONS_HEIGHT = 5F / BatteryWindow.TEXTURE_SIZE;
    public static final float MIN_ICON_SIZE = 2F / BatteryWindow.TEXTURE_SIZE;
    // The fill is darker than the largest item type, so that its icon stands out
    public static final int COLOR_FILL_DIM = 0xFFB0B0B0;
    public static final float OFFSET_ICONS = 0.002F;
    public static final float OFFSET_SHADE = 0.003F;
    // The depth to which item models are flattened onto the face
    public static final float ICON_DEPTH = 0.0005F;

    private final ItemModelResolver itemModelResolver;
    private final Map<ContentSummary, Layout> layouts = new MapMaker().weakKeys().makeMap();
    // Only used on the main thread
    private final Matrix4f facePose = new Matrix4f();
    private final Matrix3f faceNormal = new Matrix3f();
    private final Matrix4f iconPose = new Matrix4f();

    public RenderBlockEntityItemBattery(BlockEntityRendererProvider.Context context) {
        super(WINDOW);
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public RenderState createRenderState() {
        return new RenderState();
    }

    @SuppressWarnings("unchecked")
    protected List<ContentSummary.Entry<ItemStack>> getEntries(ContentSummary summary) {
        return (List<ContentSummary.Entry<ItemStack>>) (List<?>) summary.top().entries();
    }

    @Override
    protected TextureAtlasSprite getSprite(RenderState state, Direction side) {
        return getSprite(TEXTURE_FILL);
    }

    protected TextureAtlasSprite getSprite(Identifier texture) {
        return IModHelpers.get().getRenderHelpers().getBlockTextureGetter().apply(texture);
    }

    @Override
    protected int getColor(RenderState state, Direction side) {
        return getShadedColor(state, side, state.fillColor);
    }

    /**
     * @param entries The top entries of a battery.
     * @return The color of the fill, after the largest entry.
     */
    protected int getColor(List<ContentSummary.Entry<ItemStack>> entries) {
        if (entries.isEmpty()) {
            return COLOR_WHITE;
        }
        return BatteryColors.multiply(ItemColorCache.getInstance().getColor(entries.getFirst().prototype()), COLOR_FILL_DIM);
    }

    /**
     * @param entries The top entries of a battery.
     * @param minY The bottom of the area, as a fraction of the block height.
     * @param height The height of the area.
     * @return The icons of the largest entries, placed in the area.
     */
    protected List<IconLayout.Icon> getIcons(List<ContentSummary.Entry<ItemStack>> entries, float minY, float height) {
        int count = Math.min(MAX_ICONS, entries.size());
        long[] quantities = new long[count];
        for (int i = 0; i < count; i++) {
            quantities[i] = entries.get(i).quantity();
        }
        return IconLayout.layout(quantities, count, WINDOW_X, minY, WINDOW_WIDTH, height, MIN_ICON_SIZE);
    }

    /**
     * @param summary The summary of the contents.
     * @param fill How full the battery is, above 0.
     * @param creative If a creative battery.
     * @return The layout of the contents, which is kept for as long as the summary and settings stay the same.
     */
    protected Layout getLayout(ContentSummary summary, float fill, boolean creative) {
        // Creative batteries are never full or empty, so they show their own window instead of a fill level
        boolean renderFill = GeneralConfig.itemBatteryRenderFill && !creative;
        boolean renderIcons = GeneralConfig.itemBatteryRenderIcons;
        Layout layout = layouts.get(summary);
        if (layout != null && layout.fill == fill && layout.renderFill == renderFill && layout.renderIcons == renderIcons) {
            return layout;
        }
        List<ContentSummary.Entry<ItemStack>> entries = getEntries(summary);
        // Batteries with a few items show at least one pixel of them
        float minY = getFillHeightMin();
        float bandHeight = Math.max(MIN_BAND_HEIGHT, getFillHeight(fill) - minY);
        float iconsHeight = Math.min(WINDOW_HEIGHT, Math.max(MIN_ICONS_HEIGHT, bandHeight));
        List<IconLayout.Icon> icons = renderIcons ? getIcons(entries, minY, iconsHeight) : List.of();
        float maxY = minY + (icons.isEmpty() ? bandHeight : Math.max(bandHeight, iconsHeight));
        ItemStack[] stacks = new ItemStack[icons.size()];
        for (int i = 0; i < stacks.length; i++) {
            stacks[i] = entries.get(icons.get(i).index()).prototype();
        }
        layout = new Layout(fill, renderFill, renderIcons, minY, bandHeight, maxY, icons.toArray(IconLayout.Icon[]::new), stacks);
        layouts.put(summary, layout);
        return layout;
    }

    @Override
    protected void extractContents(@Nullable Level level, RenderState state, float partialTicks) {
        if (state.fillFraction <= 0) {
            return;
        }
        Layout layout = getLayout(state.summary, state.fillFraction, state.creative);
        if (!layout.renderFill && layout.icons.length == 0) {
            return;
        }
        state.layout = layout;
        state.fillColor = layout.renderFill ? getColor(getEntries(state.summary)) : COLOR_WHITE;
        state.fillSprite = getSprite(TEXTURE_FILL);
        state.shadeSprite = getSprite(TEXTURE_SHADE);
        state.icons = new ItemStackRenderState[layout.icons.length];
        for (int i = 0; i < layout.icons.length; i++) {
            ItemStackRenderState icon = new ItemStackRenderState();
            itemModelResolver.updateForTopItem(icon, layout.stacks[i], ItemDisplayContext.GUI, level, null, 0);
            state.icons[i] = icon;
        }
        if (GeneralConfig.itemBatteryIconDrift && state.placed && level != null) {
            state.time = level.getGameTime();
            state.partialTicks = partialTicks;
            state.focus = BatteryFocus.getInstance().getFocus(state.blockPos, state.time + (double) partialTicks);
        }
    }

    @Override
    public boolean isAnimated(RenderState state) {
        for (ItemStackRenderState icon : state.icons) {
            if (icon.isAnimated()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void submitContents(RenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int itemLight) {
        Layout layout = state.layout;
        if (layout == null || state.fillSprite == null || state.shadeSprite == null) {
            return;
        }
        for (Direction side : state.sides) {
            int sideLight = getLight(state, side, itemLight);
            if (layout.renderFill) {
                renderWindowBand(poseStack, submitNodeCollector, getRenderType(state, state.fillSprite), side, WINDOW, layout.minY,
                        layout.minY + layout.bandHeight, OFFSET_CONTENTS, state.fillSprite, getColor(state, side), sideLight);
            }
            if (state.icons.length > 0) {
                submitIcons(state, poseStack, submitNodeCollector, side, layout, sideLight);
            }
            renderWindowBand(poseStack, submitNodeCollector, getRenderType(state, state.shadeSprite), side, WINDOW, layout.minY, layout.maxY,
                    OFFSET_SHADE, state.shadeSprite, COLOR_WHITE, sideLight);
        }
    }

    protected void submitIcons(RenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, Direction side,
                               Layout layout, int light) {
        float scale = IconDrift.getScale(state.focus);

        // Move to the face, where x is the face width as seen from outside, y the block height, and z the distance in front
        float angle = (float) Math.toRadians(-side.toYRot());
        facePose.set(poseStack.last().pose()).translate(0.5F, 0, 0.5F).rotateY(angle).translate(-0.5F, 0, 0.5F + OFFSET_ICONS);
        faceNormal.set(poseStack.last().normal()).rotateY(angle);
        for (int i = 0; i < layout.icons.length; i++) {
            IconLayout.Icon icon = layout.icons[i];
            float size = icon.size() * scale;
            // Flatten the model, but keep its normals, so that the sides of blocks are lit differently
            iconPose.set(facePose)
                    .translate(icon.x() + icon.size() * (0.5F + IconDrift.getOffsetX(icon.index(), state.time, state.partialTicks, state.focus)),
                            icon.y() + icon.size() * (0.5F + IconDrift.getOffsetY(icon.index(), state.time, state.partialTicks, state.focus)), 0)
                    .scale(size, size, size * ICON_DEPTH);
            poseStack.pushPose();
            poseStack.last().pose().set(iconPose);
            poseStack.last().normal().set(faceNormal);
            state.icons[i].submit(poseStack, submitNodeCollector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    public static class RenderState extends RenderBlockEntityIngredientBatteryBase.RenderState {
        @Nullable
        public Layout layout;
        public int fillColor = COLOR_WHITE;
        @Nullable
        public TextureAtlasSprite fillSprite;
        @Nullable
        public TextureAtlasSprite shadeSprite;
        public ItemStackRenderState[] icons = new ItemStackRenderState[0];
        // The drift of icons
        public long time;
        public float partialTicks;
        public float focus;
    }

    /**
     * The placement of the contents of a summary.
     */
    protected static final class Layout {

        private final float fill;
        private final boolean renderFill;
        private final boolean renderIcons;
        private final float minY;
        private final float bandHeight;
        private final float maxY;
        private final IconLayout.Icon[] icons;
        private final ItemStack[] stacks;

        Layout(float fill, boolean renderFill, boolean renderIcons, float minY, float bandHeight, float maxY,
               IconLayout.Icon[] icons, ItemStack[] stacks) {
            this.fill = fill;
            this.renderFill = renderFill;
            this.renderIcons = renderIcons;
            this.minY = minY;
            this.bandHeight = bandHeight;
            this.maxY = maxY;
            this.icons = icons;
            this.stacks = stacks;
        }

    }

}
