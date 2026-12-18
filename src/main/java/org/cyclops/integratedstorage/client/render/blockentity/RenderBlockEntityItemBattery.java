package org.cyclops.integratedstorage.client.render.blockentity;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.cyclops.cyclopscore.helper.IModHelpersNeoForge;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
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
 * Icons are rendered from {@link IconMesh}es where possible, and their layout is kept until the summary is replaced.
 * Creative batteries only show the icons, in front of their own window.
 * @author rubensworks
 */
public class RenderBlockEntityItemBattery extends RenderBlockEntityIngredientBatteryBase {

    // The window in the side texture, without its corners
    public static final BatteryWindow WINDOW = new BatteryWindow(List.of(
            new BatteryWindow.Span(3, 4, 5, 11),
            new BatteryWindow.Span(4, 12, 4, 12),
            new BatteryWindow.Span(12, 13, 5, 11)
    ));
    public static final ResourceLocation TEXTURE_FILL = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "block/item_battery_fill");
    // The inner shadow of the window, which stays visible in front of the contents
    public static final ResourceLocation TEXTURE_SHADE = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "block/item_battery_shade");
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

    private final ItemRenderer itemRenderer;
    private final Map<ContentSummary, Layout> layouts = new MapMaker().weakKeys().makeMap();
    private final Matrix4f facePose = new Matrix4f();
    private final Matrix3f faceNormal = new Matrix3f();
    private final Matrix4f iconPose = new Matrix4f();

    public RenderBlockEntityItemBattery(BlockEntityRendererProvider.Context context) {
        super(WINDOW);
        this.itemRenderer = context.getItemRenderer();
    }

    @SuppressWarnings("unchecked")
    protected List<ContentSummary.Entry<ItemStack>> getEntries(ContentSummary summary) {
        return (List<ContentSummary.Entry<ItemStack>>) (List<?>) summary.top().entries();
    }

    @Override
    protected TextureAtlasSprite getSprite(BlockEntityIngredientBattery battery, Direction side) {
        return getSprite(TEXTURE_FILL);
    }

    protected TextureAtlasSprite getSprite(ResourceLocation texture) {
        return IModHelpersNeoForge.get().getRenderHelpers().getBlockTextureGetter().apply(texture);
    }

    @Override
    protected int getColor(BlockEntityIngredientBattery battery, Direction side) {
        return getShadedColor(battery, side, getColor(getEntries(battery.getContentSummary())));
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
    public void renderContents(@Nullable BlockEntityIngredientBattery battery, ContentSummary summary, float fill, boolean creative,
                               float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int light) {
        if (fill <= 0) {
            return;
        }
        Layout layout = getLayout(summary, fill, creative);
        if (!layout.renderFill && layout.icons.length == 0) {
            return;
        }
        if (layout.icons.length > 0) {
            layout.updateMeshes(itemRenderer, battery == null ? null : battery.getLevel());
        }
        int color = layout.renderFill ? getColor(getEntries(summary)) : COLOR_WHITE;
        TextureAtlasSprite fillSprite = getSprite(TEXTURE_FILL);
        TextureAtlasSprite shade = getSprite(TEXTURE_SHADE);
        for (Direction side : SIDES) {
            if (!isSideVisible(battery, side)) {
                continue;
            }
            int sideLight = getLight(battery, side, light);
            if (layout.renderFill) {
                renderWindowBand(poseStack, buffer, getRenderType(battery, fillSprite), side, WINDOW, layout.minY,
                        layout.minY + layout.bandHeight, OFFSET_CONTENTS, fillSprite, getShadedColor(battery, side, color), sideLight);
            }
            if (layout.icons.length > 0) {
                renderIcons(battery, poseStack, buffer, side, layout, partialTicks, sideLight);
            }
            renderWindowBand(poseStack, buffer, getRenderType(battery, shade), side, WINDOW, layout.minY, layout.maxY, OFFSET_SHADE, shade,
                    COLOR_WHITE, sideLight);
        }
    }

    protected void renderIcons(@Nullable BlockEntityIngredientBattery battery, PoseStack poseStack, MultiBufferSource buffer, Direction side,
                               Layout layout, float partialTicks, int light) {
        long time = 0;
        float focus = 0;
        if (GeneralConfig.itemBatteryIconDrift && battery != null && battery.getLevel() != null) {
            time = battery.getLevel().getGameTime();
            focus = BatteryFocus.getInstance().getFocus(battery.getBlockPos(), time + (double) partialTicks);
        }
        float scale = IconDrift.getScale(focus);

        // Move to the face, where x is the face width as seen from outside, y the block height, and z the distance in front
        float angle = (float) Math.toRadians(-side.toYRot());
        facePose.set(poseStack.last().pose()).translate(0.5F, 0, 0.5F).rotateY(angle).translate(-0.5F, 0, 0.5F + OFFSET_ICONS);
        faceNormal.set(poseStack.last().normal()).rotateY(angle);
        for (int i = 0; i < layout.icons.length; i++) {
            IconLayout.Icon icon = layout.icons[i];
            float size = icon.size() * scale;
            // Flatten the model, but keep its normals, so that the sides of blocks are lit differently
            iconPose.set(facePose)
                    .translate(icon.x() + icon.size() * (0.5F + IconDrift.getOffsetX(icon.index(), time, partialTicks, focus)),
                            icon.y() + icon.size() * (0.5F + IconDrift.getOffsetY(icon.index(), time, partialTicks, focus)), 0)
                    .scale(size, size, size * ICON_DEPTH);
            IconMesh mesh = layout.meshes[i];
            if (mesh != null) {
                mesh.render(buffer, iconPose, faceNormal, light);
            } else {
                poseStack.pushPose();
                poseStack.last().pose().set(iconPose);
                poseStack.last().normal().set(faceNormal);
                itemRenderer.render(layout.stacks[i], ItemDisplayContext.GUI, false, poseStack, buffer, light, OverlayTexture.NO_OVERLAY,
                        layout.models[i]);
                poseStack.popPose();
            }
        }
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
        private final BakedModel[] models;
        // Null for items that are rendered through their model
        private final IconMesh[] meshes;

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
            this.models = new BakedModel[icons.length];
            this.meshes = new IconMesh[icons.length];
        }

        // Models are replaced by overrides, and when resources are reloaded
        void updateMeshes(ItemRenderer itemRenderer, @Nullable Level level) {
            for (int i = 0; i < stacks.length; i++) {
                BakedModel model = itemRenderer.getModel(stacks[i], level, null, 0);
                if (models[i] != model) {
                    models[i] = model;
                    meshes[i] = IconMeshCache.getInstance().get(itemRenderer, stacks[i], model);
                }
            }
        }

    }

}
