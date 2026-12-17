package org.cyclops.integratedstorage.component;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfig;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * The id of the store that a battery item holds.
 * @author rubensworks
 */
public class DataComponentStoreIdConfig extends DataComponentConfig<Integer> {

    public DataComponentStoreIdConfig() {
        super(IntegratedStorage._instance, "store_id", builder -> builder
                .persistent(ExtraCodecs.NON_NEGATIVE_INT)
                .networkSynchronized(ByteBufCodecs.VAR_INT));
    }
}
