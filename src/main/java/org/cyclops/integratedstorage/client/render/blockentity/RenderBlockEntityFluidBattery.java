package org.cyclops.integratedstorage.client.render.blockentity;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.cyclopscore.helper.IModHelpersNeoForge;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Renders the largest fluids of a fluid battery as stacked bands in the capsule of its side faces, largest at the bottom.
 * Creative batteries show the flowing texture of their fluids.
 * @author rubensworks
 */
public class RenderBlockEntityFluidBattery extends RenderBlockEntityIngredientBatteryBase {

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
    // The reflections and level marks of the capsule, which stay visible in front of the fluids
    public static final ResourceLocation TEXTURE_GLASS = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "block/fluid_battery_glass");
    // One pixel, so that small amounts remain visible
    public static final float MIN_BAND_HEIGHT = 1F / BatteryWindow.TEXTURE_SIZE;

    // The band heights of each summary that is rendered, until it is replaced by a new summary
    private final Map<ContentSummary, Bands> bands = new MapMaker().weakKeys().makeMap();

    public RenderBlockEntityFluidBattery(BlockEntityRendererProvider.Context context) {
        super(WINDOW);
    }

    @SuppressWarnings("unchecked")
    protected List<ContentSummary.Entry<FluidStack>> getEntries(ContentSummary summary) {
        return (List<ContentSummary.Entry<FluidStack>>) (List<?>) summary.top().entries();
    }

    // The sprite of the bottom band
    @Override
    protected TextureAtlasSprite getSprite(BlockEntityIngredientBattery battery, Direction side) {
        List<ContentSummary.Entry<FluidStack>> entries = getEntries(battery.getContentSummary());
        return entries.isEmpty() ? getSprite(TEXTURE_GLASS) : getSprite(entries.getFirst().prototype());
    }

    protected TextureAtlasSprite getSprite(ResourceLocation texture) {
        return IModHelpersNeoForge.get().getRenderHelpers().getBlockTextureGetter().apply(texture);
    }

    protected TextureAtlasSprite getSprite(FluidStack fluidStack) {
        return getSprite(IClientFluidTypeExtensions.of(fluidStack.getFluid()).getStillTexture(fluidStack));
    }

    // Creative batteries are never full or empty, so their fluid flows endlessly instead
    protected TextureAtlasSprite getFlowingSprite(FluidStack fluidStack) {
        return getSprite(IClientFluidTypeExtensions.of(fluidStack.getFluid()).getFlowingTexture(fluidStack));
    }

    protected int getColor(FluidStack fluidStack) {
        int color = IClientFluidTypeExtensions.of(fluidStack.getFluid()).getTintColor(fluidStack);
        // Some fluids leave out the alpha of their tint
        return (color >>> 24) == 0 ? color | 0xFF000000 : color;
    }

    // Glowing fluids such as lava are lit by their own light
    protected int getLight(FluidStack fluidStack, int light) {
        int fluidLight = fluidStack.getFluidType().getLightLevel(fluidStack);
        return fluidLight > 0 ? LightTexture.pack(Math.max(LightTexture.block(light), fluidLight), LightTexture.sky(light)) : light;
    }

    /**
     * @param summary The summary of the contents.
     * @param fill How full the battery is.
     * @return The heights of the bands of the largest fluids.
     */
    protected float[] getHeights(ContentSummary summary, float fill) {
        Bands cached = bands.get(summary);
        if (cached != null && cached.fill() == fill) {
            return cached.heights();
        }
        List<ContentSummary.Entry<FluidStack>> entries = getEntries(summary);
        long[] quantities = new long[entries.size()];
        for (int i = 0; i < quantities.length; i++) {
            quantities[i] = entries.get(i).quantity();
        }
        // Batteries with a little fluid show at least one pixel of it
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
        List<ContentSummary.Entry<FluidStack>> entries = getEntries(summary);
        float[] heights = getHeights(summary, fill);
        TextureAtlasSprite glass = getSprite(TEXTURE_GLASS);
        for (Direction side : SIDES) {
            if (!isSideVisible(battery, side)) {
                continue;
            }
            int sideLight = getLight(battery, side, light);
            float y = getFillHeightMin();
            int glassColor = getShadedColor(battery, side, COLOR_WHITE);
            for (int i = 0; i < heights.length; i++) {
                FluidStack fluidStack = entries.get(i).prototype();
                TextureAtlasSprite sprite = creative ? getFlowingSprite(fluidStack) : getSprite(fluidStack);
                int fluidLight = getLight(fluidStack, sideLight);
                renderWindowBand(poseStack, buffer, getRenderType(battery, sprite), side, WINDOW, y, y + heights[i], OFFSET_CONTENTS,
                        sprite, getShadedColor(battery, side, getColor(fluidStack)), fluidLight);
                // The glass is lit by the fluid behind it, so it does not darken glowing fluids
                renderWindowBand(poseStack, buffer, getRenderType(battery, glass), side, WINDOW, y, y + heights[i], OFFSET_OVERLAY,
                        glass, glassColor, fluidLight);
                y += heights[i];
            }
        }
    }

    private record Bands(float fill, float[] heights) {

    }

}
