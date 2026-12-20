package org.cyclops.integratedstorage.core.store;

import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Store operations in their own transaction, which is committed unless they are simulated.
 * @author rubensworks
 */
public final class StoreOperations {

    private StoreOperations() {
    }

    public static <T> T insert(IIngredientStore<T, ?> store, T instance, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T remaining = store.insert(instance, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return remaining;
        }
    }

    public static <T, M> T extract(IIngredientStore<T, M> store, T prototype, M matchCondition, long maxQuantity, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T extracted = store.extract(prototype, matchCondition, maxQuantity, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return extracted;
        }
    }

    public static <T> T extract(IIngredientStore<T, ?> store, long maxQuantity, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T extracted = store.extract(maxQuantity, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return extracted;
        }
    }

}
