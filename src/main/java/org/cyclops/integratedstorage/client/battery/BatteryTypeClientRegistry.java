package org.cyclops.integratedstorage.client.battery;

import com.google.common.collect.Maps;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * Registry for {@link IBatteryTypeClient}.
 * @author rubensworks
 */
public final class BatteryTypeClientRegistry implements IBatteryTypeClientRegistry {

    private static BatteryTypeClientRegistry INSTANCE = new BatteryTypeClientRegistry();

    private final Map<ResourceLocation, IBatteryTypeClient<?>> clients = Maps.newHashMap();

    // Not private, so that tests can use a fresh registry
    BatteryTypeClientRegistry() {

    }

    /**
     * @return The unique instance.
     */
    public static BatteryTypeClientRegistry getInstance() {
        return INSTANCE;
    }

    @Override
    public synchronized <T> void register(IBatteryType<T, ?> batteryType, IBatteryTypeClient<T> client) throws IllegalArgumentException {
        IBatteryTypeClient<?> existing = clients.putIfAbsent(batteryType.getId(), client);
        if (existing != null) {
            throw new IllegalArgumentException(String.format("Tried to register the client handler %s for battery type %s " +
                    "while the registry already contained %s for that type.", client, batteryType.getId(), existing));
        }
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public synchronized <T> IBatteryTypeClient<T> getClient(IBatteryType<T, ?> batteryType) {
        return (IBatteryTypeClient<T>) clients.get(batteryType.getId());
    }

}
