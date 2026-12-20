package org.cyclops.integratedstorage.component;

import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.core.battery.StagedChanges;

/**
 * Changes to the contents of a battery item that are not applied to its store yet.
 * @author rubensworks
 */
public class DataComponentStagedChangesConfig extends DataComponentConfigCommon<StagedChanges<?>, IntegratedStorage> {

    public DataComponentStagedChangesConfig() {
        super(IntegratedStorage._instance, "staged_changes", builder -> builder
                .persistent(StagedChanges.CODEC)
                .networkSynchronized(StagedChanges.STREAM_CODEC));
    }
}
