package org.cyclops.integratedstorage.capability.item;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ISlotlessItemHandler;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nonnull;
import java.util.Iterator;

/**
 * Exposes an item battery as a slotless item handler.
 * Extracted stacks are capped to their maximum stack size.
 * @author rubensworks
 */
public class SlotlessItemHandlerBattery implements ISlotlessItemHandler {

    private final IngredientComponentStorageBattery<ItemStack, Integer> storage;

    public SlotlessItemHandlerBattery(IngredientComponentStorageBattery<ItemStack, Integer> storage) {
        this.storage = storage;
    }

    protected IIngredientStore<ItemStack, Integer> getStore() {
        return storage.getStore();
    }

    @Override
    public Iterator<ItemStack> getItems() {
        return storage.iterator();
    }

    @Override
    public Iterator<ItemStack> findItems(@Nonnull ItemStack stack, int matchFlags) {
        return storage.iterator(stack, matchFlags);
    }

    @Nonnull
    @Override
    public ItemStack insertItem(@Nonnull ItemStack stack, TransactionContext transaction) {
        return storage.insert(stack, transaction);
    }

    @Nonnull
    @Override
    public ItemStack extractItem(int amount, TransactionContext transaction) {
        if (amount <= 0 || getStore().getTypeCount() == 0) {
            return ItemStack.EMPTY;
        }
        return getStore().extract(Math.min(amount, getStore().getSlotPrototype(0).getMaxStackSize()), transaction);
    }

    @Nonnull
    @Override
    public ItemStack extractItem(@Nonnull ItemStack matchStack, int matchFlags, TransactionContext transaction) {
        int maxStackSize = matchStack.getMaxStackSize();
        boolean exactQuantity = (matchFlags & ItemMatch.STACKSIZE) != 0;
        if (exactQuantity && matchStack.getCount() > maxStackSize) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted;
        // Probe in a nested transaction that is never committed, as simulations can not open a root transaction here
        try (Transaction probe = Transaction.open(transaction)) {
            extracted = getStore().extract(matchStack, matchFlags, Math.min(matchStack.getCount(), maxStackSize), probe);
        }
        // A partial match can find a variant with a smaller maximum stack size
        if (extracted.getCount() > extracted.getMaxStackSize()) {
            if (exactQuantity) {
                return ItemStack.EMPTY;
            }
            maxStackSize = extracted.getMaxStackSize();
        }
        return getStore().extract(matchStack, matchFlags, Math.min(matchStack.getCount(), maxStackSize), transaction);
    }

    @Override
    public long getLimit() {
        return storage.getMaxQuantity();
    }

}
