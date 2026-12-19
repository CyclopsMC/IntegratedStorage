package org.cyclops.integratedstorage.advancement.criterion;

import org.cyclops.cyclopscore.config.extendedconfig.CriterionTriggerConfig;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * @author rubensworks
 */
public class BatteryFilterSetTriggerConfig extends CriterionTriggerConfig<BatteryFilterSetTrigger.Instance> {

    public BatteryFilterSetTriggerConfig() {
        super(
                IntegratedStorage._instance,
                "battery_filter_set",
                new BatteryFilterSetTrigger()
        );
    }

}
