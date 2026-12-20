package org.cyclops.integratedstorage.client.battery;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.cyclopscore.client.gui.GuiGraphicsExtended;
import org.cyclops.cyclopscore.helper.IModHelpersNeoForge;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.client.render.blockentity.RenderBlockEntityCapsuleBattery;
import org.cyclops.integratedstorage.client.render.blockentity.RenderBlockEntityFluidBattery;

import javax.annotation.Nullable;

/**
 * Client handler for fluid batteries.
 * @author rubensworks
 */
public class FluidBatteryTypeClient implements IBatteryTypeClient<FluidStack> {

    @Override
    public BlockEntityRendererProvider<BlockEntityIngredientBattery, RenderBlockEntityCapsuleBattery.RenderState<FluidStack>> getBlockEntityRenderer() {
        return RenderBlockEntityFluidBattery::new;
    }

    @Override
    public void renderPrototype(GuiGraphicsExtractor guiGraphics, FluidStack prototype, int x, int y, @Nullable String quantity) {
        IModHelpersNeoForge.get().getGuiHelpers().renderFluidSlot(guiGraphics, prototype, x, y);
        if (quantity != null) {
            new GuiGraphicsExtended(guiGraphics).drawSlotText(Minecraft.getInstance().font, quantity, x, y);
        }
    }

    @Override
    public Component getName(FluidStack prototype) {
        return prototype.getHoverName();
    }

}
