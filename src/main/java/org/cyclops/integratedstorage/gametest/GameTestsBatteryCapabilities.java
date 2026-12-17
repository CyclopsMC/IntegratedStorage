package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.capability.Capabilities;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageHandler;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tests for the capabilities of batteries.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryCapabilities {

    public static final String TEMPLATE_EMPTY = "empty10";
    private static final BlockPos POS = new BlockPos(2, 1, 2);
    private static final List<Direction> SIDES = Arrays.asList(null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);

    private static BlockEntityIngredientBattery battery(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        if (helper.getBlockEntity(pos) instanceof BlockEntityIngredientBattery battery) {
            return battery;
        }
        throw new GameTestAssertException("Expected a battery at " + pos);
    }

    private static <T, M> IIngredientComponentStorage<T, M> storage(GameTestHelper helper, BlockPos pos, IngredientComponent<T, M> component, Direction side) {
        BlockPos absolutePos = helper.absolutePos(pos);
        return component.getBlockStorage(helper.getLevel(), absolutePos, helper.getLevel().getBlockState(absolutePos), helper.getLevel().getBlockEntity(absolutePos), side);
    }

    @SuppressWarnings("unchecked")
    private static <T, M> IIngredientStore<T, M> store(BlockEntityIngredientBattery battery) {
        return (IIngredientStore<T, M>) battery.getStore();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIngredientStorageOnAllSides(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper, POS, IngredientComponent.ITEMSTACK, null);
        helper.assertTrue(storage instanceof IIngredientComponentStorageChangeEmitter, "storage emits changes");
        for (Direction side : SIDES) {
            IIngredientComponentStorageHandler handler = helper.getLevel().getCapability(Capabilities.IngredientComponentStorageHandler.BLOCK, helper.absolutePos(POS), side);
            helper.assertTrue(handler != null, "handler on side " + side);
            helper.assertTrue(handler.getComponents().contains(IngredientComponent.ITEMSTACK), "item component on side " + side);
            helper.assertTrue(storage(helper, POS, IngredientComponent.ITEMSTACK, side) == storage, "same storage on side " + side);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIngredientStorageInsertExtract(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper, POS, IngredientComponent.ITEMSTACK, Direction.UP);
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 100), false).isEmpty(), "inserted");
        IIngredientStore<ItemStack, Integer> store = store(battery);
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM), 100L, "stored");
        ItemStack extracted = storage.extract(new ItemStack(Items.STONE, 70), ItemMatch.ITEM, false);
        helper.assertTrue(extracted.is(Items.STONE) && extracted.getCount() == 70, "extracted 70 stone, got " + extracted);
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM), 30L, "remaining");
        helper.assertValueEqual(storage.getMaxQuantity(), battery.getCapacity(), "max quantity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIngredientStorageEmitsChanges(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper, POS, IngredientComponent.ITEMSTACK, Direction.UP);
        AtomicInteger additions = new AtomicInteger();
        ((IIngredientComponentStorageChangeEmitter<ItemStack, Integer>) storage).addChangeListener((change, instances) -> {
            if (change == IIngredientComponentStorageChangeEmitter.Change.ADDITION) {
                additions.addAndGet(instances.size());
            }
        });
        storage.insert(new ItemStack(Items.STONE, 10), false);
        storage.insert(new ItemStack(Items.DIRT, 10), true);
        helper.assertValueEqual(additions.get(), 1, "additions");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIngredientStorageRefusesBatteriesWithStore(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper, POS, IngredientComponent.ITEMSTACK, Direction.UP);
        ItemStack filled = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        filled.set(RegistryEntries.COMPONENT_STORE_ID, 123);
        helper.assertTrue(storage.insert(filled, false) == filled, "filled battery refused");
        helper.assertTrue(storage.insert(new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()), false).isEmpty(), "empty battery accepted");
        helper.assertValueEqual(store(battery).getTypeCount(), 1, "types");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIngredientStorageOnlyForOwnComponent(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IIngredientComponentStorageHandler handler = helper.getLevel().getCapability(Capabilities.IngredientComponentStorageHandler.BLOCK, helper.absolutePos(POS), Direction.UP);
        helper.assertTrue(handler.getStorage(IngredientComponent.FLUIDSTACK) == null, "no fluid storage in the handler");
        IIngredientComponentStorage<FluidStack, Integer> fluidStorage = storage(helper, POS, IngredientComponent.FLUIDSTACK, Direction.UP);
        helper.assertTrue(fluidStorage == null || fluidStorage.insert(new FluidStack(Fluids.WATER, 1000), true).getAmount() == 1000, "no fluids accepted");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIngredientStorageFluids(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        IIngredientComponentStorage<FluidStack, Integer> storage = storage(helper, POS, IngredientComponent.FLUIDSTACK, Direction.UP);
        helper.assertTrue(storage instanceof IIngredientComponentStorageChangeEmitter, "storage emits changes");
        helper.assertTrue(storage.insert(new FluidStack(Fluids.WATER, 1000), false).isEmpty(), "inserted");
        IIngredientStore<FluidStack, Integer> store = store(battery);
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID), 1000L, "stored");
        FluidStack extracted = storage.extract(500, false);
        helper.assertTrue(extracted.getFluid() == Fluids.WATER && extracted.getAmount() == 500, "extracted 500 mB water, got " + extracted);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIngredientStorageCreative(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper, POS, IngredientComponent.ITEMSTACK, Direction.UP);
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 5), false).isEmpty(), "inserted");
        for (int i = 0; i < 3; i++) {
            ItemStack extracted = storage.extract(new ItemStack(Items.STONE, 64), ItemMatch.ITEM, false);
            helper.assertValueEqual(extracted.getCount(), 64, "extracted from creative");
        }
        helper.succeed();
    }

}
