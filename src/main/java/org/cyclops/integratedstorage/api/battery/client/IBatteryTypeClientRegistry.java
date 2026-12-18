package org.cyclops.integratedstorage.api.battery.client;

import org.cyclops.cyclopscore.init.IRegistry;
import org.cyclops.integratedstorage.api.battery.IBatteryType;

import javax.annotation.Nullable;

/**
 * Client-side registry for {@link IBatteryTypeClient}, which only exists on the client.
 *
 * Handlers must be registered during mod construction,
 * as the renderers of placed batteries are registered together with their block entity types.
 *
 * @author rubensworks
 */
public interface IBatteryTypeClientRegistry extends IRegistry {

    /**
     * Register the client handler of a battery type.
     * @param batteryType The battery type.
     * @param client Its client handler.
     * @param <T> The instance type.
     * @throws IllegalArgumentException If the type already has a client handler.
     */
    public <T> void register(IBatteryType<T, ?> batteryType, IBatteryTypeClient<T> client) throws IllegalArgumentException;

    /**
     * @param batteryType A battery type.
     * @return Its client handler, or null if it has none.
     * @param <T> The instance type.
     */
    @Nullable
    public <T> IBatteryTypeClient<T> getClient(IBatteryType<T, ?> batteryType);

}
