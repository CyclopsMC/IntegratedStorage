package org.cyclops.integratedstorage;

import net.neoforged.fml.config.ModConfig;
import org.cyclops.cyclopscore.config.ConfigurableProperty;
import org.cyclops.cyclopscore.config.extendedconfig.DummyConfig;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;

/**
 * A config with general options for this mod.
 * @author rubensworks
 *
 */
public class GeneralConfig extends DummyConfig {

    @ConfigurableProperty(category = "general", comment = "The capacity that each distinct item type takes up in item batteries, on top of its count. Changes apply to batteries that are loaded afterwards.", minimalValue = 0, requiresWorldRestart = true, configLocation = ModConfig.Type.SERVER)
    public static int itemBatteryTypeOverhead = 0;

    @ConfigurableProperty(category = "general", comment = "The capacity (in mB) that each distinct fluid type takes up in fluid batteries, on top of its amount. Changes apply to batteries that are loaded afterwards.", minimalValue = 0, requiresWorldRestart = true, configLocation = ModConfig.Type.SERVER)
    public static int fluidBatteryTypeOverhead = 0;

    public GeneralConfig() {
        super(IntegratedStorage._instance, "general");
    }

    public static <T> IStoreCapacityPolicy<T> getItemBatteryCapacityPolicy() {
        return IStoreCapacityPolicy.ofTypeOverhead(Math.max(0, itemBatteryTypeOverhead));
    }

    public static <T> IStoreCapacityPolicy<T> getFluidBatteryCapacityPolicy() {
        return IStoreCapacityPolicy.ofTypeOverhead(Math.max(0, fluidBatteryTypeOverhead));
    }

}
