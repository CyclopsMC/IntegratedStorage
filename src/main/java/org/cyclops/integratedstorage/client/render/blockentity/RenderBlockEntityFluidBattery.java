package org.cyclops.integratedstorage.client.render.blockentity;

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

import java.util.List;

/**
 * Renders the largest fluids of a fluid battery as stacked bands in the capsule of its side faces, largest at the bottom.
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

    public RenderBlockEntityFluidBattery(BlockEntityRendererProvider.Context context) {

    }

    @Override
    protected BatteryWindow getWindow() {
        return WINDOW;
    }

    @SuppressWarnings("unchecked")
    protected List<ContentSummary.Entry<FluidStack>> getEntries(BlockEntityIngredientBattery battery) {
        return (List<ContentSummary.Entry<FluidStack>>) (List<?>) battery.getContentSummary().top().entries();
    }

    // The sprite of the bottom band
    @Override
    protected TextureAtlasSprite getSprite(BlockEntityIngredientBattery battery, Direction side) {
        List<ContentSummary.Entry<FluidStack>> entries = getEntries(battery);
        return entries.isEmpty() ? getSprite(TEXTURE_GLASS) : getSprite(entries.getFirst().prototype());
    }

    protected TextureAtlasSprite getSprite(ResourceLocation texture) {
        return IModHelpersNeoForge.get().getRenderHelpers().getBlockTextureGetter().apply(texture);
    }

    protected TextureAtlasSprite getSprite(FluidStack fluidStack) {
        return getSprite(IClientFluidTypeExtensions.of(fluidStack.getFluid()).getStillTexture(fluidStack));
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

    @Override
    public void render(BlockEntityIngredientBattery battery, float partialTicks, PoseStack poseStack, MultiBufferSource buffer,
                       int combinedLight, int combinedOverlay) {
        if (getFillFraction(battery) <= 0) {
            return;
        }
        List<ContentSummary.Entry<FluidStack>> entries = getEntries(battery);
        long[] quantities = new long[entries.size()];
        for (int i = 0; i < quantities.length; i++) {
            quantities[i] = entries.get(i).quantity();
        }
        // Batteries with a little fluid show at least one pixel of it
        float height = Math.max(MIN_BAND_HEIGHT, getFillHeight(battery) - getFillHeightMin());
        float[] heights = FillBands.divide(quantities, height, MIN_BAND_HEIGHT);
        TextureAtlasSprite glass = getSprite(TEXTURE_GLASS);
        for (Direction side : getSides(battery)) {
            int light = getLight(battery, side);
            float y = getFillHeightMin();
            int glassColor = getShadedColor(battery, side, COLOR_WHITE);
            for (int i = 0; i < heights.length; i++) {
                FluidStack fluidStack = entries.get(i).prototype();
                int fluidLight = getLight(fluidStack, light);
                renderWindowBand(poseStack, buffer, side, WINDOW, y, y + heights[i], OFFSET_CONTENTS, getSprite(fluidStack),
                        getShadedColor(battery, side, getColor(fluidStack)), fluidLight);
                // The glass is lit by the fluid behind it, so it does not darken glowing fluids
                renderWindowBand(poseStack, buffer, side, WINDOW, y, y + heights[i], OFFSET_OVERLAY, glass, glassColor, fluidLight);
                y += heights[i];
            }
        }
    }

}
