package org.cyclops.integratedstorage.core.persist;

import java.util.UUID;

/**
 * Implemented by block entities that hold stores,
 * so that {@link StoreManager} can detect when two blocks hold the same store.
 * @author rubensworks
 */
public interface IStoreHolder {

    /**
     * @param id A store id.
     * @return If this holds the given store.
     */
    public boolean holdsStore(UUID id);

}
