package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.integratedstorage.Reference;

/**
 * Renders the largest fluids of a fluid battery as stacked bands in the capsule of its side faces, largest at the bottom.
 * Creative batteries show the flowing texture of their fluids.
 * @author rubensworks
 */
public class RenderBlockEntityFluidBattery extends RenderBlockEntityCapsuleBattery<FluidStack> {

    public static final Identifier TEXTURE_GLASS = Identifier.fromNamespaceAndPath(Reference.MOD_ID, "block/fluid_battery_glass");

    public RenderBlockEntityFluidBattery(BlockEntityRendererProvider.Context context) {
        super(TEXTURE_GLASS);
    }

    protected FluidModel getFluidModel(FluidStack fluidStack) {
        return Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluidStack.getFluid().defaultFluidState());
    }

    @Override
    protected TextureAtlasSprite getSprite(FluidStack fluidStack) {
        return getFluidModel(fluidStack).stillMaterial().sprite();
    }

    @Override
    protected TextureAtlasSprite getCreativeSprite(FluidStack fluidStack) {
        return getFluidModel(fluidStack).flowingMaterial().sprite();
    }

    @Override
    protected int getColor(FluidStack fluidStack) {
        FluidTintSource tintSource = getFluidModel(fluidStack).fluidTintSource();
        int color = tintSource == null ? COLOR_WHITE : tintSource.colorAsStack(fluidStack);
        // Some fluids leave out the alpha of their tint
        return (color >>> 24) == 0 ? color | 0xFF000000 : color;
    }

    // Glowing fluids such as lava are lit by their own light
    @Override
    protected int getLight(FluidStack fluidStack, int light) {
        int fluidLight = fluidStack.getFluidType().getLightLevel(fluidStack);
        return fluidLight > 0 ? LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(light), fluidLight), LightCoordsUtil.sky(light)) : light;
    }

}
