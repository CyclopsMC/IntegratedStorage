package org.cyclops.integratedstorage;

import org.cyclops.cyclopscore.config.ModConfigLocation;
import org.cyclops.cyclopscore.config.ConfigurablePropertyCommon;
import org.cyclops.cyclopscore.config.extendedconfig.DummyConfigCommon;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.StoreCapacityPolicyQuantity;

/**
 * A config with general options for this mod.
 * @author rubensworks
 *
 */
public class GeneralConfig extends DummyConfigCommon<IntegratedStorage> {

    @ConfigurablePropertyCommon(category = "general", comment = "The capacity of a new item battery.", minimalValue = 0, configLocation = ModConfigLocation.SYNCED)
    public static int itemBatteryCapacity = 4096;

    @ConfigurablePropertyCommon(category = "general", comment = "The capacity (in mB) of a new fluid battery.", minimalValue = 0, configLocation = ModConfigLocation.SYNCED)
    public static int fluidBatteryCapacity = 256000;

    @ConfigurablePropertyCommon(category = "general", comment = "The capacity that each distinct item type takes up in item batteries, on top of item count.", minimalValue = 0, requiresWorldRestart = true, configLocation = ModConfigLocation.SYNCED)
    public static int itemBatteryTypeOverhead = 0;

    @ConfigurablePropertyCommon(category = "general", comment = "The capacity (in mB) that each distinct fluid type takes up in fluid batteries, on top of fluid amount.", minimalValue = 0, requiresWorldRestart = true, configLocation = ModConfigLocation.SYNCED)
    public static int fluidBatteryTypeOverhead = 0;

    @ConfigurablePropertyCommon(category = "general", comment = "The base energy usage of a battery in a network, which is multiplied by the energy usage multiplier of Integrated Dynamics.", minimalValue = 0, configLocation = ModConfigLocation.SYNCED)
    public static int batteryBaseConsumption = 2;

    @ConfigurablePropertyCommon(category = "general", comment = "The number of minutes after which stores that are not used by any loaded battery are unloaded from memory. 0 disables unloading.", minimalValue = 0, configLocation = ModConfigLocation.SYNCED)
    public static int unusedStoreUnloadMinutes = 0;

    @ConfigurablePropertyCommon(category = "general", comment = "If item batteries show their fill level in the color of their largest item type.", configLocation = ModConfigLocation.CLIENT)
    public static boolean itemBatteryRenderFill = true;

    @ConfigurablePropertyCommon(category = "general", comment = "If item batteries show the icons of their largest item types.", configLocation = ModConfigLocation.CLIENT)
    public static boolean itemBatteryRenderIcons = true;

    @ConfigurablePropertyCommon(category = "general", comment = "If the icons of the placed item battery that you look at slowly float around their place.", configLocation = ModConfigLocation.CLIENT)
    public static boolean itemBatteryIconDrift = true;

    public GeneralConfig() {
        super(IntegratedStorage._instance, "general");
    }

    /**
     * @param component An ingredient component.
     * @return The capacity policy for stores of the given component.
     * @param <T> The instance type.
     */
    public static <T, M> IStoreCapacityPolicy<T> getCapacityPolicy(IngredientComponent<T, M> component) {
        IBatteryType<T, M> type = BatteryTypes.REGISTRY.getBatteryType(component);
        return type != null ? type.getCapacityPolicy() : StoreCapacityPolicyQuantity.getInstance();
    }

    public static <T> IStoreCapacityPolicy<T> getItemBatteryCapacityPolicy() {
        return IStoreCapacityPolicy.ofTypeOverhead(Math.max(0, itemBatteryTypeOverhead));
    }

    public static <T> IStoreCapacityPolicy<T> getFluidBatteryCapacityPolicy() {
        return IStoreCapacityPolicy.ofTypeOverhead(Math.max(0, fluidBatteryTypeOverhead));
    }

}
