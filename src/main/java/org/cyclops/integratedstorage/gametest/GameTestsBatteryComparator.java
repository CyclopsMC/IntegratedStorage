package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.TEMPLATE_EMPTY;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.itemStore;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.place;

/**
 * Tests the comparator output of batteries.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryComparator {

    private static final BlockPos POS = new BlockPos(2, 1, 2);
    private static final long ITEM_CAPACITY = GeneralConfig.itemBatteryCapacity;
    private static final long FLUID_CAPACITY = GeneralConfig.fluidBatteryCapacity;

    private static int signal(GameTestHelper helper, BlockPos pos) {
        BlockPos absolutePos = helper.absolutePos(pos);
        return helper.getLevel().getBlockState(absolutePos).getAnalogOutputSignal(helper.getLevel(), absolutePos);
    }

    @SuppressWarnings("unchecked")
    private static IIngredientStore<FluidStack, Integer> fluidStore(BlockEntityIngredientBattery battery) {
        return (IIngredientStore<FluidStack, Integer>) battery.getStore();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSignalOfFill(GameTestHelper helper) {
        helper.assertValueEqual(BlockEntityIngredientBattery.getComparatorSignal(0, 100), 0, "empty");
        helper.assertValueEqual(BlockEntityIngredientBattery.getComparatorSignal(1, 100), 1, "one");
        helper.assertValueEqual(BlockEntityIngredientBattery.getComparatorSignal(50, 100), 8, "half");
        helper.assertValueEqual(BlockEntityIngredientBattery.getComparatorSignal(99, 100), 14, "almost full");
        helper.assertValueEqual(BlockEntityIngredientBattery.getComparatorSignal(100, 100), 15, "full");
        helper.assertValueEqual(BlockEntityIngredientBattery.getComparatorSignal(200, 100), 15, "over capacity");
        helper.assertValueEqual(BlockEntityIngredientBattery.getComparatorSignal(Long.MAX_VALUE - 1, Long.MAX_VALUE), 14,
                "almost full with a very large capacity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        helper.assertValueEqual(signal(helper, POS), 0, "empty");
        itemStore(battery).insert(new ItemStack(Items.STONE, 1), false);
        helper.assertValueEqual(signal(helper, POS), 1, "one item");
        itemStore(battery).insert(new ItemStack(Items.DIRT, (int) (ITEM_CAPACITY / 2 - 1)), false);
        helper.assertValueEqual(signal(helper, POS), 8, "half");
        itemStore(battery).insert(new ItemStack(Items.DIRT, (int) (ITEM_CAPACITY / 2)), false);
        helper.assertValueEqual(signal(helper, POS), 15, "full");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get()));
        helper.assertValueEqual(signal(helper, POS), 0, "empty");
        fluidStore(battery).insert(new FluidStack(Fluids.WATER, 1), false);
        helper.assertValueEqual(signal(helper, POS), 1, "one mB");
        fluidStore(battery).insert(new FluidStack(Fluids.LAVA, (int) FLUID_CAPACITY - 1), false);
        helper.assertValueEqual(signal(helper, POS), 15, "full");
        fluidStore(battery).extract(new FluidStack(Fluids.LAVA, 1), FluidMatch.FLUID, 1, false);
        helper.assertValueEqual(signal(helper, POS), 14, "almost full");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get()));
        helper.assertValueEqual(signal(helper, POS), 0, "empty");
        GameTestsBattery.<ItemStack, Integer>creativeStore(battery).add(new ItemStack(Items.STONE));
        helper.assertValueEqual(signal(helper, POS), 15, "with contents");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testComparatorFollowsContents(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        BlockPos comparatorPos = POS.east();
        helper.setBlock(comparatorPos.below(), Blocks.STONE);
        helper.setBlock(comparatorPos, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST));
        helper.runAfterDelay(5, () -> {
            helper.assertValueEqual(comparatorOutput(helper, comparatorPos), 0, "empty");
            itemStore(battery).insert(new ItemStack(Items.STONE, (int) (ITEM_CAPACITY / 2)), false);
            helper.runAfterDelay(5, () -> {
                helper.assertValueEqual(comparatorOutput(helper, comparatorPos), 8, "half");
                itemStore(battery).extract(ITEM_CAPACITY, false);
                helper.runAfterDelay(5, () -> {
                    helper.assertValueEqual(comparatorOutput(helper, comparatorPos), 0, "emptied");
                    helper.succeed();
                });
            });
        });
    }

    private static int comparatorOutput(GameTestHelper helper, BlockPos pos) {
        return ((ComparatorBlockEntity) helper.getBlockEntity(pos)).getOutputSignal();
    }

}
