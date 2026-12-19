package org.cyclops.integratedstorage.capability.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

/**
 * Exposes an item battery as virtual slots.
 *
 * Slot 0 is always empty and accepts any item, so that hoppers can insert without looking through all slots.
 * Each following slot shows one stored item type, with its count capped to its maximum stack size.
 * A type keeps its slot for as long as it is stored, and when a type runs out, the type in the last slot takes its place.
 * Items inserted into any slot go into the store.
 *
 * TODO: When updating to NeoForge's transaction-based transfer API (MC 1.21.9+), report true amounts without the insert slot,
 *  so that ID's Items and Inventory Count aspects are correct, and remove {@link org.cyclops.integratedstorage.part.aspect.BatteryAspects.Item#LIST_ITEMS}.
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

    protected boolean isTypeSlot(int slot) {
        return slot > SLOT_INSERT && slot <= getStore().getTypeCount();
    }

    @Override
    public int getSlots() {
        return getStore().getTypeCount() + 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (!isTypeSlot(slot)) {
            return ItemStack.EMPTY;
        }
        ItemStack prototype = getStore().getSlotPrototype(slot - 1);
        long quantity = getStore().getSlotQuantity(slot - 1);
        return prototype.copyWithCount((int) Math.min(quantity, prototype.getMaxStackSize()));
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
        if (amount <= 0 || !isTypeSlot(slot)) {
            return ItemStack.EMPTY;
        }
        ItemStack prototype = getStore().getSlotPrototype(slot - 1);
        return getStore().extract(prototype, exactMatchCondition, Math.min(amount, prototype.getMaxStackSize()), simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return isTypeSlot(slot) ? getStore().getSlotPrototype(slot - 1).getMaxStackSize() : Item.ABSOLUTE_MAX_STACK_SIZE;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return storage.canAccept(stack);
    }

}
