package org.cyclops.integratedstorage.capability.resource;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IResourceConverter;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

/**
 * Exposes a battery as a resource handler.
 *
 * Each index holds one stored type, and one more index is empty and accepts any type.
 * The empty index is either the first or the last one.
 *
 * @param <R> The resource type.
 * @param <T> The instance type.
 * @author rubensworks
 */
public class ResourceHandlerBattery<R extends Resource, T> implements ResourceHandler<R> {

    private final IngredientComponentStorageBattery<T, Integer> storage;
    private final IResourceConverter<R, T> converter;
    private final boolean emptyIndexFirst;
    private final IIngredientMatcher<T, Integer> matcher;
    private final Integer exactMatchCondition;

    /**
     * @param storage The storage of the battery.
     * @param converter Converts between resources and instances.
     * @param emptyIndexFirst If the empty index is the first one, otherwise it is the last one.
     */
    public ResourceHandlerBattery(IngredientComponentStorageBattery<T, Integer> storage, IResourceConverter<R, T> converter, boolean emptyIndexFirst) {
        this.storage = storage;
        this.converter = converter;
        this.emptyIndexFirst = emptyIndexFirst;
        this.matcher = storage.getComponent().getMatcher();
        this.exactMatchCondition = matcher.getExactMatchNoQuantityCondition();
    }

    protected IIngredientStore<T, Integer> getStore() {
        return storage.getStore();
    }

    /**
     * @param index An index.
     * @return The slot of the store at the index, or -1 if the index is not a type index.
     */
    protected int getSlot(int index) {
        int slot = emptyIndexFirst ? index - 1 : index;
        return slot >= 0 && slot < getStore().getTypeCount() ? slot : -1;
    }

    protected long getFreeCapacity() {
        long capacity = getStore().getCapacity();
        return capacity == Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(0, capacity - getStore().getUsed());
    }

    @Override
    public int size() {
        return getStore().getTypeCount() + 1;
    }

    @Override
    public R getResource(int index) {
        int slot = getSlot(index);
        return converter.toResource(slot < 0 ? matcher.getEmptyInstance() : getStore().getSlotPrototype(slot));
    }

    @Override
    public long getAmountAsLong(int index) {
        int slot = getSlot(index);
        return slot < 0 ? 0 : getStore().getSlotQuantity(slot);
    }

    @Override
    public long getCapacityAsLong(int index, R resource) {
        // Types whose overflow is voided accept any amount, so that callers such as hoppers don't consider a full battery full
        if (storage.isVoidOverflow() && !resource.isEmpty()) {
            T instance = converter.fromResource(resource, 1);
            int slot = getSlot(index);
            if ((slot < 0 || matcher.matches(getStore().getSlotPrototype(slot), instance, exactMatchCondition)) && storage.isOverflowVoided(instance)) {
                return Long.MAX_VALUE;
            }
        }
        long amount = getAmountAsLong(index);
        long free = getFreeCapacity();
        return free > Long.MAX_VALUE - amount ? Long.MAX_VALUE : amount + free;
    }

    @Override
    public boolean isValid(int index, R resource) {
        return !resource.isEmpty() && storage.canAccept(converter.fromResource(resource, 1));
    }

    @Override
    public int insert(int index, R resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (index < 0 || index >= size()) {
            return 0;
        }
        int slot = getSlot(index);
        // Type indexes only accept their own type, while the empty index accepts any type
        if (slot >= 0 && !matcher.matches(getStore().getSlotPrototype(slot), converter.fromResource(resource, 1), exactMatchCondition)) {
            return 0;
        }
        return insert(resource, amount, transaction);
    }

    @Override
    public int insert(R resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0) {
            return 0;
        }
        T remaining = storage.insert(converter.fromResource(resource, amount), transaction);
        return amount - (int) matcher.getQuantity(remaining);
    }

    @Override
    public int extract(int index, R resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        int slot = getSlot(index);
        if (slot < 0 || amount == 0 || !matcher.matches(getStore().getSlotPrototype(slot), converter.fromResource(resource, 1), exactMatchCondition)) {
            return 0;
        }
        return extract(resource, amount, transaction);
    }

    @Override
    public int extract(R resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0) {
            return 0;
        }
        return (int) matcher.getQuantity(getStore().extract(converter.fromResource(resource, 1), exactMatchCondition, amount, transaction));
    }

}
