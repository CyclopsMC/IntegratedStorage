package org.cyclops.integratedstorage;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.advancement.criterion.BatteryFilterSetTrigger;
import org.cyclops.integratedstorage.advancement.criterion.BatteryUpgradedTrigger;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.battery.StagedChanges;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.cyclops.integratedstorage.recipe.RecipeBatteryCombination;

import java.util.List;

/**
 * Referenced registry entries.
 * @author rubensworks
 */
public class RegistryEntries {

    public static final DeferredHolder<Block, BlockIngredientBattery> BLOCK_ITEM_BATTERY = DeferredHolder.create(Registries.BLOCK, ResourceLocation.parse("integratedstorage:item_battery"));
    public static final DeferredHolder<Block, BlockIngredientBattery> BLOCK_ITEM_BATTERY_CREATIVE = DeferredHolder.create(Registries.BLOCK, ResourceLocation.parse("integratedstorage:item_battery_creative"));
    public static final DeferredHolder<Block, BlockIngredientBattery> BLOCK_FLUID_BATTERY = DeferredHolder.create(Registries.BLOCK, ResourceLocation.parse("integratedstorage:fluid_battery"));
    public static final DeferredHolder<Block, BlockIngredientBattery> BLOCK_FLUID_BATTERY_CREATIVE = DeferredHolder.create(Registries.BLOCK, ResourceLocation.parse("integratedstorage:fluid_battery_creative"));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityIngredientBattery>> BLOCK_ENTITY_ITEM_BATTERY = DeferredHolder.create(Registries.BLOCK_ENTITY_TYPE, ResourceLocation.parse("integratedstorage:item_battery"));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityIngredientBattery>> BLOCK_ENTITY_FLUID_BATTERY = DeferredHolder.create(Registries.BLOCK_ENTITY_TYPE, ResourceLocation.parse("integratedstorage:fluid_battery"));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COMPONENT_STORE_ID = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:store_id"));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> COMPONENT_CAPACITY = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:capacity"));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ContentSummary>> COMPONENT_CONTENT_SUMMARY = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:content_summary"));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COMPONENT_PRIORITY = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:priority"));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COMPONENT_CHANNEL = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:channel"));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<Integer>>> COMPONENT_PENDING_STORE_IDS = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:pending_store_ids"));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LockedTypes<?>>> COMPONENT_LOCKED_TYPES = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:locked_types"));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> COMPONENT_VOID_OVERFLOW = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:void_overflow"));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<StagedChanges<?>>> COMPONENT_STAGED_CHANGES = DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.parse("integratedstorage:staged_changes"));

    public static final DeferredHolder<MenuType<?>, MenuType<ContainerIngredientBattery>> CONTAINER_BATTERY = DeferredHolder.create(Registries.MENU, ResourceLocation.parse("integratedstorage:battery"));

    public static final DeferredHolder<CriterionTrigger<?>, BatteryUpgradedTrigger> CRITERION_TRIGGER_BATTERY_UPGRADED = DeferredHolder.create(Registries.TRIGGER_TYPE, ResourceLocation.parse("integratedstorage:battery_upgraded"));
    public static final DeferredHolder<CriterionTrigger<?>, BatteryFilterSetTrigger> CRITERION_TRIGGER_BATTERY_FILTER_SET = DeferredHolder.create(Registries.TRIGGER_TYPE, ResourceLocation.parse("integratedstorage:battery_filter_set"));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<RecipeBatteryCombination>> RECIPESERIALIZER_BATTERY_COMBINATION = DeferredHolder.create(Registries.RECIPE_SERIALIZER, ResourceLocation.parse("integratedstorage:crafting_special_battery_combination"));

}
