package org.cyclops.integratedstorage.api.battery;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;

/**
 * A kind of battery, which stores ingredients of a single ingredient component.
 *
 * Types must be registered in {@link IBatteryTypeRegistry}.
 * Blocks and items for a type are registered separately by the mod that owns the type.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public interface IBatteryType<T, M> {

    /**
     * @return The unique id of this type.
     */
    public ResourceLocation getId();

    /**
     * @return The ingredient component that batteries of this type store.
     */
    public IngredientComponent<T, M> getIngredientComponent();

    /**
     * @return The capacity of a new battery, in capacity units.
     */
    public long getBaseCapacity();

    /**
     * @return The capacity policy of stores of this type.
     */
    public IStoreCapacityPolicy<T> getCapacityPolicy();

    /**
     * @param quantity A quantity of this type's ingredient component.
     * @return The quantity, formatted for display.
     */
    public Component formatQuantity(long quantity);

}
