package org.cyclops.integratedstorage.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.codec.ByteBufCodecs;
import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * The capacity of a battery item, in capacity units.
 * @author rubensworks
 */
public class DataComponentCapacityConfig extends DataComponentConfigCommon<Long, IntegratedStorage> {

    public DataComponentCapacityConfig() {
        super(IntegratedStorage._instance, "capacity", builder -> builder
                .persistent(Codec.LONG.validate(capacity -> capacity >= 0 ? DataResult.success(capacity) : DataResult.error(() -> "Capacity must be non-negative: " + capacity)))
                .networkSynchronized(ByteBufCodecs.VAR_LONG));
    }
}
