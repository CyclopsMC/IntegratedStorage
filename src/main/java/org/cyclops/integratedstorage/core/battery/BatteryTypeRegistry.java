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

    private BatteryTypeRegistry() {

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
        batteryTypes.put(batteryType.getId(), batteryType);
        return batteryType;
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
        IBatteryType<?, ?> found = null;
        for (IBatteryType<?, ?> batteryType : batteryTypes.values()) {
            if (batteryType.getIngredientComponent() == component) {
                if (found != null) {
                    throw new IllegalStateException("Both battery types " + found.getId() + " and " + batteryType.getId()
                            + " were registered for " + component.getName());
                }
                found = batteryType;
            }
        }
        return (IBatteryType<T, M>) found;
    }

}
