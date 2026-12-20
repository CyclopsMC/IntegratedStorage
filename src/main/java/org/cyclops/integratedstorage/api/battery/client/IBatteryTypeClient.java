package org.cyclops.integratedstorage.api.battery.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;

import javax.annotation.Nullable;

/**
 * Client-side rendering of the contents of a battery type.
 *
 * Handlers must be registered in {@link IBatteryTypeClientRegistry}.
 *
 * @param <T> The instance type.
 * @author rubensworks
 */
public interface IBatteryTypeClient<T> {

    /**
     * @return The renderer of placed batteries of this type, or null if their contents are not rendered.
     */
    @Nullable
    public BlockEntityRendererProvider<BlockEntityIngredientBattery, ?> getBlockEntityRenderer();

    /**
     * Render a prototype in a gui cell of 16 by 16 pixels.
     * @param guiGraphics The gui graphics extractor.
     * @param prototype An instance with a quantity of one.
     * @param x The left of the cell.
     * @param y The top of the cell.
     * @param quantity The quantity to show in the corner of the cell, or null to show none.
     */
    public void renderPrototype(GuiGraphicsExtractor guiGraphics, T prototype, int x, int y, @Nullable String quantity);

    /**
     * @param prototype An instance with a quantity of one.
     * @return The name of the prototype.
     */
    public Component getName(T prototype);

}
