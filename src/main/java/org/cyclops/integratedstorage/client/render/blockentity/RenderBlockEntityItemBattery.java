package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.helper.IModHelpersNeoForge;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Renders the fill level of an item battery in the color of its largest item type,
 * and the icons of its largest item types, at once or one after another, in the window of its side faces.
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

    public RenderBlockEntityItemBattery(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    protected BatteryWindow getWindow() {
        return WINDOW;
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

    @Override
    public void renderContents(@Nullable BlockEntityIngredientBattery battery, Contents contents, float partialTicks,
                               PoseStack poseStack, MultiBufferSource buffer, int light) {
        // Creative batteries are never full or empty, so they show their own window instead of a fill level
        boolean renderFill = GeneralConfig.itemBatteryRenderFill && !contents.creative();
        boolean renderIcons = GeneralConfig.itemBatteryRenderIcons;
        if (contents.fill() <= 0 || (!renderFill && !renderIcons)) {
            return;
        }
        List<ContentSummary.Entry<ItemStack>> entries = getEntries(contents.summary());
        // Batteries with a few items show at least one pixel of them
        float minY = getFillHeightMin();
        float bandHeight = Math.max(MIN_BAND_HEIGHT, getFillHeight(contents.fill()) - minY);
        float iconsHeight = Math.min(WINDOW_HEIGHT, Math.max(MIN_ICONS_HEIGHT, bandHeight));
        // Battery items do not turn
        boolean carousel = renderIcons && GeneralConfig.itemBatteryIconCarousel && !entries.isEmpty() && battery != null;
        List<IconLayout.Icon> icons = renderIcons && !carousel ? getIcons(entries, minY, iconsHeight) : List.of();
        if (!renderFill && !carousel && icons.isEmpty()) {
            return;
        }
        float maxY = minY + (carousel ? WINDOW_HEIGHT : icons.isEmpty() ? bandHeight : Math.max(bandHeight, iconsHeight));

        int color = renderFill ? getColor(entries) : COLOR_WHITE;
        TextureAtlasSprite fill = getSprite(TEXTURE_FILL);
        TextureAtlasSprite shade = getSprite(TEXTURE_SHADE);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int sideLight = getLight(battery, side, light);
            if (renderFill) {
                renderWindowBand(poseStack, buffer, getRenderType(battery, fill), side, WINDOW, minY, minY + bandHeight, OFFSET_CONTENTS,
                        fill, getShadedColor(battery, side, color), sideLight);
            }
            if (carousel) {
                renderCarousel(battery, partialTicks, poseStack, buffer, side, entries, sideLight);
            } else if (!icons.isEmpty()) {
                renderIcons(battery, poseStack, buffer, side, entries, icons, sideLight);
            }
            renderWindowBand(poseStack, buffer, getRenderType(battery, shade), side, WINDOW, minY, maxY, OFFSET_SHADE, shade,
                    COLOR_WHITE, sideLight);
        }
    }

    // Move to the face, where x is the face width as seen from outside, y the block height, and z the distance in front
    protected void pushIconsPose(PoseStack poseStack, Direction side) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
        poseStack.translate(-0.5F, 0, 0.5F + OFFSET_ICONS);
    }

    protected void renderIcons(@Nullable BlockEntityIngredientBattery battery, PoseStack poseStack, MultiBufferSource buffer, Direction side,
                               List<ContentSummary.Entry<ItemStack>> entries, List<IconLayout.Icon> icons, int light) {
        pushIconsPose(poseStack, side);
        for (IconLayout.Icon icon : icons) {
            poseStack.pushPose();
            poseStack.translate(icon.x() + icon.size() / 2, icon.y() + icon.size() / 2, 0);
            poseStack.scale(icon.size(), icon.size(), icon.size());
            // Flatten the model, but keep its normals, so that the sides of blocks are lit differently
            poseStack.last().pose().scale(1, 1, ICON_DEPTH);
            itemRenderer.renderStatic(entries.get(icon.index()).prototype(), ItemDisplayContext.GUI, light, OverlayTexture.NO_OVERLAY,
                    poseStack, buffer, battery == null ? null : battery.getLevel(), 0);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    protected void renderCarousel(BlockEntityIngredientBattery battery, float partialTicks, PoseStack poseStack, MultiBufferSource buffer,
                                  Direction side, List<ContentSummary.Entry<ItemStack>> entries, int light) {
        int count = entries.size();
        // Batteries next to each other do not turn at the same time
        long ticks = battery.getLevel().getGameTime() + Math.floorMod(Mth.getSeed(battery.getBlockPos()), IconCarousel.PERIOD_TICKS);
        float position = IconCarousel.getPosition(ticks, partialTicks, count);
        float size = IconCarousel.getFaceSize(WINDOW_HEIGHT);
        float apothem = IconCarousel.getApothem(size);
        float centerX = WINDOW_X + WINDOW_WIDTH / 2;
        float centerY = getFillHeightMin() + WINDOW_HEIGHT / 2;
        pushIconsPose(poseStack, side);
        for (int i = 0; i < count; i++) {
            float offset = IconCarousel.getOffset(i, position, count);
            if (!IconCarousel.isVisible(offset, count)) {
                continue;
            }
            float angle = offset * IconCarousel.STEP;
            poseStack.pushPose();
            // Project the drum onto the face
            poseStack.translate(centerX, centerY + apothem * Mth.sin(angle), 0);
            poseStack.last().pose().scale(1, 1, ICON_DEPTH);
            poseStack.mulPose(Axis.XP.rotation(-angle));
            // Flatten the model onto its face of the drum, but keep its normals, so that it is shaded like in a GUI
            poseStack.last().pose().scale(1, 1, ICON_DEPTH);
            poseStack.scale(size, size, size);
            itemRenderer.renderStatic(entries.get(i).prototype(), ItemDisplayContext.GUI, light, OverlayTexture.NO_OVERLAY,
                    poseStack, buffer, battery.getLevel(), 0);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

}
