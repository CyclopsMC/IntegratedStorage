package org.cyclops.integratedstorage.component;

import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.core.battery.LockedTypes;

/**
 * The types that a locked battery item accepts, only present if it is locked.
 * @author rubensworks
 */
public class DataComponentLockedTypesConfig extends DataComponentConfigCommon<LockedTypes<?>, IntegratedStorage> {

    public DataComponentLockedTypesConfig() {
        super(IntegratedStorage._instance, "locked_types", builder -> builder
                .persistent(LockedTypes.CODEC)
                .networkSynchronized(LockedTypes.STREAM_CODEC));
    }
}
