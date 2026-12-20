package org.cyclops.integratedstorage.component;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * The network channel of a battery item.
 * @author rubensworks
 */
public class DataComponentChannelConfig extends DataComponentConfigCommon<Integer, IntegratedStorage> {

    public DataComponentChannelConfig() {
        super(IntegratedStorage._instance, "channel", builder -> builder
                .persistent(Codec.INT)
                .networkSynchronized(ByteBufCodecs.VAR_INT));
    }
}
