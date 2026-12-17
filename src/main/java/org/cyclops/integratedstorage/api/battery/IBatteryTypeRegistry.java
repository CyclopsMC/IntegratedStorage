package org.cyclops.integratedstorage.api.battery;

import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.init.IRegistry;

import javax.annotation.Nullable;
import java.util.Collection;

/**
 * Registry for {@link IBatteryType}.
 *
 * Other mods may register their own types, preferably during mod construction.
 * Each ingredient component can have at most one battery type,
 * as stores are loaded by their ingredient component.
 * As ingredient components are not available during mod construction, this is checked during common setup.
 *
 * @author rubensworks
 */
public interface IBatteryTypeRegistry extends IRegistry {

    /**
     * Register a new battery type.
     * @param batteryType The battery type.
     * @param <B> The battery type.
     * @return The registered battery type.
     * @throws IllegalArgumentException If a type with the same id was already registered,
     *                                  or, after common setup, a type for the same ingredient component.
     */
    public <B extends IBatteryType<?, ?>> B register(B batteryType) throws IllegalArgumentException;

    /**
     * @return All registered battery types, in registration order.
     */
    public Collection<IBatteryType<?, ?>> getBatteryTypes();

    /**
     * @param id The unique battery type id.
     * @return The associated battery type or null.
     */
    @Nullable
    public IBatteryType<?, ?> getBatteryType(ResourceLocation id);

    /**
     * Ingredient components are only available after registration,
     * so this can not be called during mod construction.
     * @param component An ingredient component.
     * @return The battery type of the given component, or null if there is none.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     * @throws IllegalStateException If called before common setup while multiple types share an ingredient component.
     */
    @Nullable
    public <T, M> IBatteryType<T, M> getBatteryType(IngredientComponent<T, M> component) throws IllegalStateException;

}
