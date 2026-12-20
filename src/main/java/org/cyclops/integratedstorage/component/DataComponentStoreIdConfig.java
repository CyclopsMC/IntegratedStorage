package org.cyclops.integratedstorage.component;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * The id of the store that a battery item holds.
 * @author rubensworks
 */
public class DataComponentStoreIdConfig extends DataComponentConfigCommon<Integer, IntegratedStorage> {

    public DataComponentStoreIdConfig() {
        super(IntegratedStorage._instance, "store_id", builder -> builder
                .persistent(ExtraCodecs.NON_NEGATIVE_INT)
                .networkSynchronized(ByteBufCodecs.VAR_INT));
    }
}
