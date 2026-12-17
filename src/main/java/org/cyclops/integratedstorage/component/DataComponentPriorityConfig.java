package org.cyclops.integratedstorage.component;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfig;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * The network priority of a battery item.
 * @author rubensworks
 */
public class DataComponentPriorityConfig extends DataComponentConfig<Integer> {

    public DataComponentPriorityConfig() {
        super(IntegratedStorage._instance, "priority", builder -> builder
                .persistent(Codec.INT)
                .networkSynchronized(ByteBufCodecs.VAR_INT));
    }
}
