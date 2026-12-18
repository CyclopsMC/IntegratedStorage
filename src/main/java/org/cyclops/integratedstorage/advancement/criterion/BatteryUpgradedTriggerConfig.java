package org.cyclops.integratedstorage.advancement.criterion;

import org.cyclops.cyclopscore.config.extendedconfig.CriterionTriggerConfig;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * @author rubensworks
 */
public class BatteryUpgradedTriggerConfig extends CriterionTriggerConfig<BatteryUpgradedTrigger.Instance> {

    public BatteryUpgradedTriggerConfig() {
        super(
                IntegratedStorage._instance,
                "battery_upgraded",
                new BatteryUpgradedTrigger()
        );
    }

}
