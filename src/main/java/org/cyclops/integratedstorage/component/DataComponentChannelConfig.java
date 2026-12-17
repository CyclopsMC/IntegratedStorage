package org.cyclops.integratedstorage.component;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfig;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * The network channel of a battery item.
 * @author rubensworks
 */
public class DataComponentChannelConfig extends DataComponentConfig<Integer> {

    public DataComponentChannelConfig() {
        super(IntegratedStorage._instance, "channel", builder -> builder
                .persistent(Codec.INT)
                .networkSynchronized(ByteBufCodecs.VAR_INT));
    }
}
