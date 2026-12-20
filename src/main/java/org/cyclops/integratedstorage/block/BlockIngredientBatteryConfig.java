package org.cyclops.integratedstorage.block;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import org.cyclops.cyclopscore.config.extendedconfig.BlockClientConfig;
import org.cyclops.cyclopscore.config.extendedconfig.BlockConfigCommon;
import org.cyclops.cyclopscore.init.ModBaseNeoForge;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBatteryConfig;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

/**
 * Config for a battery of a battery type.
 * Other mods can use this to add batteries for their own battery types.
 * @author rubensworks
 */
public class BlockIngredientBatteryConfig extends BlockConfigCommon<ModBaseNeoForge<?>> {

    public BlockIngredientBatteryConfig(ModBaseNeoForge<?> mod, IBatteryType<?, ?> batteryType, boolean creative) {
        super(
                mod,
                getName(batteryType, creative),
                (eConfig, properties) -> new BlockIngredientBattery(properties
                        .sound(BlockSoundSets.METAL)
                        .strength(2.0F, 5.0F),
                        batteryType, creative, BlockEntityIngredientBatteryConfig.getHolder(mod, batteryType)),
                (eConfig, block) -> new ItemBlockIngredientBattery((BlockIngredientBattery) block, eConfig.createDefaultItemProperties())
        );
        mod.getModEventBus().addListener(createItemCapabilityRegistrar()::register);
    }

    @Override
    public BlockClientConfig<ModBaseNeoForge<?>> constructBlockClientConfig() {
        return new BlockIngredientBatteryConfigClient(this);
    }

    /**
     * @return The registrar of the capabilities of the battery item, which mods can override for their battery types.
     */
    protected ItemBlockIngredientBattery.CapabilityRegistrar createItemCapabilityRegistrar() {
        return new ItemBlockIngredientBattery.CapabilityRegistrar(() -> (ItemBlockIngredientBattery) getItemInstance());
    }

    /**
     * @param batteryType A battery type.
     * @param creative If the creative battery.
     * @return The name of the battery block of the given type.
     */
    public static String getName(IBatteryType<?, ?> batteryType, boolean creative) {
        return batteryType.getId().getPath() + "_battery" + (creative ? "_creative" : "");
    }

    /**
     * @param mod The mod that registers the battery.
     * @param batteryType A battery type.
     * @param creative If the creative battery.
     * @return The id of the battery block of the given type.
     */
    public static Identifier getId(ModBaseNeoForge<?> mod, IBatteryType<?, ?> batteryType, boolean creative) {
        return Identifier.fromNamespaceAndPath(mod.getModId(), getName(batteryType, creative));
    }
}
