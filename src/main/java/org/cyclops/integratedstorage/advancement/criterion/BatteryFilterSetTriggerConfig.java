package org.cyclops.integratedstorage.advancement.criterion;

import org.cyclops.cyclopscore.config.extendedconfig.CriterionTriggerConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * @author rubensworks
 */
public class BatteryFilterSetTriggerConfig extends CriterionTriggerConfigCommon<BatteryFilterSetTrigger.Instance, IntegratedStorage> {

    public BatteryFilterSetTriggerConfig() {
        super(
                IntegratedStorage._instance,
                "battery_filter_set",
                new BatteryFilterSetTrigger()
        );
    }

}
