package org.cyclops.integratedstorage;

import net.neoforged.fml.config.ModConfig;
import org.cyclops.cyclopscore.config.ConfigurableProperty;
import org.cyclops.cyclopscore.config.extendedconfig.DummyConfig;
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
public class GeneralConfig extends DummyConfig {

    @ConfigurableProperty(category = "general", comment = "The capacity of a new item battery.", minimalValue = 0, configLocation = ModConfig.Type.SERVER)
    public static int itemBatteryCapacity = 4096;

    @ConfigurableProperty(category = "general", comment = "The capacity (in mB) of a new fluid battery.", minimalValue = 0, configLocation = ModConfig.Type.SERVER)
    public static int fluidBatteryCapacity = 16000;

    @ConfigurableProperty(category = "general", comment = "The capacity that each distinct item type takes up in item batteries, on top of item count.", minimalValue = 0, requiresWorldRestart = true, configLocation = ModConfig.Type.SERVER)
    public static int itemBatteryTypeOverhead = 0;

    @ConfigurableProperty(category = "general", comment = "The capacity (in mB) that each distinct fluid type takes up in fluid batteries, on top of fluid amount.", minimalValue = 0, requiresWorldRestart = true, configLocation = ModConfig.Type.SERVER)
    public static int fluidBatteryTypeOverhead = 0;

    @ConfigurableProperty(category = "general", comment = "The number of minutes after which stores that are not used by any loaded battery are unloaded from memory. 0 disables unloading.", minimalValue = 0, configLocation = ModConfig.Type.SERVER)
    public static int unusedStoreUnloadMinutes = 0;

    @ConfigurableProperty(category = "general", comment = "If placed item batteries show their fill level in the average color of their contents.", configLocation = ModConfig.Type.CLIENT)
    public static boolean itemBatteryRenderFill = true;

    @ConfigurableProperty(category = "general", comment = "If placed item batteries show the icons of their largest item types.", configLocation = ModConfig.Type.CLIENT)
    public static boolean itemBatteryRenderIcons = true;

    @ConfigurableProperty(category = "general", comment = "If placed item batteries show their item types one after another on a turning drum, instead of their largest item types at once.", configLocation = ModConfig.Type.CLIENT)
    public static boolean itemBatteryIconCarousel = true;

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
