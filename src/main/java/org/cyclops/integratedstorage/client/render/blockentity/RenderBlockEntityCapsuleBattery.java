package org.cyclops.integratedstorage.client.render.blockentity;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.cyclopscore.helper.IModHelpersNeoForge;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Renders the largest types of a battery as stacked bands in the capsule of its side faces, largest at the bottom.
 * Other mods can extend this for batteries whose side texture has the same capsule as the fluid battery.
 * @param <T> The instance type.
 * @author rubensworks
 */
public abstract class RenderBlockEntityCapsuleBattery<T> extends RenderBlockEntityIngredientBatteryBase {

    // The capsule in the side texture, which is pinched in the middle
    public static final BatteryWindow WINDOW = new BatteryWindow(List.of(
            new BatteryWindow.Span(2, 3, 6, 10),
            new BatteryWindow.Span(3, 4, 5, 11),
            new BatteryWindow.Span(4, 7, 4, 12),
            new BatteryWindow.Span(7, 9, 5, 11),
            new BatteryWindow.Span(9, 12, 4, 12),
            new BatteryWindow.Span(12, 13, 5, 11),
            new BatteryWindow.Span(13, 14, 6, 10)
    ));
    // One pixel, so that small amounts remain visible
    public static final float MIN_BAND_HEIGHT = 1F / BatteryWindow.TEXTURE_SIZE;

    private final ResourceLocation glassTexture;
    // The band heights of each summary that is rendered, until it is replaced by a new summary
    private final Map<ContentSummary, Bands> bands = new MapMaker().weakKeys().makeMap();

    /**
     * @param glassTexture The reflections and level marks of the capsule, which stay visible in front of the contents.
     */
    protected RenderBlockEntityCapsuleBattery(ResourceLocation glassTexture) {
        super(WINDOW);
        this.glassTexture = glassTexture;
    }

    /**
     * @param prototype A prototype.
     * @return The sprite that fills its band.
     */
    protected abstract TextureAtlasSprite getSprite(T prototype);

    /**
     * Creative batteries are never full or empty, so they can show an animated sprite instead.
     * @param prototype A prototype.
     * @return The sprite that fills its band in creative batteries.
     */
    protected TextureAtlasSprite getCreativeSprite(T prototype) {
        return getSprite(prototype);
    }

    /**
     * @param prototype A prototype.
     * @return The ARGB tint of its sprite.
     */
    protected abstract int getColor(T prototype);

    /**
     * @param prototype A prototype.
     * @param light The packed light of the side.
     * @return The packed light of its band, which glowing types can raise.
     */
    protected int getLight(T prototype, int light) {
        return light;
    }

    @SuppressWarnings("unchecked")
    protected List<ContentSummary.Entry<T>> getEntries(ContentSummary summary) {
        return (List<ContentSummary.Entry<T>>) (List<?>) summary.top().entries();
    }

    // The sprite of the bottom band
    @Override
    protected TextureAtlasSprite getSprite(BlockEntityIngredientBattery battery, Direction side) {
        List<ContentSummary.Entry<T>> entries = getEntries(battery.getContentSummary());
        return entries.isEmpty() ? getSprite(glassTexture) : getSprite(entries.getFirst().prototype());
    }

    protected TextureAtlasSprite getSprite(ResourceLocation texture) {
        return IModHelpersNeoForge.get().getRenderHelpers().getBlockTextureGetter().apply(texture);
    }

    /**
     * @param summary The summary of the contents.
     * @param fill How full the battery is.
     * @return The heights of the bands of the largest types.
     */
    protected float[] getHeights(ContentSummary summary, float fill) {
        Bands cached = bands.get(summary);
        if (cached != null && cached.fill() == fill) {
            return cached.heights();
        }
        List<ContentSummary.Entry<T>> entries = getEntries(summary);
        long[] quantities = new long[entries.size()];
        for (int i = 0; i < quantities.length; i++) {
            quantities[i] = entries.get(i).quantity();
        }
        // Batteries with a little content show at least one pixel of it
        float height = Math.max(MIN_BAND_HEIGHT, getFillHeight(fill) - getFillHeightMin());
        float[] heights = FillBands.divide(quantities, height, MIN_BAND_HEIGHT);
        bands.put(summary, new Bands(fill, heights));
        return heights;
    }

    @Override
    public void renderContents(@Nullable BlockEntityIngredientBattery battery, ContentSummary summary, float fill, boolean creative,
                               float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int light) {
        if (fill <= 0) {
            return;
        }
        List<ContentSummary.Entry<T>> entries = getEntries(summary);
        float[] heights = getHeights(summary, fill);
        TextureAtlasSprite glass = getSprite(glassTexture);
        for (Direction side : SIDES) {
            if (!isSideVisible(battery, side)) {
                continue;
            }
            int sideLight = getLight(battery, side, light);
            float y = getFillHeightMin();
            int glassColor = getShadedColor(battery, side, COLOR_WHITE);
            for (int i = 0; i < heights.length; i++) {
                T prototype = entries.get(i).prototype();
                TextureAtlasSprite sprite = creative ? getCreativeSprite(prototype) : getSprite(prototype);
                int bandLight = getLight(prototype, sideLight);
                renderWindowBand(poseStack, buffer, getRenderType(battery, sprite), side, WINDOW, y, y + heights[i], OFFSET_CONTENTS,
                        sprite, getShadedColor(battery, side, getColor(prototype)), bandLight);
                // The glass is lit by the contents behind it, so it does not darken glowing contents
                renderWindowBand(poseStack, buffer, getRenderType(battery, glass), side, WINDOW, y, y + heights[i], OFFSET_OVERLAY,
                        glass, glassColor, bandLight);
                y += heights[i];
            }
        }
    }

    private record Bands(float fill, float[] heights) {

    }

}
