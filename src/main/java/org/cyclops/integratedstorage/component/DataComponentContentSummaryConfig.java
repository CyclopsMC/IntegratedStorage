package org.cyclops.integratedstorage.component;

import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfig;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.core.battery.ContentSummary;

/**
 * A summary of the contents of a battery item.
 * @author rubensworks
 */
public class DataComponentContentSummaryConfig extends DataComponentConfig<ContentSummary> {

    public DataComponentContentSummaryConfig() {
        super(IntegratedStorage._instance, "content_summary", builder -> builder
                .persistent(ContentSummary.CODEC)
                .networkSynchronized(ContentSummary.STREAM_CODEC));
    }
}
