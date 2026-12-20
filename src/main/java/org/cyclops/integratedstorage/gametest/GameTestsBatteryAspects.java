package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.cyclops.cyclopscore.datastructure.DimPos;
import org.cyclops.integrateddynamics.api.evaluate.variable.IValueTypeListProxyFactoryTypeRegistry;
import org.cyclops.integratedstorage.command.CommandTestBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.part.aspect.ValueTypeListProxyPositionedBatteryItems;
import net.minecraft.core.BlockPos;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.integrateddynamics.api.evaluate.EvaluationException;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueObjectTypeItemStack;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeDouble;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeList;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeLong;
import org.cyclops.integrateddynamics.core.part.PartTypes;
import org.cyclops.integrateddynamics.gametest.GameTestHelpersIntegratedDynamics;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.part.aspect.BatteryAspects;

import java.util.Arrays;
import java.util.List;

import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.battery;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.store;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.place;

/**
 * Tests for the battery aspects of Integrated Dynamics' readers.
 * @author rubensworks
 */
public class GameTestsBatteryAspects {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    // The ID test helpers place a cable with the reader on its west side
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos BATTERY = CABLE.west();

    private static IIngredientStore<ItemStack, Integer> itemBattery(GameTestHelper helper, ItemStack... contents) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IIngredientStore<ItemStack, Integer> store = store(battery);
        for (ItemStack itemStack : contents) {
            helper.assertTrue(GameTestsBattery.insert(store, itemStack, false).isEmpty(), "contents fit");
        }
        return store;
    }

    private static IIngredientStore<FluidStack, Integer> fluidBattery(GameTestHelper helper, FluidStack... contents) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        IIngredientStore<FluidStack, Integer> store = store(battery);
        for (FluidStack fluidStack : contents) {
            helper.assertTrue(GameTestsBattery.insert(store, fluidStack, false).isEmpty(), "contents fit");
        }
        return store;
    }

    private static ItemStack[] partlyFilled() {
        return new ItemStack[]{
                new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 2),
                new ItemStack(Items.DIAMOND, 10),
                new ItemStack(Items.DIAMOND_SWORD)
        };
    }

    private static boolean itemsEqual(ValueTypeList.ValueList<?, ?> list, List<ItemStack> expected) {
        try {
            if (list.getRawValue().getLength() != expected.size()) {
                return false;
            }
            for (int i = 0; i < expected.size(); i++) {
                ItemStack actual = ((ValueObjectTypeItemStack.ValueItemStack) list.getRawValue().get(i)).getRawValue();
                if (!ItemStack.isSameItemSameComponents(actual, expected.get(i)) || actual.getCount() != expected.get(i).getCount()) {
                    return false;
                }
            }
            return true;
        } catch (EvaluationException e) {
            throw new RuntimeException(e);
        }
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemCapacity(GameTestHelper helper) {
        IIngredientStore<ItemStack, Integer> store = itemBattery(helper, partlyFilled());
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.LONG_CAPACITY,
                ValueTypeLong.ValueLong.of(store.getCapacity()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemUsed(GameTestHelper helper) {
        itemBattery(helper, partlyFilled());
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.LONG_USED,
                ValueTypeLong.ValueLong.of(141));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemFillRatio(GameTestHelper helper) {
        IIngredientStore<ItemStack, Integer> store = itemBattery(helper, partlyFilled());
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.DOUBLE_FILLRATIO,
                ValueTypeDouble.ValueDouble.of(141D / store.getCapacity()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemFillRatioFull(GameTestHelper helper) {
        IIngredientStore<ItemStack, Integer> store = itemBattery(helper);
        while (store.getUsed() < store.getCapacity()) {
            GameTestsBattery.insert(store, new ItemStack(Items.COBBLESTONE, (int) Math.min(64, store.getCapacity() - store.getUsed())), false);
        }
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.DOUBLE_FILLRATIO,
                ValueTypeDouble.ValueDouble.of(1D));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemFillRatioEmpty(GameTestHelper helper) {
        itemBattery(helper);
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.DOUBLE_FILLRATIO,
                ValueTypeDouble.ValueDouble.of(0D));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemItemsHaveFullAmounts(GameTestHelper helper) {
        itemBattery(helper, partlyFilled());
        GameTestHelpersIntegratedDynamics.testReadAspectPredicate(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.LIST_ITEMS,
                list -> itemsEqual(list, List.of(new ItemStack(Items.COBBLESTONE, 130), new ItemStack(Items.DIAMOND, 10), new ItemStack(Items.DIAMOND_SWORD))));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemItemsEmpty(GameTestHelper helper) {
        itemBattery(helper);
        GameTestHelpersIntegratedDynamics.testReadAspectPredicate(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.LIST_ITEMS,
                list -> itemsEqual(list, List.of()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemItemsManyTypes(GameTestHelper helper) {
        List<ItemStack> prototypes = BuiltInRegistries.ITEM.stream()
                .filter(item -> item != Items.AIR)
                .limit(1200)
                .map(ItemStack::new)
                .toList();
        helper.assertValueEqual(prototypes.size(), 1200, "item types");
        long[] amounts = new long[prototypes.size()];
        Arrays.fill(amounts, 100);
        place(helper, BATTERY, CommandTestBattery.createBattery(BatteryTypes.ITEM, RegistryEntries.BLOCK_ITEM_BATTERY.get(),
                prototypes, amounts, prototypes.size() * 100L));
        GameTestHelpersIntegratedDynamics.testReadAspectPredicate(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.LIST_ITEMS,
                list -> itemsEqual(list, prototypes.stream().map(prototype -> prototype.copyWithCount(100)).toList()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemItemsProxy(GameTestHelper helper) throws IValueTypeListProxyFactoryTypeRegistry.SerializationException {
        IIngredientStore<ItemStack, Integer> store = itemBattery(helper, partlyFilled());
        ValueTypeListProxyPositionedBatteryItems proxy = new ValueTypeListProxyPositionedBatteryItems(
                DimPos.of(helper.getLevel(), helper.absolutePos(BATTERY)), Direction.EAST);

        // The battery is read when the list is accessed
        GameTestsBattery.insert(store, new ItemStack(Items.APPLE, 5), false);
        ValueTypeList.ValueList<?, ?> list = ValueTypeList.ValueList.ofFactory(proxy);
        helper.assertTrue(itemsEqual(list, List.of(new ItemStack(Items.COBBLESTONE, 130), new ItemStack(Items.DIAMOND, 10),
                new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.APPLE, 5))), "current contents");
        helper.assertTrue(proxy.get(4).getRawValue().isEmpty(), "out of range");

        // Only the position is serialized
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        BatteryAspects.PROXY_BATTERY_ITEMS.serialize(output, proxy);
        CompoundTag tag = output.buildResult();
        helper.assertFalse(tag.toString().contains("cobblestone"), "no contents in " + tag);
        ValueTypeListProxyPositionedBatteryItems deserialized = BatteryAspects.PROXY_BATTERY_ITEMS.deserialize(
                TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), tag));
        helper.assertTrue(deserialized.equals(proxy), "deserialized proxy has the same contents");
        store.clear();
        helper.assertValueEqual(deserialized.getLength(), 0, "deserialized proxy reads the battery");

        ValueTypeListProxyPositionedBatteryItems elsewhere = new ValueTypeListProxyPositionedBatteryItems(
                DimPos.of(helper.getLevel(), helper.absolutePos(CABLE.above())), Direction.EAST);
        helper.assertValueEqual(elsewhere.getLength(), 0, "no battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemCreative(GameTestHelper helper) {
        battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.DOUBLE_FILLRATIO,
                ValueTypeDouble.ValueDouble.of(1D));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemOnFluidBattery(GameTestHelper helper) {
        fluidBattery(helper, new FluidStack(Fluids.WATER, 1000));
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.LONG_CAPACITY,
                ValueTypeLong.ValueLong.of(0));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemWithoutBattery(GameTestHelper helper) {
        GameTestHelpersIntegratedDynamics.testReadAspectPredicate(CABLE, helper, PartTypes.INVENTORY_READER, BatteryAspects.Item.LIST_ITEMS,
                list -> itemsEqual(list, List.of()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidCapacity(GameTestHelper helper) {
        IIngredientStore<FluidStack, Integer> store = fluidBattery(helper, new FluidStack(Fluids.WATER, 1000), new FluidStack(Fluids.LAVA, 2500));
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.FLUID_READER, BatteryAspects.Fluid.LONG_CAPACITY,
                ValueTypeLong.ValueLong.of(store.getCapacity()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidUsed(GameTestHelper helper) {
        fluidBattery(helper, new FluidStack(Fluids.WATER, 1000), new FluidStack(Fluids.LAVA, 2500));
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.FLUID_READER, BatteryAspects.Fluid.LONG_USED,
                ValueTypeLong.ValueLong.of(3500));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidFillRatio(GameTestHelper helper) {
        IIngredientStore<FluidStack, Integer> store = fluidBattery(helper, new FluidStack(Fluids.WATER, 1000), new FluidStack(Fluids.LAVA, 2500));
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.FLUID_READER, BatteryAspects.Fluid.DOUBLE_FILLRATIO,
                ValueTypeDouble.ValueDouble.of(3500D / store.getCapacity()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidCreative(GameTestHelper helper) {
        battery(helper, BATTERY, RegistryEntries.BLOCK_FLUID_BATTERY_CREATIVE.get());
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.FLUID_READER, BatteryAspects.Fluid.LONG_CAPACITY,
                ValueTypeLong.ValueLong.of(Long.MAX_VALUE));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidOnItemBattery(GameTestHelper helper) {
        itemBattery(helper, partlyFilled());
        GameTestHelpersIntegratedDynamics.testReadAspect(CABLE, helper, PartTypes.FLUID_READER, BatteryAspects.Fluid.LONG_USED,
                ValueTypeLong.ValueLong.of(0));
    }

}
