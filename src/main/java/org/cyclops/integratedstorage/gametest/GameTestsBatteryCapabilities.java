package org.cyclops.integratedstorage.gametest;

import com.google.common.collect.Lists;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import org.cyclops.commoncapabilities.api.capability.Capabilities;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ISlotlessItemHandler;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageHandler;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
        GameTestsBattery.<ItemStack, Integer>creativeStore(battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())).add(new ItemStack(Items.STONE));
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper, POS, IngredientComponent.ITEMSTACK, Direction.UP);
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 5), false).isEmpty(), "provided type is voided");
        helper.assertValueEqual(storage.insert(new ItemStack(Items.DIRT, 5), false).getCount(), 5, "other type is refused");
        for (int i = 0; i < 3; i++) {
            ItemStack extracted = storage.extract(new ItemStack(Items.STONE, 64), ItemMatch.ITEM, false);
            helper.assertValueEqual(extracted.getCount(), 64, "extracted from creative");
        }
        helper.succeed();
    }

    private static IItemHandler itemHandler(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), Direction.UP);
    }

    private static IFluidHandler fluidHandler(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, helper.absolutePos(pos), Direction.UP);
    }

    private static void assertStack(GameTestHelper helper, ItemStack actual, Item item, int count, String message) {
        helper.assertTrue(actual.is(item) && actual.getCount() == count, message + ": expected " + count + " " + item + ", got " + actual);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testHandlersOnlyForOwnComponent(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        battery(helper, POS.east(2), RegistryEntries.BLOCK_FLUID_BATTERY.get());
        helper.assertTrue(itemHandler(helper, POS) != null, "item handler on item battery");
        helper.assertTrue(fluidHandler(helper, POS) == null, "no fluid handler on item battery");
        helper.assertTrue(fluidHandler(helper, POS.east(2)) != null, "fluid handler on fluid battery");
        helper.assertTrue(itemHandler(helper, POS.east(2)) == null, "no item handler on fluid battery");
        helper.assertTrue(helper.getLevel().getCapability(Capabilities.SlotlessItemHandler.BLOCK, helper.absolutePos(POS.east(2)), Direction.UP) == null, "no slotless item handler on fluid battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerSlots(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IItemHandler handler = itemHandler(helper, POS);
        helper.assertValueEqual(handler.getSlots(), 1, "slots when empty");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STONE, 100), false).isEmpty(), "inserted stone");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.DIRT, 10), false).isEmpty(), "inserted dirt");
        helper.assertValueEqual(handler.getSlots(), 3, "slots");
        helper.assertTrue(handler.getStackInSlot(0).isEmpty(), "insert slot is empty");
        assertStack(helper, handler.getStackInSlot(1), Items.STONE, 100, "stone slot has the real count");
        assertStack(helper, handler.getStackInSlot(2), Items.DIRT, 10, "dirt slot");
        IIngredientStore<ItemStack, Integer> store = store(battery);
        int free = (int) (store.getCapacity() - store.getUsed());
        helper.assertValueEqual(handler.getSlotLimit(1), 100 + free, "stone slot limit");
        helper.assertValueEqual(handler.getSlotLimit(0), free, "insert slot limit");
        helper.assertTrue(handler.insertItem(2, new ItemStack(Items.SAND, 5), false).isEmpty(), "inserted sand into the dirt slot");
        assertStack(helper, handler.getStackInSlot(3), Items.SAND, 5, "sand slot");
        helper.assertTrue(handler.getStackInSlot(4).isEmpty() && handler.getStackInSlot(-1).isEmpty(), "out of range slots are empty");
        helper.assertTrue(handler.extractItem(0, 64, false).isEmpty(), "nothing extracted from the insert slot");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerSlotStability(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IItemHandler handler = itemHandler(helper, POS);
        handler.insertItem(0, new ItemStack(Items.STONE, 10), false);
        handler.insertItem(0, new ItemStack(Items.DIRT, 10), false);
        handler.insertItem(0, new ItemStack(Items.SAND, 10), false);
        assertStack(helper, handler.extractItem(1, 4, false), Items.STONE, 4, "partial extraction");
        assertStack(helper, handler.getStackInSlot(1), Items.STONE, 6, "stone keeps its slot");
        assertStack(helper, handler.getStackInSlot(2), Items.DIRT, 10, "dirt keeps its slot");
        assertStack(helper, handler.getStackInSlot(3), Items.SAND, 10, "sand keeps its slot");
        assertStack(helper, handler.extractItem(1, 64, false), Items.STONE, 6, "full extraction");
        helper.assertTrue(handler.extractItem(1, 64, false).isEmpty(), "nothing more from the emptied slot");
        helper.assertValueEqual(handler.getSlots(), 4, "slots");
        helper.assertTrue(handler.getStackInSlot(1).isEmpty(), "emptied slot stays empty");
        assertStack(helper, handler.getStackInSlot(2), Items.DIRT, 10, "dirt keeps its slot");
        assertStack(helper, handler.getStackInSlot(3), Items.SAND, 10, "sand keeps its slot");
        handler.insertItem(0, new ItemStack(Items.GRAVEL, 5), false);
        assertStack(helper, handler.getStackInSlot(1), Items.GRAVEL, 5, "new type takes the emptied slot");
        assertStack(helper, handler.extractItem(3, 64, false), Items.SAND, 10, "extraction from the last slot");
        helper.assertValueEqual(handler.getSlots(), 3, "trailing emptied slot is dropped");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerRealCounts(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IItemHandler handler = itemHandler(helper, POS);
        handler.insertItem(0, new ItemStack(Items.COBBLESTONE, 1000), false);
        handler.insertItem(0, new ItemStack(Items.ENDER_PEARL, 300), false);
        assertStack(helper, handler.getStackInSlot(1), Items.COBBLESTONE, 1000, "cobblestone count");
        assertStack(helper, handler.getStackInSlot(2), Items.ENDER_PEARL, 300, "ender pearl count");
        assertStack(helper, handler.extractItem(1, 500, true), Items.COBBLESTONE, 64, "one stack per extraction");
        assertStack(helper, handler.extractItem(2, 500, false), Items.ENDER_PEARL, 16, "one stack of ender pearls per extraction");
        assertStack(helper, handler.getStackInSlot(2), Items.ENDER_PEARL, 284, "remaining ender pearls");
        helper.succeed();
    }

    // TODO: When updating to NeoForge's transaction-based transfer API (MC 1.21.9+), port this test to ResourceHandlerBattery instead of removing it.
    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerExtractLoopOnOneSlot(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IItemHandler handler = itemHandler(helper, POS);
        handler.insertItem(0, new ItemStack(Items.COBBLESTONE, 10), false);
        handler.insertItem(0, new ItemStack(Items.DIRT, 100), false);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Battery Blade"));
        handler.insertItem(0, sword, false);
        // Like Refined Storage: find the slot once, then extract from it until the requested amount is reached
        int slot = 1;
        helper.assertTrue(handler.getStackInSlot(slot).is(Items.COBBLESTONE), "cobblestone slot");
        int extracted = 0;
        while (extracted < 64) {
            ItemStack stack = handler.extractItem(slot, 64 - extracted, false);
            if (stack.isEmpty()) {
                break;
            }
            helper.assertTrue(stack.is(Items.COBBLESTONE), "only cobblestone is extracted, got " + stack);
            extracted += stack.getCount();
        }
        helper.assertValueEqual(extracted, 10, "extracted cobblestone");
        IIngredientStore<ItemStack, Integer> store = store(battery);
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.DIRT), ItemMatch.ITEM), 100L, "dirt is untouched");
        helper.assertValueEqual(store.getQuantity(sword, ItemMatch.ITEM | ItemMatch.DATA), 1L, "sword is untouched");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerHopperStyleExtractLoop(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IItemHandler handler = itemHandler(helper, POS);
        handler.insertItem(0, new ItemStack(Items.STONE, 200), false);
        handler.insertItem(0, new ItemStack(Items.DIRT, 1), false);
        handler.insertItem(0, new ItemStack(Items.ENDER_PEARL, 40), false);
        for (int i = 0; i < 3; i++) {
            handler.insertItem(0, new ItemStack(Items.DIAMOND_SWORD), false);
        }
        Map<Item, Integer> extracted = new HashMap<>();
        int transfers = 0;
        boolean moved = true;
        // Like hoppers: take from the first slot that can be extracted from
        while (moved) {
            moved = false;
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack simulated = handler.extractItem(slot, 64, true);
                if (!simulated.isEmpty()) {
                    ItemStack stack = handler.extractItem(slot, 64, false);
                    helper.assertTrue(ItemStack.matches(simulated, stack), "simulation matches extraction");
                    helper.assertTrue(stack.getCount() <= stack.getMaxStackSize(), "stack fits its max stack size: " + stack);
                    extracted.merge(stack.getItem(), stack.getCount(), Integer::sum);
                    moved = true;
                    transfers++;
                    break;
                }
            }
            helper.assertTrue(transfers < 100, "extraction ends");
        }
        helper.assertValueEqual(extracted, Map.of(Items.STONE, 200, Items.DIRT, 1, Items.ENDER_PEARL, 40, Items.DIAMOND_SWORD, 3), "extracted");
        helper.assertValueEqual(handler.getSlots(), 1, "slots after emptying");
        helper.assertValueEqual(battery.getStore().getTypeCount(), 0, "store is empty");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = 200)
    public void testItemHandlerHoppers(GameTestHelper helper) {
        BlockPos batteryPos = POS.above();
        battery(helper, batteryPos, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.setBlock(batteryPos.above(), Blocks.HOPPER);
        helper.setBlock(POS, Blocks.HOPPER);
        HopperBlockEntity input = (HopperBlockEntity) helper.getBlockEntity(batteryPos.above());
        input.setItem(0, new ItemStack(Items.STONE, 2));
        input.setItem(1, new ItemStack(Items.DIRT, 1));
        HopperBlockEntity output = (HopperBlockEntity) helper.getBlockEntity(POS);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(output.countItem(Items.STONE), 2, "stone in the lower hopper");
            helper.assertValueEqual(output.countItem(Items.DIRT), 1, "dirt in the lower hopper");
            helper.assertTrue(input.isEmpty(), "upper hopper is empty");
        });
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = 400)
    public void testItemHandlerHoppersDrainFilledBattery(GameTestHelper helper) {
        BlockPos batteryPos = POS.above();
        battery(helper, batteryPos, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IItemHandler handler = itemHandler(helper, batteryPos);
        handler.insertItem(0, new ItemStack(Items.COBBLESTONE, 3), false);
        handler.insertItem(0, new ItemStack(Items.OAK_LOG, 2), false);
        handler.insertItem(0, new ItemStack(Items.ENDER_PEARL, 1), false);
        handler.insertItem(0, new ItemStack(Items.DIAMOND_SWORD), false);
        helper.setBlock(POS, Blocks.HOPPER);
        helper.setBlock(POS.below(), Blocks.CHEST);
        ChestBlockEntity chest = (ChestBlockEntity) helper.getBlockEntity(POS.below());
        helper.succeedWhen(() -> {
            helper.assertValueEqual(chest.countItem(Items.COBBLESTONE), 3, "cobblestone in the chest");
            helper.assertValueEqual(chest.countItem(Items.OAK_LOG), 2, "oak logs in the chest");
            helper.assertValueEqual(chest.countItem(Items.ENDER_PEARL), 1, "ender pearls in the chest");
            helper.assertValueEqual(chest.countItem(Items.DIAMOND_SWORD), 1, "swords in the chest");
            helper.assertValueEqual(handler.getSlots(), 1, "battery is empty");
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerRefusesBatteriesWithStore(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IItemHandler handler = itemHandler(helper, POS);
        ItemStack filled = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        filled.set(RegistryEntries.COMPONENT_STORE_ID, 123);
        helper.assertTrue(!handler.isItemValid(0, filled), "filled battery is not valid");
        helper.assertTrue(handler.insertItem(0, filled, false) == filled, "filled battery refused");
        helper.assertTrue(handler.isItemValid(0, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get())), "empty battery is valid");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerCreative(GameTestHelper helper) {
        GameTestsBattery.<ItemStack, Integer>creativeStore(battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())).add(new ItemStack(Items.STONE));
        IItemHandler handler = itemHandler(helper, POS);
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STONE), false).isEmpty(), "provided type is voided");
        assertStack(helper, handler.insertItem(0, new ItemStack(Items.DIRT, 5), false), Items.DIRT, 5, "other type is refused");
        helper.assertValueEqual(handler.getSlots(), 2, "slots");
        for (int i = 0; i < 3; i++) {
            assertStack(helper, handler.extractItem(1, 64, false), Items.STONE, 64, "extracted from creative");
        }
        int count = (int) Math.min(IngredientComponent.ITEMSTACK.getMatcher().getMaximumQuantity(), Integer.MAX_VALUE);
        assertStack(helper, handler.getStackInSlot(1), Items.STONE, count, "creative slot stays full");
        helper.assertValueEqual(handler.getSlotLimit(1), Integer.MAX_VALUE, "creative slot limit");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSlotlessItemHandler(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ISlotlessItemHandler handler = helper.getLevel().getCapability(Capabilities.SlotlessItemHandler.BLOCK, helper.absolutePos(POS), Direction.UP);
        helper.assertTrue(handler.insertItem(new ItemStack(Items.ENDER_PEARL, 40), false).isEmpty(), "inserted ender pearls");
        helper.assertTrue(handler.insertItem(new ItemStack(Items.STONE, 100), false).isEmpty(), "inserted stone");
        assertStack(helper, handler.extractItem(64, true), Items.ENDER_PEARL, 16, "any extraction is capped to the max stack size");
        assertStack(helper, handler.extractItem(new ItemStack(Items.STONE, 100), ItemMatch.ITEM, false), Items.STONE, 64, "matching extraction is capped to the max stack size");
        helper.assertTrue(handler.extractItem(new ItemStack(Items.STONE, 100), ItemMatch.EXACT, false).isEmpty(), "exact quantity above the max stack size");
        assertStack(helper, handler.extractItem(new ItemStack(Items.STONE, 10), ItemMatch.EXACT, false), Items.STONE, 10, "exact extraction");
        List<ItemStack> found = Lists.newArrayList(handler.findItems(new ItemStack(Items.STONE), ItemMatch.ITEM));
        helper.assertTrue(found.size() == 1, "found stone");
        assertStack(helper, found.get(0), Items.STONE, 26, "found stone");
        helper.assertValueEqual(handler.getLimit(), GeneralConfig.itemBatteryCapacity, "limit");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSlotlessItemHandlerSmallerMaxStackSize(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ISlotlessItemHandler handler = helper.getLevel().getCapability(Capabilities.SlotlessItemHandler.BLOCK, helper.absolutePos(POS), Direction.UP);
        ItemStack small = new ItemStack(Items.STONE, 100);
        small.set(DataComponents.MAX_STACK_SIZE, 16);
        handler.insertItem(small, false);
        assertStack(helper, handler.extractItem(new ItemStack(Items.STONE, 64), ItemMatch.ITEM, true), Items.STONE, 16, "simulated partial match is capped to the variant's max stack size");
        assertStack(helper, handler.extractItem(new ItemStack(Items.STONE, 64), ItemMatch.ITEM, false), Items.STONE, 16, "partial match is capped to the variant's max stack size");
        helper.assertTrue(handler.extractItem(new ItemStack(Items.STONE, 64), ItemMatch.ITEM | ItemMatch.STACKSIZE, false).isEmpty(), "exact quantity above the variant's max stack size");
        assertStack(helper, handler.extractItem(small.copyWithCount(10), ItemMatch.EXACT, true), Items.STONE, 10, "simulated exact extraction");
        helper.assertValueEqual(Lists.newArrayList(handler.getItems()).size(), 1, "items");
        helper.assertValueEqual(store(battery).getQuantity(small, ItemMatch.ITEM | ItemMatch.DATA), 84L, "remaining");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testHandlersIgnoreEmptyAndInvalidArguments(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        IItemHandler itemHandler = itemHandler(helper, POS);
        ISlotlessItemHandler slotless = helper.getLevel().getCapability(Capabilities.SlotlessItemHandler.BLOCK, helper.absolutePos(POS), Direction.UP);
        ItemStack stone = new ItemStack(Items.STONE, 10);
        helper.assertTrue(itemHandler.insertItem(0, ItemStack.EMPTY, false).isEmpty(), "empty stack");
        helper.assertTrue(itemHandler.insertItem(-1, stone, false) == stone, "negative slot");
        helper.assertTrue(itemHandler.insertItem(1, stone, false) == stone, "slot above the slot count");
        helper.assertTrue(slotless.extractItem(64, false).isEmpty(), "extraction when empty");
        slotless.insertItem(stone, false);
        helper.assertTrue(slotless.extractItem(0, false).isEmpty(), "zero extraction");

        BlockPos fluidPos = POS.east();
        battery(helper, fluidPos, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        IFluidHandler fluidHandler = fluidHandler(helper, fluidPos);
        helper.assertTrue(fluidHandler.isFluidValid(0, new FluidStack(Fluids.WATER, 1)), "water is valid");
        helper.assertValueEqual(fluidHandler.fill(FluidStack.EMPTY, IFluidHandler.FluidAction.EXECUTE), 0, "empty fill");
        fluidHandler.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(fluidHandler.drain(FluidStack.EMPTY, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "empty drain");
        helper.assertTrue(fluidHandler.drain(0, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "zero drain");
        helper.assertValueEqual(fluidHandler.getFluidInTank(0).getAmount(), 1000, "water is kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRemovedBatteryHasNoCapabilities(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.assertTrue(battery.getIngredientStorage() != null, "storage while placed");
        helper.setBlock(POS, Blocks.AIR);
        helper.assertTrue(battery.getIngredientStorage() == null, "no storage after removal");
        helper.assertTrue(battery.getItemHandler() == null, "no item handler after removal");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidHandlerFillDrain(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        IFluidHandler handler = fluidHandler(helper, POS);
        helper.assertValueEqual(handler.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE), 1000, "filled water");
        helper.assertValueEqual(handler.fill(new FluidStack(Fluids.LAVA, 500), IFluidHandler.FluidAction.SIMULATE), 500, "simulated lava");
        helper.assertValueEqual(handler.getTanks(), 2, "tanks after simulation");
        helper.assertValueEqual(handler.fill(new FluidStack(Fluids.LAVA, 500), IFluidHandler.FluidAction.EXECUTE), 500, "filled lava");
        helper.assertValueEqual(handler.getTanks(), 3, "tanks");
        helper.assertTrue(FluidStack.matches(handler.getFluidInTank(0), new FluidStack(Fluids.WATER, 1000)), "water tank");
        helper.assertTrue(FluidStack.matches(handler.getFluidInTank(1), new FluidStack(Fluids.LAVA, 500)), "lava tank");
        helper.assertTrue(handler.getFluidInTank(2).isEmpty(), "insert tank is empty");
        int free = GeneralConfig.fluidBatteryCapacity - 1500;
        helper.assertValueEqual(handler.getTankCapacity(0), 1000 + free, "water tank capacity");
        helper.assertValueEqual(handler.getTankCapacity(2), free, "insert tank capacity");
        helper.assertTrue(FluidStack.matches(handler.drain(new FluidStack(Fluids.WATER, 400), IFluidHandler.FluidAction.EXECUTE), new FluidStack(Fluids.WATER, 400)), "drained water");
        helper.assertTrue(FluidStack.matches(handler.drain(10000, IFluidHandler.FluidAction.EXECUTE), new FluidStack(Fluids.WATER, 600)), "drained the first tank");
        helper.assertTrue(FluidStack.matches(handler.getFluidInTank(0), new FluidStack(Fluids.LAVA, 500)), "lava moved into the freed tank");
        helper.assertTrue(FluidStack.matches(handler.drain(new FluidStack(Fluids.LAVA, 500), IFluidHandler.FluidAction.SIMULATE), new FluidStack(Fluids.LAVA, 500)), "simulated drain");
        helper.assertTrue(FluidStack.matches(handler.drain(new FluidStack(Fluids.LAVA, 500), IFluidHandler.FluidAction.EXECUTE), new FluidStack(Fluids.LAVA, 500)), "drained lava");
        helper.assertValueEqual(handler.getTanks(), 1, "tanks after draining");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidHandlerCapacity(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        IFluidHandler handler = fluidHandler(helper, POS);
        int capacity = GeneralConfig.fluidBatteryCapacity;
        helper.assertValueEqual(handler.fill(new FluidStack(Fluids.WATER, capacity + 1000), IFluidHandler.FluidAction.EXECUTE), capacity, "filled up to capacity");
        helper.assertValueEqual(handler.fill(new FluidStack(Fluids.LAVA, 1), IFluidHandler.FluidAction.EXECUTE), 0, "full");
        helper.assertValueEqual(handler.getTankCapacity(0), capacity, "tank capacity");
        helper.succeed();
    }

    // Pipes simulate draining and filling before they execute both
    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidTransferLikePipes(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        IFluidHandler battery = fluidHandler(helper, POS);
        FluidTank waterTank = new FluidTank(5000);
        waterTank.fill(new FluidStack(Fluids.WATER, 5000), IFluidHandler.FluidAction.EXECUTE);

        assertFluid(helper, FluidUtil.tryFluidTransfer(battery, waterTank, 3000, true), Fluids.WATER, 3000, "water into the battery");
        helper.assertValueEqual(waterTank.getFluidAmount(), 2000, "water left in the tank");

        FluidTank lavaTank = new FluidTank(1000);
        lavaTank.fill(new FluidStack(Fluids.LAVA, 500), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(FluidUtil.tryFluidTransfer(lavaTank, battery, 1000, true).isEmpty(), "no water into a lava tank");
        assertFluid(helper, FluidUtil.tryFluidTransfer(battery, lavaTank, 500, true), Fluids.LAVA, 500, "lava into the battery");

        assertFluid(helper, FluidUtil.tryFluidTransfer(new FluidTank(1000), battery, 1000, true), Fluids.WATER, 1000, "water out of the battery");
        FluidTank lavaOnly = new FluidTank(1000, stack -> stack.is(Fluids.LAVA));
        assertFluid(helper, FluidUtil.tryFluidTransfer(lavaOnly, battery, new FluidStack(Fluids.LAVA, 1000), true), Fluids.LAVA, 500, "lava out of the battery");

        int free = GeneralConfig.fluidBatteryCapacity - 2000;
        FluidTank largeTank = new FluidTank(GeneralConfig.fluidBatteryCapacity);
        largeTank.fill(new FluidStack(Fluids.WATER, GeneralConfig.fluidBatteryCapacity), IFluidHandler.FluidAction.EXECUTE);
        assertFluid(helper, FluidUtil.tryFluidTransfer(battery, largeTank, GeneralConfig.fluidBatteryCapacity, true), Fluids.WATER, free, "filled up to capacity");
        helper.assertValueEqual(largeTank.getFluidAmount(), GeneralConfig.fluidBatteryCapacity - free, "rest left in the tank");
        helper.assertTrue(FluidUtil.tryFluidTransfer(battery, largeTank, 1000, true).isEmpty(), "nothing into a full battery");
        helper.succeed();
    }

    private static void assertFluid(GameTestHelper helper, FluidStack actual, Fluid fluid, int amount, String message) {
        helper.assertTrue(actual.is(fluid) && actual.getAmount() == amount, message + ": expected " + amount + " " + fluid + ", got " + actual.getFluid() + " " + actual.getAmount());
    }

}
