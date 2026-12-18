package org.cyclops.integratedstorage.capability.ingredient;

import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageHandler;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;

/**
 * Offers the ingredient storage of a battery item for the battery's ingredient component.
 * @author rubensworks
 */
public class IngredientComponentStorageHandlerItemBattery implements IIngredientComponentStorageHandler {

    private final IngredientComponentStorageBattery<?, ?> storage;

    public IngredientComponentStorageHandlerItemBattery(IngredientComponentStorageBattery<?, ?> storage) {
        this.storage = storage;
    }

    @Override
    public Collection<IngredientComponent<?, ?>> getComponents() {
        return Collections.singleton(storage.getComponent());
    }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T, M> IIngredientComponentStorage<T, M> getStorage(IngredientComponent<T, M> ingredientComponent) {
        return ingredientComponent == storage.getComponent() ? (IIngredientComponentStorage<T, M>) storage : null;
    }

}
