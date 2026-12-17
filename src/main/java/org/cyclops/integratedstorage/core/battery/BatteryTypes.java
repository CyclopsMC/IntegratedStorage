package org.cyclops.integratedstorage.core.battery;

import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.api.battery.IBatteryTypeRegistry;

/**
 * Collection of battery types.
 * @author rubensworks
 */
public final class BatteryTypes {

    public static final IBatteryTypeRegistry REGISTRY = IntegratedStorage._instance.getRegistryManager().getRegistry(IBatteryTypeRegistry.class);

    public static final ItemBatteryType ITEM = REGISTRY.register(new ItemBatteryType());
    public static final FluidBatteryType FLUID = REGISTRY.register(new FluidBatteryType());

}
