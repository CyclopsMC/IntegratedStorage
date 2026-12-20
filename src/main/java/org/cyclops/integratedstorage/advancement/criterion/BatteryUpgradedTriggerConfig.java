package org.cyclops.integratedstorage.advancement.criterion;

import org.cyclops.cyclopscore.config.extendedconfig.CriterionTriggerConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * @author rubensworks
 */
public class BatteryUpgradedTriggerConfig extends CriterionTriggerConfigCommon<BatteryUpgradedTrigger.Instance, IntegratedStorage> {

    public BatteryUpgradedTriggerConfig() {
        super(
                IntegratedStorage._instance,
                "battery_upgraded",
                new BatteryUpgradedTrigger()
        );
    }

}
