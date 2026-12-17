package org.cyclops.integratedstorage.core.battery;

import com.google.common.collect.Maps;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.api.battery.IBatteryTypeRegistry;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;

/**
 * Registry for {@link IBatteryType}.
 * @author rubensworks
 */
public final class BatteryTypeRegistry implements IBatteryTypeRegistry {

    private static BatteryTypeRegistry INSTANCE = new BatteryTypeRegistry();

    private final Map<ResourceLocation, IBatteryType<?, ?>> batteryTypes = Maps.newLinkedHashMap();
    @Nullable
    private Map<IngredientComponent<?, ?>, IBatteryType<?, ?>> batteryTypesByComponent = null;

    // Not private, so that tests can use a fresh registry
    BatteryTypeRegistry() {

    }

    /**
     * @return The unique instance.
     */
    public static BatteryTypeRegistry getInstance() {
        return INSTANCE;
    }

    @Override
    public synchronized <B extends IBatteryType<?, ?>> B register(B batteryType) throws IllegalArgumentException {
        if (batteryTypes.containsKey(batteryType.getId())) {
            throw new IllegalArgumentException(String.format("Tried to register a battery type %s with id %s while " +
                    "the registry already contained %s for that id.", batteryType, batteryType.getId(),
                    batteryTypes.get(batteryType.getId())));
        }
        if (batteryTypesByComponent != null) {
            IBatteryType<?, ?> existing = batteryTypesByComponent.putIfAbsent(batteryType.getIngredientComponent(), batteryType);
            if (existing != null) {
                throw new IllegalArgumentException(duplicateComponentMessage(existing, batteryType));
            }
        }
        batteryTypes.put(batteryType.getId(), batteryType);
        return batteryType;
    }

    /**
     * Index all registered types by their ingredient component.
     * This is called during common setup, as ingredient components are not available during mod construction.
     * Types that are registered afterwards are checked immediately.
     * @throws IllegalStateException If multiple types were registered for the same ingredient component.
     */
    public synchronized void indexComponents() throws IllegalStateException {
        Map<IngredientComponent<?, ?>, IBatteryType<?, ?>> index = Maps.newIdentityHashMap();
        for (IBatteryType<?, ?> batteryType : batteryTypes.values()) {
            IBatteryType<?, ?> existing = index.putIfAbsent(batteryType.getIngredientComponent(), batteryType);
            if (existing != null) {
                throw new IllegalStateException(duplicateComponentMessage(existing, batteryType));
            }
        }
        batteryTypesByComponent = index;
    }

    private static String duplicateComponentMessage(IBatteryType<?, ?> existing, IBatteryType<?, ?> batteryType) {
        return String.format("Both battery types %s and %s were registered for the ingredient component %s.",
                existing.getId(), batteryType.getId(), batteryType.getIngredientComponent().getName());
    }

    @Override
    public synchronized Collection<IBatteryType<?, ?>> getBatteryTypes() {
        return Collections.unmodifiableCollection(batteryTypes.values());
    }

    @Nullable
    @Override
    public synchronized IBatteryType<?, ?> getBatteryType(ResourceLocation id) {
        return batteryTypes.get(id);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public synchronized <T, M> IBatteryType<T, M> getBatteryType(IngredientComponent<T, M> component) throws IllegalStateException {
        if (batteryTypesByComponent == null) {
            indexComponents();
        }
        return (IBatteryType<T, M>) batteryTypesByComponent.get(component);
    }

}
