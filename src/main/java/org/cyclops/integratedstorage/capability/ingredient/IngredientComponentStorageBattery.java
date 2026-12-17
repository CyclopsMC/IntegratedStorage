package org.cyclops.integratedstorage.capability.ingredient;

import com.google.common.collect.Iterators;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nonnull;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Exposes the store of a battery as an ingredient component storage.
 *
 * Changes are emitted by the store itself, so networks can listen to this storage instead of polling it.
 * Instances that the battery type can not store are refused.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public class IngredientComponentStorageBattery<T, M> implements IIngredientComponentStorage<T, M>, IIngredientComponentStorageChangeEmitter<T, M> {

    private final IIngredientStore<T, M> store;
    private final IBatteryType<T, M> batteryType;

    public IngredientComponentStorageBattery(IIngredientStore<T, M> store, IBatteryType<T, M> batteryType) {
        this.store = store;
        this.batteryType = batteryType;
    }

    public IIngredientStore<T, M> getStore() {
        return store;
    }

    public IBatteryType<T, M> getBatteryType() {
        return batteryType;
    }

    @Override
    public IngredientComponent<T, M> getComponent() {
        return store.getComponent();
    }

    @Override
    public Iterator<T> iterator() {
        return new InstanceIterator<>(getComponent().getMatcher(), store.iterate());
    }

    @Override
    public Iterator<T> iterator(@Nonnull T prototype, M matchCondition) {
        IIngredientMatcher<T, M> matcher = getComponent().getMatcher();
        if (matcher.getAnyMatchCondition().equals(matchCondition)) {
            return iterator();
        }
        Iterator<T> instances = new InstanceIterator<>(matcher, store.iterate(prototype, matchCondition));
        // Counts above the maximum quantity are split, so the quantity is checked per instance
        if (matcher.hasCondition(matchCondition, getComponent().getPrimaryQuantifier().getMatchCondition())) {
            long quantity = matcher.getQuantity(prototype);
            return Iterators.filter(instances, instance -> matcher.getQuantity(instance) == quantity);
        }
        return instances;
    }

    @Override
    public long getMaxQuantity() {
        return store.getCapacity();
    }

    @Override
    public T insert(@Nonnull T ingredient, boolean simulate) {
        if (!batteryType.canStore(ingredient)) {
            return ingredient;
        }
        return store.insert(ingredient, simulate);
    }

    @Override
    public T extract(@Nonnull T prototype, M matchCondition, boolean simulate) {
        return store.extract(prototype, matchCondition, getComponent().getMatcher().getQuantity(prototype), simulate);
    }

    @Override
    public T extract(long maxQuantity, boolean simulate) {
        return store.extract(maxQuantity, simulate);
    }

    @Override
    public void addChangeListener(IChangeListener<T, M> listener) {
        store.addChangeListener(listener);
    }

    @Override
    public void removeChangeListener(IChangeListener<T, M> listener) {
        store.removeChangeListener(listener);
    }

    /**
     * Iterates over the entries of a store as instances.
     * Counts above the component's maximum quantity are split over several instances.
     */
    protected static class InstanceIterator<T, M> implements Iterator<T> {

        private final IIngredientMatcher<T, M> matcher;
        private final Iterator<Map.Entry<T, Long>> entries;
        private T prototype;
        private long remaining;

        public InstanceIterator(IIngredientMatcher<T, M> matcher, Iterator<Map.Entry<T, Long>> entries) {
            this.matcher = matcher;
            this.entries = entries;
        }

        @Override
        public boolean hasNext() {
            return remaining > 0 || entries.hasNext();
        }

        @Override
        public T next() {
            if (remaining <= 0) {
                if (!entries.hasNext()) {
                    throw new NoSuchElementException();
                }
                Map.Entry<T, Long> entry = entries.next();
                prototype = entry.getKey();
                remaining = entry.getValue();
            }
            long quantity = Math.min(remaining, matcher.getMaximumQuantity());
            remaining -= quantity;
            return matcher.withQuantity(prototype, quantity);
        }
    }

}
