package org.cyclops.integratedstorage.capability.item;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.StableSlotLayout;

import javax.annotation.Nullable;

/**
 * Exposes an item battery as virtual slots.
 *
 * Slot 0 is always empty and accepts any item, so that hoppers can insert without looking through all slots.
 * Each following slot shows one stored item type with its real count, clamped to {@link Integer#MAX_VALUE}.
 * Extraction gives at most one stack at a time.
 * A type keeps its slot for as long as it is stored, and a slot that runs out stays empty until a later new type takes it,
 * so that callers that extract from one slot repeatedly never get another type, see {@link StableSlotLayout}.
 * Items inserted into any slot go into the store.
 *
 * TODO: When updating to NeoForge's transaction-based transfer API (MC 1.21.9+), drop the insert slot and {@link StableSlotLayout},
 *  and remove {@link org.cyclops.integratedstorage.part.aspect.BatteryAspects.Item#LIST_ITEMS}.
 *
 * @author rubensworks
 */
public class ItemHandlerBattery implements IItemHandler {

    public static final int SLOT_INSERT = 0;

    private final IngredientComponentStorageBattery<ItemStack, Integer> storage;
    private final Integer exactMatchCondition;

    public ItemHandlerBattery(IngredientComponentStorageBattery<ItemStack, Integer> storage) {
        this.storage = storage;
        this.exactMatchCondition = storage.getComponent().getMatcher().getExactMatchNoQuantityCondition();
    }

    protected IIngredientStore<ItemStack, Integer> getStore() {
        return storage.getStore();
    }

    protected StableSlotLayout<ItemStack> getLayout() {
        return storage.getSlotLayout();
    }

    /**
     * @param slot A slot.
     * @return The stored prototype in the slot, which must not be modified, or null if the slot holds no type.
     */
    @Nullable
    protected ItemStack getPrototype(int slot) {
        return slot > SLOT_INSERT ? getLayout().getPrototype(slot - 1) : null;
    }

    protected long getFreeCapacity() {
        long capacity = getStore().getCapacity();
        return capacity == Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(0, capacity - getStore().getUsed());
    }

    protected static int clamp(long value) {
        return (int) Math.min(value, Integer.MAX_VALUE);
    }

    @Override
    public int getSlots() {
        return getLayout().size() + 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        ItemStack prototype = getPrototype(slot);
        return prototype == null ? ItemStack.EMPTY : prototype.copyWithCount(clamp(getLayout().getQuantity(slot - 1)));
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || slot < 0 || slot >= getSlots()) {
            return stack;
        }
        return storage.insert(stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack prototype = getPrototype(slot);
        if (amount <= 0 || prototype == null) {
            return ItemStack.EMPTY;
        }
        return getStore().extract(prototype, exactMatchCondition, Math.min(amount, prototype.getMaxStackSize()), simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        long quantity = getPrototype(slot) == null ? 0 : getLayout().getQuantity(slot - 1);
        long free = getFreeCapacity();
        return clamp(free > Long.MAX_VALUE - quantity ? Long.MAX_VALUE : quantity + free);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return storage.canAccept(stack);
    }

}
