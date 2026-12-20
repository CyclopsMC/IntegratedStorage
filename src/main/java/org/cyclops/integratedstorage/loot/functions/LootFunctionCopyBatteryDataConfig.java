package org.cyclops.integratedstorage.loot.functions;

import org.cyclops.cyclopscore.config.extendedconfig.LootFunctionConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * @author rubensworks
 */
public class LootFunctionCopyBatteryDataConfig extends LootFunctionConfigCommon<IntegratedStorage> {
    public LootFunctionCopyBatteryDataConfig() {
        super(IntegratedStorage._instance, "copy_battery_data", LootFunctionCopyBatteryData.CODEC);
    }
}
