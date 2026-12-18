package org.cyclops.integratedstorage.capability.fluid;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;

/**
 * Exposes a fluid battery item as tanks, like {@link FluidHandlerBattery}.
 * The item itself is the container, since its contents are kept in its store or in its staged changes.
 * @author rubensworks
 */
public class FluidHandlerItemBattery extends FluidHandlerBattery implements IFluidHandlerItem {

    private final ItemStack container;

    public FluidHandlerItemBattery(IngredientComponentStorageBattery<FluidStack, Integer> storage, ItemStack container) {
        super(storage);
        this.container = container;
    }

    @Override
    public ItemStack getContainer() {
        return container;
    }

}
