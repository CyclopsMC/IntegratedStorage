package org.cyclops.integratedstorage.blockentity;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.cyclops.cyclopscore.config.extendedconfig.BlockEntityConfig;
import org.cyclops.cyclopscore.init.ModBase;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;
import org.cyclops.integratedstorage.block.BlockIngredientBatteryConfig;

import java.util.Set;

/**
 * Config for the block entity of the normal and creative battery of a battery type.
 * @author rubensworks
 */
public class BlockEntityIngredientBatteryConfig extends BlockEntityConfig<BlockEntityIngredientBattery> {

    private final IBatteryType<?, ?> batteryType;

    public BlockEntityIngredientBatteryConfig(ModBase<?> mod, IBatteryType<?, ?> batteryType) {
        super(
                mod,
                BlockIngredientBatteryConfig.getName(batteryType, false),
                eConfig -> new BlockEntityType<>(
                        (pos, state) -> new BlockEntityIngredientBattery(eConfig.getInstance(), pos, state),
                        Set.of(getBlock(mod, batteryType, false), getBlock(mod, batteryType, true)),
                        null
                )
        );
        this.batteryType = batteryType;
        mod.getModEventBus().addListener(new BlockEntityIngredientBattery.CapabilityRegistrar(this::getInstance, batteryType)::register);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void onRegistered() {
        super.onRegistered();
        IBatteryTypeClient<?> client = IntegratedStorage._instance.getRegistryManager()
                .getRegistry(IBatteryTypeClientRegistry.class).getClient(batteryType);
        if (client != null && client.getBlockEntityRenderer() != null) {
            getMod().getProxy().registerRenderer(getInstance(), client.getBlockEntityRenderer());
        }
    }

    protected static Block getBlock(ModBase<?> mod, IBatteryType<?, ?> batteryType, boolean creative) {
        return DeferredHolder.create(Registries.BLOCK, BlockIngredientBatteryConfig.getId(mod, batteryType, creative)).get();
    }

    /**
     * @param mod The mod that registers the battery.
     * @param batteryType A battery type.
     * @return A holder of the block entity type of the batteries of the given type.
     */
    public static DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityIngredientBattery>> getHolder(ModBase<?> mod, IBatteryType<?, ?> batteryType) {
        ResourceLocation id = BlockIngredientBatteryConfig.getId(mod, batteryType, false);
        return DeferredHolder.create(Registries.BLOCK_ENTITY_TYPE, id);
    }

}
