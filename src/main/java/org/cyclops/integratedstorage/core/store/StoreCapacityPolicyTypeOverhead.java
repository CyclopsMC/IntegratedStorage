package org.cyclops.integratedstorage.core.store;

/**
 * A capacity policy where one quantity takes up one capacity unit,
 * and each distinct prototype takes up a fixed number of additional capacity units.
 * @param <T> The instance type.
 * @author rubensworks
 */
public class StoreCapacityPolicyTypeOverhead<T> implements IStoreCapacityPolicy<T> {

    private final long typeOverhead;

    public StoreCapacityPolicyTypeOverhead(long typeOverhead) {
        if (typeOverhead < 0) {
            throw new IllegalArgumentException("The type overhead must be non-negative, got " + typeOverhead);
        }
        this.typeOverhead = typeOverhead;
    }

    @Override
    public long getUnitCost(T prototype) {
        return 1;
    }

    @Override
    public long getTypeOverhead() {
        return typeOverhead;
    }

}
