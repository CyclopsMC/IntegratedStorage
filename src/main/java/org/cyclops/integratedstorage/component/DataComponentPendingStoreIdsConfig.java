package org.cyclops.integratedstorage.component;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;

import java.util.List;

/**
 * The ids of stores that still have to be merged into the store of a battery item, such as after combining batteries.
 * @author rubensworks
 */
public class DataComponentPendingStoreIdsConfig extends DataComponentConfigCommon<List<Integer>, IntegratedStorage> {

    public DataComponentPendingStoreIdsConfig() {
        super(IntegratedStorage._instance, "pending_store_ids", builder -> builder
                .persistent(ExtraCodecs.NON_NEGATIVE_INT.listOf())
                .networkSynchronized(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list())));
    }
}
