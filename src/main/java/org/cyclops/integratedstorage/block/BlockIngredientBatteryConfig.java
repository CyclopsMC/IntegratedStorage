package org.cyclops.integratedstorage.block;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.cyclops.cyclopscore.config.extendedconfig.BlockConfig;
import org.cyclops.cyclopscore.init.ModBase;
import org.cyclops.integrateddynamics.IntegratedDynamics;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBatteryConfig;

import java.util.Collection;
import java.util.Collections;

/**
 * Config for a battery of a battery type.
 * Other mods can use this to add batteries for their own battery types.
 * @author rubensworks
 */
public class BlockIngredientBatteryConfig extends BlockConfig {

    public BlockIngredientBatteryConfig(ModBase<?> mod, IBatteryType<?, ?> batteryType, boolean creative) {
        super(
                mod,
                getName(batteryType, creative),
                eConfig -> new BlockIngredientBattery(Block.Properties.of()
                        .sound(SoundType.METAL)
                        .strength(2.0F, 5.0F),
                        batteryType, creative, BlockEntityIngredientBatteryConfig.getHolder(mod, batteryType)),
                (eConfig, block) -> new BlockItem(block, new Item.Properties())
        );
        mod.getModEventBus().addListener(this::fillCreativeTab);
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
    public static ResourceLocation getId(ModBase<?> mod, IBatteryType<?, ?> batteryType, boolean creative) {
        return ResourceLocation.fromNamespaceAndPath(mod.getModId(), getName(batteryType, creative));
    }

    @Override
    protected Collection<ItemStack> defaultCreativeTabEntries() {
        return Collections.emptyList();
    }

    protected void fillCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == IntegratedDynamics._instance.getDefaultCreativeTab()) {
            event.accept(new ItemStack(getInstance()), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }
}
