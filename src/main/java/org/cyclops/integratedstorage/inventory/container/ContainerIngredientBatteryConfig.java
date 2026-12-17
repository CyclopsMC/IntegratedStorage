package org.cyclops.integratedstorage.inventory.container;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.world.flag.FeatureFlags;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.cyclops.cyclopscore.client.gui.ScreenFactorySafe;
import org.cyclops.cyclopscore.config.extendedconfig.GuiConfig;
import org.cyclops.cyclopscore.inventory.container.ContainerTypeData;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.client.gui.container.ContainerScreenIngredientBattery;

/**
 * Config for {@link ContainerIngredientBattery}.
 * @author rubensworks
 */
public class ContainerIngredientBatteryConfig extends GuiConfig<ContainerIngredientBattery> {

    public ContainerIngredientBatteryConfig() {
        super(IntegratedStorage._instance,
                "battery",
                eConfig -> new ContainerTypeData<>(ContainerIngredientBattery::new, FeatureFlags.VANILLA_SET));
    }

    @OnlyIn(Dist.CLIENT)
    @Override
    public <U extends Screen & MenuAccess<ContainerIngredientBattery>> MenuScreens.ScreenConstructor<ContainerIngredientBattery, U> getScreenFactory() {
        return new ScreenFactorySafe<>(ContainerScreenIngredientBattery::new);
    }

}
