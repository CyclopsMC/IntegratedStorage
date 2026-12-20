package org.cyclops.integratedstorage.inventory.container;

import net.minecraft.world.flag.FeatureFlags;
import org.cyclops.cyclopscore.config.extendedconfig.GuiConfigCommon;
import org.cyclops.cyclopscore.config.extendedconfig.GuiConfigScreenFactoryProvider;
import org.cyclops.cyclopscore.inventory.container.ContainerTypeData;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * Config for {@link ContainerIngredientBattery}.
 * @author rubensworks
 */
public class ContainerIngredientBatteryConfig extends GuiConfigCommon<ContainerIngredientBattery, IntegratedStorage> {

    public ContainerIngredientBatteryConfig() {
        super(IntegratedStorage._instance,
                "battery",
                eConfig -> new ContainerTypeData<>(ContainerIngredientBattery::new, FeatureFlags.VANILLA_SET));
    }

    @Override
    public GuiConfigScreenFactoryProvider<ContainerIngredientBattery> getScreenFactoryProvider() {
        return new ContainerIngredientBatteryConfigScreenFactoryProvider();
    }

}
