package org.cyclops.integratedstorage.block;

import org.cyclops.cyclopscore.config.extendedconfig.BlockClientConfig;
import org.cyclops.cyclopscore.config.extendedconfig.BlockConfigCommon;
import org.cyclops.cyclopscore.init.ModBaseNeoForge;

/**
 * Client config for a battery of a battery type.
 * @author rubensworks
 */
public class BlockIngredientBatteryConfigClient extends BlockClientConfig<ModBaseNeoForge<?>> {
    public BlockIngredientBatteryConfigClient(BlockConfigCommon<ModBaseNeoForge<?>> blockConfig) {
        super(blockConfig);
    }
}
