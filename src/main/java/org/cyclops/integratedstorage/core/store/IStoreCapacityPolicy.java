package org.cyclops.integratedstorage.core.store;

/**
 * Determines how much of a store's capacity its contents take up.
 * @param <T> The instance type.
 * @author rubensworks
 */
public interface IStoreCapacityPolicy<T> {

    /**
     * @param prototype A prototype.
     * @return The capacity units taken up by a quantity of one of the given prototype.
     *         This must be positive, and may not change over time for a given prototype.
     */
    public long getUnitCost(T prototype);

    /**
     * @return The capacity units taken up by each distinct prototype, on top of its quantity.
     *         This must be non-negative, and may not change over time.
     */
    public long getTypeOverhead();

    /**
     * @param typeOverhead The capacity units taken up by each distinct prototype.
     * @return A policy where one quantity takes up one capacity unit, with the given type overhead.
     * @param <T> The instance type.
     */
    public static <T> IStoreCapacityPolicy<T> ofTypeOverhead(long typeOverhead) {
        return typeOverhead == 0 ? StoreCapacityPolicyQuantity.getInstance() : new StoreCapacityPolicyTypeOverhead<>(typeOverhead);
    }

}
