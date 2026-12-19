package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.integrateddynamics.api.network.INetwork;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.blockentity.BlockEntityEnergyBattery;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.network.IngredientBatteryNetworkElement;

import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.battery;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.cable;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.network;

/**
 * Tests the energy that batteries use in a network.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryEnergy {

    public static final String TEMPLATE_EMPTY = "empty10";
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos BATTERY = CABLE.east();
    private static final BlockPos ENERGY_BATTERY = CABLE.west();

    private static IngredientBatteryNetworkElement element(INetwork network) {
        return network.getElements().stream()
                .filter(e -> e instanceof IngredientBatteryNetworkElement)
                .map(e -> (IngredientBatteryNetworkElement) e)
                .findFirst()
                .orElseThrow(() -> new GameTestAssertException("No battery in the network"));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryEnergyUnusedByDefault(GameTestHelper helper) {
        cable(helper, CABLE);
        battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.succeedWhen(() -> {
            IngredientBatteryNetworkElement element = element(network(helper, CABLE));
            helper.assertValueEqual(element.getConsumptionRate(), GeneralConfig.batteryBaseConsumption, "consumption rate");
            // Energy usage is disabled in Integrated Dynamics by default, so batteries are not ticked
            helper.assertFalse(element.isUpdate(), "battery is ticked");
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryUsesNetworkEnergy(GameTestHelper helper) {
        cable(helper, CABLE);
        battery(helper, BATTERY, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        helper.setBlock(ENERGY_BATTERY, org.cyclops.integrateddynamics.RegistryEntries.BLOCK_ENERGY_BATTERY.value());
        BlockEntityEnergyBattery energyBattery = helper.getBlockEntity(ENERGY_BATTERY);
        energyBattery.setEnergyStored(1000);
        int rate = GeneralConfig.batteryBaseConsumption;
        helper.startSequence()
                .thenWaitUntil(() -> {
                    element(network(helper, CABLE));
                    helper.assertTrue(NetworkHelpers.getEnergyNetworkChecked(network(helper, CABLE)).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL)
                            .extract(1000L, true) == 1000L, "energy in the network");
                })
                .thenExecute(() -> {
                    // The multiplier is global, so it is only changed within this tick
                    int multiplier = org.cyclops.integrateddynamics.GeneralConfig.energyConsumptionMultiplier;
                    org.cyclops.integrateddynamics.GeneralConfig.energyConsumptionMultiplier = 3;
                    try {
                        INetwork network = network(helper, CABLE);
                        IngredientBatteryNetworkElement element = element(network);
                        helper.assertTrue(element.isUpdate(), "battery is ticked");

                        helper.assertTrue(network.canUpdate(element), "battery is powered");
                        network.postUpdate(element);
                        helper.assertValueEqual(energyBattery.getEnergyStored(), 1000 - 3 * rate, "energy used by the battery");

                        energyBattery.setEnergyStored(3 * rate - 1);
                        helper.assertFalse(network.canUpdate(element), "battery is powered without enough energy");
                    } finally {
                        org.cyclops.integrateddynamics.GeneralConfig.energyConsumptionMultiplier = multiplier;
                    }
                })
                .thenSucceed();
    }

}
