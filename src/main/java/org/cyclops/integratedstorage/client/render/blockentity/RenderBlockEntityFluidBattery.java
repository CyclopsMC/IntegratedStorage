package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.integratedstorage.Reference;

/**
 * Renders the largest fluids of a fluid battery as stacked bands in the capsule of its side faces, largest at the bottom.
 * Creative batteries show the flowing texture of their fluids.
 * @author rubensworks
 */
public class RenderBlockEntityFluidBattery extends RenderBlockEntityCapsuleBattery<FluidStack> {

    public static final ResourceLocation TEXTURE_GLASS = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "block/fluid_battery_glass");

    public RenderBlockEntityFluidBattery(BlockEntityRendererProvider.Context context) {
        super(TEXTURE_GLASS);
    }

    @Override
    protected TextureAtlasSprite getSprite(FluidStack fluidStack) {
        return getSprite(IClientFluidTypeExtensions.of(fluidStack.getFluid()).getStillTexture(fluidStack));
    }

    @Override
    protected TextureAtlasSprite getCreativeSprite(FluidStack fluidStack) {
        return getSprite(IClientFluidTypeExtensions.of(fluidStack.getFluid()).getFlowingTexture(fluidStack));
    }

    @Override
    protected int getColor(FluidStack fluidStack) {
        int color = IClientFluidTypeExtensions.of(fluidStack.getFluid()).getTintColor(fluidStack);
        // Some fluids leave out the alpha of their tint
        return (color >>> 24) == 0 ? color | 0xFF000000 : color;
    }

    // Glowing fluids such as lava are lit by their own light
    @Override
    protected int getLight(FluidStack fluidStack, int light) {
        int fluidLight = fluidStack.getFluidType().getLightLevel(fluidStack);
        return fluidLight > 0 ? LightTexture.pack(Math.max(LightTexture.block(light), fluidLight), LightTexture.sky(light)) : light;
    }

}
