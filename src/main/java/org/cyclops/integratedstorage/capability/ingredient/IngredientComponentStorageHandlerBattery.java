package org.cyclops.integratedstorage.capability.ingredient;

import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageHandler;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;

/**
 * Offers the ingredient storage of a battery for the battery's ingredient component.
 * @author rubensworks
 */
public class IngredientComponentStorageHandlerBattery implements IIngredientComponentStorageHandler {

    private final BlockEntityIngredientBattery battery;

    public IngredientComponentStorageHandlerBattery(BlockEntityIngredientBattery battery) {
        this.battery = battery;
    }

    @Override
    public Collection<IngredientComponent<?, ?>> getComponents() {
        return Collections.singleton(battery.getBatteryType().getIngredientComponent());
    }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T, M> IIngredientComponentStorage<T, M> getStorage(IngredientComponent<T, M> ingredientComponent) {
        if (ingredientComponent != battery.getBatteryType().getIngredientComponent()) {
            return null;
        }
        return (IIngredientComponentStorage<T, M>) battery.getIngredientStorage();
    }

}
