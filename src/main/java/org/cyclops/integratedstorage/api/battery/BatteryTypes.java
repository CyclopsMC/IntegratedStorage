package org.cyclops.integratedstorage.api.battery;

import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The registry of battery types.
 *
 * Other mods may register their own types, preferably during mod construction.
 * Each ingredient component can have at most one battery type,
 * as stores are loaded by their ingredient component.
 *
 * @author rubensworks
 */
public final class BatteryTypes {

    private static final Map<ResourceLocation, IBatteryType<?, ?>> BY_ID = new LinkedHashMap<>();

    private BatteryTypes() {
    }

    /**
     * Register a battery type.
     * @param type A battery type.
     * @return The given type.
     * @param <B> The battery type.
     * @throws IllegalArgumentException If a type with the same id was already registered.
     */
    public static synchronized <B extends IBatteryType<?, ?>> B register(B type) throws IllegalArgumentException {
        if (BY_ID.containsKey(type.getId())) {
            throw new IllegalArgumentException("A battery type with id " + type.getId() + " was already registered");
        }
        BY_ID.put(type.getId(), type);
        return type;
    }

    @Nullable
    public static synchronized IBatteryType<?, ?> get(ResourceLocation id) {
        return BY_ID.get(id);
    }

    /**
     * Ingredient components are only available after registration,
     * so this can not be called during mod construction.
     * @param component An ingredient component.
     * @return The battery type of the given component, or null if there is none.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     * @throws IllegalStateException If multiple types were registered for the given component.
     */
    @Nullable
    @SuppressWarnings("unchecked")
    public static synchronized <T, M> IBatteryType<T, M> get(IngredientComponent<T, M> component) throws IllegalStateException {
        IBatteryType<?, ?> found = null;
        for (IBatteryType<?, ?> type : BY_ID.values()) {
            if (type.getIngredientComponent() == component) {
                if (found != null) {
                    throw new IllegalStateException("Both battery types " + found.getId() + " and " + type.getId()
                            + " were registered for " + component.getName());
                }
                found = type;
            }
        }
        return (IBatteryType<T, M>) found;
    }

    /**
     * @return All types, in registration order.
     */
    public static synchronized List<IBatteryType<?, ?>> getAll() {
        return List.copyOf(BY_ID.values());
    }

}
