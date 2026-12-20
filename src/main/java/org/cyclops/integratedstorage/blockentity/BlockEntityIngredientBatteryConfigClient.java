package org.cyclops.integratedstorage.blockentity;

import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;

/**
 * Client part of {@link BlockEntityIngredientBatteryConfig}.
 * @author rubensworks
 */
public class BlockEntityIngredientBatteryConfigClient {

    private final IBatteryType<?, ?> batteryType;

    public BlockEntityIngredientBatteryConfigClient(IBatteryType<?, ?> batteryType) {
        this.batteryType = batteryType;
    }

    public void onRegistered(BlockEntityIngredientBatteryConfig config) {
        IBatteryTypeClient<?> client = IntegratedStorage._instance.getRegistryManager()
                .getRegistry(IBatteryTypeClientRegistry.class).getClient(batteryType);
        if (client != null && client.getBlockEntityRenderer() != null) {
            config.getMod().getProxy().registerRenderer(config.getInstance(), client.getBlockEntityRenderer());
        }
    }

}
