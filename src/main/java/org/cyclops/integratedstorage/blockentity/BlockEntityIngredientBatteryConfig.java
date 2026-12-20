package org.cyclops.integratedstorage.blockentity;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.cyclops.cyclopscore.config.extendedconfig.BlockEntityConfigCommon;
import org.cyclops.cyclopscore.init.ModBaseNeoForge;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.block.BlockIngredientBatteryConfig;

import java.util.Set;

/**
 * Config for the block entity of the normal and creative battery of a battery type.
 * @author rubensworks
 */
public class BlockEntityIngredientBatteryConfig extends BlockEntityConfigCommon<BlockEntityIngredientBattery, ModBaseNeoForge<?>> {

    private final IBatteryType<?, ?> batteryType;

    public BlockEntityIngredientBatteryConfig(ModBaseNeoForge<?> mod, IBatteryType<?, ?> batteryType) {
        super(
                mod,
                BlockIngredientBatteryConfig.getName(batteryType, false),
                eConfig -> new BlockEntityType<>(
                        (pos, state) -> new BlockEntityIngredientBattery(eConfig.getInstance(), pos, state),
                        Set.of(getBlock(mod, batteryType, false), getBlock(mod, batteryType, true))
                )
        );
        this.batteryType = batteryType;
        mod.getModEventBus().addListener(new BlockEntityIngredientBattery.CapabilityRegistrar(this::getInstance, batteryType)::register);
    }

    @Override
    public void onRegistryRegistered() {
        super.onRegistryRegistered();
        if (getMod().getModHelpers().getMinecraftHelpers().isClientSide()) {
            new BlockEntityIngredientBatteryConfigClient(batteryType).onRegistered(this);
        }
    }

    protected static Block getBlock(ModBaseNeoForge<?> mod, IBatteryType<?, ?> batteryType, boolean creative) {
        return DeferredHolder.create(Registries.BLOCK, BlockIngredientBatteryConfig.getId(mod, batteryType, creative)).get();
    }

    /**
     * @param mod The mod that registers the battery.
     * @param batteryType A battery type.
     * @return A holder of the block entity type of the batteries of the given type.
     */
    public static DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityIngredientBattery>> getHolder(ModBaseNeoForge<?> mod, IBatteryType<?, ?> batteryType) {
        Identifier id = BlockIngredientBatteryConfig.getId(mod, batteryType, false);
        return DeferredHolder.create(Registries.BLOCK_ENTITY_TYPE, id);
    }

}
