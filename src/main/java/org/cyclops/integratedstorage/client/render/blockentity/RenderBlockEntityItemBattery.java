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
 * and the icons of its largest item types, in the window of its side faces.
 * While the player looks at the battery, its icons change into a turning drum that shows all of its largest item types.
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
        List<IconLayout.Icon> icons = renderIcons ? getIcons(entries, minY, iconsHeight) : List.of();
        // Only the battery that the player looks at changes into a drum, battery items never do
        float morph = 0;
        float drumTime = 0;
        if (renderIcons && GeneralConfig.itemBatteryIconCarousel && !entries.isEmpty() && battery != null && battery.getLevel() != null) {
            long time = battery.getLevel().getGameTime();
            morph = BatteryFocus.getInstance().getMorph(battery.getBlockPos(), time, partialTicks);
            drumTime = BatteryFocus.getInstance().getDrumTime(battery.getBlockPos(), time, partialTicks);
        }
        if (!renderFill && icons.isEmpty() && morph <= 0) {
            return;
        }
        float maxY = Mth.lerp(IconCarousel.ease(morph), minY + (icons.isEmpty() ? bandHeight : Math.max(bandHeight, iconsHeight)),
                minY + WINDOW_HEIGHT);

        int color = renderFill ? getColor(entries) : COLOR_WHITE;
        TextureAtlasSprite fill = getSprite(TEXTURE_FILL);
        TextureAtlasSprite shade = getSprite(TEXTURE_SHADE);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int sideLight = getLight(battery, side, light);
            if (renderFill) {
                renderWindowBand(poseStack, buffer, getRenderType(battery, fill), side, WINDOW, minY, minY + bandHeight, OFFSET_CONTENTS,
                        fill, getShadedColor(battery, side, color), sideLight);
            }
            if (morph > 0) {
                renderCarousel(battery, poseStack, buffer, side, entries, icons, morph, drumTime, sideLight);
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
            renderIcon(battery, poseStack, buffer, entries.get(icon.index()).prototype(),
                    icon.x() + icon.size() / 2, icon.y() + icon.size() / 2, 0, icon.size(), light);
        }
        poseStack.popPose();
    }

    /**
     * Render the icons on the faces of a drum, or on their way between their static place and the drum.
     * Icons that are only in one of both grow from or shrink to nothing in place.
     */
    protected void renderCarousel(BlockEntityIngredientBattery battery, PoseStack poseStack, MultiBufferSource buffer, Direction side,
                                  List<ContentSummary.Entry<ItemStack>> entries, List<IconLayout.Icon> icons, float morph,
                                  float drumTime, int light) {
        int count = entries.size();
        float floorTime = (float) Math.floor(drumTime);
        float position = IconCarousel.getPosition((long) floorTime, drumTime - floorTime, count);
        float size = IconCarousel.getFaceSize(WINDOW_HEIGHT);
        float apothem = IconCarousel.getApothem(size);
        float centerX = WINDOW_X + WINDOW_WIDTH / 2;
        float centerY = getFillHeightMin() + WINDOW_HEIGHT / 2;
        float t = IconCarousel.ease(morph);
        IconLayout.Icon[] iconsByEntry = new IconLayout.Icon[count];
        for (IconLayout.Icon icon : icons) {
            iconsByEntry[icon.index()] = icon;
        }
        pushIconsPose(poseStack, side);
        for (int i = 0; i < count; i++) {
            IconLayout.Icon icon = iconsByEntry[i];
            float offset = IconCarousel.getOffset(i, position, count);
            boolean onDrum = IconCarousel.isVisible(offset, count);
            if (icon == null && !onDrum) {
                continue;
            }
            float angle = onDrum ? offset * IconCarousel.STEP : 0;
            float drumY = centerY + apothem * Mth.sin(angle);
            float staticX = icon == null ? centerX : icon.x() + icon.size() / 2;
            float staticY = icon == null ? drumY : icon.y() + icon.size() / 2;
            renderIcon(battery, poseStack, buffer, entries.get(i).prototype(),
                    Mth.lerp(t, staticX, onDrum ? centerX : staticX),
                    Mth.lerp(t, staticY, onDrum ? drumY : staticY),
                    t * angle,
                    Mth.lerp(t, icon == null ? 0 : icon.size(), onDrum ? size : 0), light);
        }
        poseStack.popPose();
    }

    /**
     * Render an item model flat on the face, around the given center.
     * @param angle The angle around the horizontal axis of a drum, where the face of the drum is projected onto the face.
     */
    protected void renderIcon(@Nullable BlockEntityIngredientBattery battery, PoseStack poseStack, MultiBufferSource buffer,
                              ItemStack prototype, float x, float y, float angle, float size, int light) {
        if (size <= 0) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(x, y, 0);
        // Flatten the model, but keep its normals, so that the sides of blocks are lit differently
        poseStack.last().pose().scale(1, 1, ICON_DEPTH);
        if (angle != 0) {
            poseStack.mulPose(Axis.XP.rotation(-angle));
            // Also flatten the model onto its face of the drum
            poseStack.last().pose().scale(1, 1, ICON_DEPTH);
        }
        poseStack.scale(size, size, size);
        itemRenderer.renderStatic(prototype, ItemDisplayContext.GUI, light, OverlayTexture.NO_OVERLAY,
                poseStack, buffer, battery == null ? null : battery.getLevel(), 0);
        poseStack.popPose();
    }

}
