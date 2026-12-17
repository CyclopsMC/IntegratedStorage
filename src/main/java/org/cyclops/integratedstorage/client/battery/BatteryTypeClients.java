package org.cyclops.integratedstorage.client.battery;

import org.cyclops.cyclopscore.init.ModBase;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;

/**
 * Client handlers of the battery types of this mod.
 * @author rubensworks
 */
public final class BatteryTypeClients {

    private BatteryTypeClients() {
    }

    /**
     * Add the client registry to the given mod, and register the handlers of this mod's battery types.
     * @param mod This mod.
     */
    public static void register(ModBase<?> mod) {
        mod.getRegistryManager().addRegistry(IBatteryTypeClientRegistry.class, BatteryTypeClientRegistry.getInstance());
        BatteryTypeClientRegistry.getInstance().register(BatteryTypes.ITEM, new ItemBatteryTypeClient());
        BatteryTypeClientRegistry.getInstance().register(BatteryTypes.FLUID, new FluidBatteryTypeClient());
    }

}
