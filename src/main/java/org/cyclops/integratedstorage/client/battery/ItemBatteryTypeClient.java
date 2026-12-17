package org.cyclops.integratedstorage.client.battery;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.client.gui.GuiGraphicsExtended;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.client.render.blockentity.RenderBlockEntityItemBattery;

import javax.annotation.Nullable;

/**
 * Client handler for item batteries.
 * @author rubensworks
 */
public class ItemBatteryTypeClient implements IBatteryTypeClient<ItemStack> {

    @Override
    public BlockEntityRendererProvider<BlockEntityIngredientBattery> getBlockEntityRenderer() {
        return RenderBlockEntityItemBattery::new;
    }

    @Override
    public void renderPrototype(GuiGraphics guiGraphics, ItemStack prototype, int x, int y, @Nullable String quantity) {
        guiGraphics.renderItem(prototype, x, y);
        new GuiGraphicsExtended(guiGraphics).renderItemDecorations(Minecraft.getInstance().font, prototype, x, y, quantity);
    }

    // Only the first line, which includes the custom name and rarity color
    @Override
    public Component getName(ItemStack prototype) {
        return Screen.getTooltipFromItem(Minecraft.getInstance(), prototype).getFirst();
    }

}
