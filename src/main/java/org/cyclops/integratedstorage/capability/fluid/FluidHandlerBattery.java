package org.cyclops.integratedstorage.capability.fluid;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

/**
 * Exposes a fluid battery as tanks.
 *
 * Each tank holds one stored fluid type, in the same order as the type slots of item batteries,
 * followed by one empty tank that accepts any fluid.
 * Unlike for item slots, the empty tank comes last, as filling and draining do not depend on tanks,
 * while some fluid handlers only look at the first tank.
 * The free capacity of the battery is shared by all tanks,
 * so the capacity of a tank is its amount plus the free capacity, which ignores the capacity cost of new types.
 *
 * @author rubensworks
 */
public class FluidHandlerBattery implements IFluidHandler {

    private final IngredientComponentStorageBattery<FluidStack, Integer> storage;
    private final Integer exactMatchCondition;

    public FluidHandlerBattery(IngredientComponentStorageBattery<FluidStack, Integer> storage) {
        this.storage = storage;
        this.exactMatchCondition = storage.getComponent().getMatcher().getExactMatchNoQuantityCondition();
    }

    protected IIngredientStore<FluidStack, Integer> getStore() {
        return storage.getStore();
    }

    protected boolean isTypeTank(int tank) {
        return tank >= 0 && tank < getStore().getTypeCount();
    }

    protected long getFreeCapacity() {
        long capacity = getStore().getCapacity();
        return capacity == Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(0, capacity - getStore().getUsed());
    }

    @Override
    public int getTanks() {
        return getStore().getTypeCount() + 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        if (!isTypeTank(tank)) {
            return FluidStack.EMPTY;
        }
        return getStore().getSlotPrototype(tank).copyWithAmount((int) Math.min(getStore().getSlotQuantity(tank), Integer.MAX_VALUE));
    }

    @Override
    public int getTankCapacity(int tank) {
        long amount = isTypeTank(tank) ? getStore().getSlotQuantity(tank) : 0;
        long free = getFreeCapacity();
        return (int) Math.min(free > Long.MAX_VALUE - amount ? Long.MAX_VALUE : amount + free, Integer.MAX_VALUE);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return storage.getBatteryType().canStore(stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return 0;
        }
        return resource.getAmount() - storage.insert(resource, action.simulate()).getAmount();
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return FluidStack.EMPTY;
        }
        return getStore().extract(resource, exactMatchCondition, resource.getAmount(), action.simulate());
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0) {
            return FluidStack.EMPTY;
        }
        return getStore().extract(maxDrain, action.simulate());
    }

}
