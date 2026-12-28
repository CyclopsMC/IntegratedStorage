package org.cyclops.integratedstorage.capability.ingredient;

import com.google.common.collect.Iterators;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Exposes the store of a battery as an ingredient component storage.
 *
 * Changes are emitted by the store itself, so networks can listen to this storage instead of polling it.
 * Instances that the battery type can not store are refused.
 * The lock, filter and void overflow settings of the battery only apply to inserts through this storage.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public class IngredientComponentStorageBattery<T, M> implements IIngredientComponentStorage<T, M>, IIngredientComponentStorageChangeEmitter<T, M> {

    private final IIngredientStore<T, M> store;
    private final IBatteryType<T, M> batteryType;
    private final IInsertSettings settings;

    public IngredientComponentStorageBattery(IIngredientStore<T, M> store, IBatteryType<T, M> batteryType, IInsertSettings settings) {
        this.store = store;
        this.batteryType = batteryType;
        this.settings = settings;
    }

    public IngredientComponentStorageBattery(IIngredientStore<T, M> store, IBatteryType<T, M> batteryType) {
        this(store, batteryType, IInsertSettings.NONE);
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
    public T insert(@Nonnull T ingredient, TransactionContext transaction) {
        if (!batteryType.canStore(ingredient)) {
            return ingredient;
        }
        LockedTypes<T> lockedTypes = getLockedTypes();
        boolean voidOverflow = settings.isVoidOverflow();
        if (lockedTypes == null && !voidOverflow) {
            return settings.isAllowed(getComponent(), ingredient) ? store.insert(ingredient, transaction) : ingredient;
        }
        // Checked before inserting, so that the overflow of a new type is not destroyed
        boolean known = isKnown(ingredient, lockedTypes);
        if ((lockedTypes != null && !known) || !settings.isAllowed(getComponent(), ingredient)) {
            return ingredient;
        }
        T remaining = store.insert(ingredient, transaction);
        IIngredientMatcher<T, M> matcher = getComponent().getMatcher();
        return voidOverflow && known && !matcher.isEmpty(remaining) ? matcher.getEmptyInstance() : remaining;
    }

    /**
     * @param instance An instance.
     * @return If the instance may be inserted at all, regardless of the available capacity.
     */
    public boolean canAccept(T instance) {
        if (!batteryType.canStore(instance)) {
            return false;
        }
        LockedTypes<T> lockedTypes = getLockedTypes();
        return (lockedTypes == null || isKnown(instance, lockedTypes)) && settings.isAllowed(getComponent(), instance);
    }

    /**
     * @return If what does not fit is destroyed, for types that are held or locked.
     */
    public boolean isVoidOverflow() {
        return settings.isVoidOverflow();
    }

    /**
     * @param instance An instance.
     * @return If any amount of the instance is accepted, because what does not fit is destroyed.
     */
    public boolean isOverflowVoided(T instance) {
        return settings.isVoidOverflow() && batteryType.canStore(instance)
                && isKnown(instance, getLockedTypes()) && settings.isAllowed(getComponent(), instance);
    }

    /**
     * @param instance An instance.
     * @param lockedTypes The locked types, or null if the battery is not locked.
     * @return If the battery holds the type of the instance, or if it is one of its locked types.
     */
    protected boolean isKnown(T instance, @Nullable LockedTypes<T> lockedTypes) {
        return (lockedTypes != null && lockedTypes.contains(instance))
                || store.getQuantity(instance, getComponent().getMatcher().getExactMatchNoQuantityCondition()) > 0;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    protected LockedTypes<T> getLockedTypes() {
        LockedTypes<?> lockedTypes = settings.getLockedTypes();
        return lockedTypes != null && lockedTypes.getType() == batteryType ? (LockedTypes<T>) lockedTypes : null;
    }

    @Override
    public T extract(@Nonnull T prototype, M matchCondition, TransactionContext transaction) {
        return store.extract(prototype, matchCondition, getComponent().getMatcher().getQuantity(prototype), transaction);
    }

    @Override
    public T extract(long maxQuantity, TransactionContext transaction) {
        return store.extract(maxQuantity, transaction);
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

    /**
     * The settings of a battery that limit what is inserted, and what happens to what does not fit.
     */
    public static interface IInsertSettings {

        public static final IInsertSettings NONE = new IInsertSettings() {
            @Nullable
            @Override
            public LockedTypes<?> getLockedTypes() {
                return null;
            }

            @Override
            public boolean isVoidOverflow() {
                return false;
            }
        };

        /**
         * @return The types that are accepted besides the held ones, or null if all types are accepted.
         */
        @Nullable
        public LockedTypes<?> getLockedTypes();

        /**
         * @return If what does not fit is destroyed, for types that are held or locked.
         */
        public boolean isVoidOverflow();

        /**
         * @param component The ingredient component.
         * @param instance An instance to insert.
         * @return If the instance passes the filter of the battery.
         * @param <T> The instance type.
         * @param <M> The matching condition parameter.
         */
        public default <T, M> boolean isAllowed(IngredientComponent<T, M> component, T instance) {
            return true;
        }

    }

}
