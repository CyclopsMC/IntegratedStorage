package org.cyclops.integratedstorage.component;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import org.cyclops.cyclopscore.config.extendedconfig.DataComponentConfigCommon;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * Present if a battery item destroys what does not fit of the types it holds.
 * @author rubensworks
 */
public class DataComponentVoidOverflowConfig extends DataComponentConfigCommon<Unit, IntegratedStorage> {

    public DataComponentVoidOverflowConfig() {
        super(IntegratedStorage._instance, "void_overflow", builder -> builder
                .persistent(Unit.CODEC)
                .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));
    }
}
