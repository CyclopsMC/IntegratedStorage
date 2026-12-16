package org.cyclops.integratedstorage.core.store;

/**
 * A capacity policy where one quantity takes up one capacity unit, without type overhead.
 * @param <T> The instance type.
 * @author rubensworks
 */
public class StoreCapacityPolicyQuantity<T> implements IStoreCapacityPolicy<T> {

    private static final StoreCapacityPolicyQuantity<?> INSTANCE = new StoreCapacityPolicyQuantity<>();

    protected StoreCapacityPolicyQuantity() {
    }

    @SuppressWarnings("unchecked")
    public static <T> StoreCapacityPolicyQuantity<T> getInstance() {
        return (StoreCapacityPolicyQuantity<T>) INSTANCE;
    }

    @Override
    public long getUnitCost(T prototype) {
        return 1;
    }

    @Override
    public long getTypeOverhead() {
        return 0;
    }

}
