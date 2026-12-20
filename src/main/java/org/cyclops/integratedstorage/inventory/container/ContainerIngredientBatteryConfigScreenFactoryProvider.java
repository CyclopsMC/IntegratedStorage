package org.cyclops.integratedstorage.inventory.container;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import org.cyclops.cyclopscore.client.gui.ScreenFactorySafe;
import org.cyclops.cyclopscore.config.extendedconfig.GuiConfigScreenFactoryProvider;
import org.cyclops.integratedstorage.client.gui.container.ContainerScreenIngredientBattery;

/**
 * @author rubensworks
 */
public class ContainerIngredientBatteryConfigScreenFactoryProvider extends GuiConfigScreenFactoryProvider<ContainerIngredientBattery> {
    @Override
    public <U extends Screen & MenuAccess<ContainerIngredientBattery>> MenuScreens.ScreenConstructor<ContainerIngredientBattery, U> getScreenFactory() {
        return new ScreenFactorySafe<>(ContainerScreenIngredientBattery::new);
    }
}
