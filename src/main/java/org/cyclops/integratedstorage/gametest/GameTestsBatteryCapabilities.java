package org.cyclops.integratedstorage.gametest;

import com.google.common.collect.Lists;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import org.cyclops.cyclopscore.gametest.GameTest;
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
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import org.cyclops.commoncapabilities.api.capability.Capabilities;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ISlotlessItemHandler;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageHandler;
import org.cyclops.integratedstorage.GeneralConfig;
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
public class GameTestsBatteryCapabilities {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    private static final BlockPos POS = new BlockPos(2, 1, 2);
    private static final List<Direction> SIDES = Arrays.asList(null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);

    private static BlockEntityIngredientBattery battery(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof BlockEntityIngredientBattery battery) {
            return battery;
        }
        throw new GameTestAssertException(Component.literal("Expected a battery at " + pos), (int) helper.getTick());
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

    private static ResourceHandler<ItemResource> itemHandler(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK, helper.absolutePos(pos), Direction.UP);
    }

    private static ResourceHandler<FluidResource> fluidHandler(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.Fluid.BLOCK, helper.absolutePos(pos), Direction.UP);
    }

    private static void assertStack(GameTestHelper helper, ItemStack actual, Item item, int count, String message) {
        helper.assertTrue(actual.is(item) && actual.getCount() == count, message + ": expected " + count + " " + item + ", got " + actual);
    }

    private static <R extends Resource> void assertIndex(GameTestHelper helper, ResourceHandler<R> handler, int index, R resource, long amount, String message) {
        helper.assertTrue(handler.getResource(index).equals(resource) && handler.getAmountAsLong(index) == amount,
                message + ": expected " + amount + " " + resource + ", got " + handler.getAmountAsLong(index) + " " + handler.getResource(index));
    }

    private static void assertRejected(GameTestHelper helper, Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            return;
        }
        helper.fail(message);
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
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ResourceHandler<ItemResource> handler = itemHandler(helper, POS);
        helper.assertValueEqual(handler.size(), 1, "indexes when empty");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.STONE), 100, false), 100, "inserted stone");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 10, false), 10, "inserted dirt");
        helper.assertValueEqual(handler.size(), 3, "indexes");
        helper.assertTrue(handler.getResource(0).isEmpty() && handler.getAmountAsLong(0) == 0, "insert index is empty");
        assertIndex(helper, handler, 1, ItemResource.of(Items.STONE), 100, "stone index is not capped to the max stack size");
        assertIndex(helper, handler, 2, ItemResource.of(Items.DIRT), 10, "dirt index");
        long free = GeneralConfig.itemBatteryCapacity - 110;
        helper.assertValueEqual(handler.getCapacityAsLong(1, ItemResource.of(Items.STONE)), 100 + free, "stone index capacity");
        helper.assertValueEqual(handler.getCapacityAsLong(0, ItemResource.of(Items.SAND)), free, "insert index capacity");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 2, ItemResource.of(Items.SAND), 5, false), 0, "sand refused by the dirt index");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 1, ItemResource.of(Items.STONE), 5, false), 5, "stone accepted by the stone index");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.SAND), 5, false), 5, "inserted sand");
        assertIndex(helper, handler, 3, ItemResource.of(Items.SAND), 5, "sand index");
        helper.assertTrue(handler.getResource(4).isEmpty() && handler.getResource(-1).isEmpty(), "out of range indexes are empty");
        helper.assertTrue(handler.getAmountAsLong(4) == 0 && handler.getAmountAsLong(-1) == 0, "out of range indexes have no amount");
        helper.assertValueEqual(GameTestsBattery.extract(handler, 0, ItemResource.of(Items.STONE), 64, false), 0, "nothing extracted from the insert index");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerSlotStability(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ResourceHandler<ItemResource> handler = itemHandler(helper, POS);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.STONE), 10, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 10, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.SAND), 10, false);
        helper.assertValueEqual(GameTestsBattery.extract(handler, 1, ItemResource.of(Items.STONE), 4, false), 4, "partial extraction");
        assertIndex(helper, handler, 1, ItemResource.of(Items.STONE), 6, "stone keeps its index");
        assertIndex(helper, handler, 2, ItemResource.of(Items.DIRT), 10, "dirt keeps its index");
        assertIndex(helper, handler, 3, ItemResource.of(Items.SAND), 10, "sand keeps its index");
        helper.assertValueEqual(GameTestsBattery.extract(handler, 1, ItemResource.of(Items.STONE), 64, false), 6, "full extraction");
        helper.assertValueEqual(handler.size(), 3, "indexes");
        assertIndex(helper, handler, 1, ItemResource.of(Items.SAND), 10, "last type moved into the freed index");
        assertIndex(helper, handler, 2, ItemResource.of(Items.DIRT), 10, "dirt keeps its index");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerExtractLoopOnOneSlot(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ResourceHandler<ItemResource> handler = itemHandler(helper, POS);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.COBBLESTONE), 10, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 100, false);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Battery Blade"));
        GameTestsBattery.insert(handler, 0, ItemResource.of(sword), 1, false);
        // Like Refined Storage: find the index once, then extract from it until the requested amount is reached
        int index = 1;
        ItemResource resource = handler.getResource(index);
        helper.assertTrue(resource.is(Items.COBBLESTONE), "cobblestone index");
        int extracted = 0;
        while (extracted < 64) {
            int amount = GameTestsBattery.extract(handler, index, resource, 64 - extracted, false);
            if (amount == 0) {
                break;
            }
            extracted += amount;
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
        ResourceHandler<ItemResource> handler = itemHandler(helper, POS);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.STONE), 200, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 1, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.ENDER_PEARL), 40, false);
        for (int i = 0; i < 3; i++) {
            GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIAMOND_SWORD), 1, false);
        }
        Map<Item, Integer> extracted = new HashMap<>();
        int transfers = 0;
        boolean moved = true;
        // Like hoppers: take from the first index that can be extracted from
        while (moved) {
            moved = false;
            for (int index = 0; index < handler.size(); index++) {
                ItemResource resource = handler.getResource(index);
                if (resource.isEmpty()) {
                    continue;
                }
                int amount = Math.min(64, resource.getMaxStackSize());
                int simulated = GameTestsBattery.extract(handler, index, resource, amount, true);
                if (simulated > 0) {
                    int count = GameTestsBattery.extract(handler, index, resource, amount, false);
                    helper.assertValueEqual(count, simulated, "simulation matches extraction");
                    extracted.merge(resource.getItem(), count, Integer::sum);
                    moved = true;
                    transfers++;
                    break;
                }
            }
            helper.assertTrue(transfers < 100, "extraction ends");
        }
        helper.assertValueEqual(extracted, Map.of(Items.STONE, 200, Items.DIRT, 1, Items.ENDER_PEARL, 40, Items.DIAMOND_SWORD, 3), "extracted");
        helper.assertValueEqual(handler.size(), 1, "indexes after emptying");
        helper.assertValueEqual(battery.getStore().getTypeCount(), 0, "store is empty");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = 200)
    public void testItemHandlerHoppers(GameTestHelper helper) {
        BlockPos batteryPos = POS.above();
        battery(helper, batteryPos, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.setBlock(batteryPos.above(), Blocks.HOPPER);
        helper.setBlock(POS, Blocks.HOPPER);
        HopperBlockEntity input = helper.getBlockEntity(batteryPos.above(), HopperBlockEntity.class);
        input.setItem(0, new ItemStack(Items.STONE, 2));
        input.setItem(1, new ItemStack(Items.DIRT, 1));
        HopperBlockEntity output = helper.getBlockEntity(POS, HopperBlockEntity.class);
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
        ResourceHandler<ItemResource> handler = itemHandler(helper, batteryPos);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.COBBLESTONE), 3, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.OAK_LOG), 2, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.ENDER_PEARL), 1, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIAMOND_SWORD), 1, false);
        helper.setBlock(POS, Blocks.HOPPER);
        helper.setBlock(POS.below(), Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(POS.below(), ChestBlockEntity.class);
        helper.succeedWhen(() -> {
            helper.assertValueEqual(chest.countItem(Items.COBBLESTONE), 3, "cobblestone in the chest");
            helper.assertValueEqual(chest.countItem(Items.OAK_LOG), 2, "oak logs in the chest");
            helper.assertValueEqual(chest.countItem(Items.ENDER_PEARL), 1, "ender pearls in the chest");
            helper.assertValueEqual(chest.countItem(Items.DIAMOND_SWORD), 1, "swords in the chest");
            helper.assertValueEqual(handler.size(), 1, "battery is empty");
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerRefusesBatteriesWithStore(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ResourceHandler<ItemResource> handler = itemHandler(helper, POS);
        ItemStack filled = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        filled.set(RegistryEntries.COMPONENT_STORE_ID, 123);
        helper.assertTrue(!handler.isValid(0, ItemResource.of(filled)), "filled battery is not valid");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(filled), 1, false), 0, "filled battery refused");
        helper.assertTrue(handler.isValid(0, ItemResource.of(RegistryEntries.BLOCK_ITEM_BATTERY.get())), "empty battery is valid");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandlerCreative(GameTestHelper helper) {
        GameTestsBattery.<ItemStack, Integer>creativeStore(battery(helper, POS, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())).add(new ItemStack(Items.STONE));
        ResourceHandler<ItemResource> handler = itemHandler(helper, POS);
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.STONE), 1, false), 1, "provided type is voided");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 5, false), 0, "other type is refused");
        helper.assertValueEqual(handler.size(), 2, "indexes");
        long amount = handler.getAmountAsLong(1);
        helper.assertTrue(amount >= 64, "creative index has an amount");
        for (int i = 0; i < 3; i++) {
            helper.assertValueEqual(GameTestsBattery.extract(handler, 1, ItemResource.of(Items.STONE), 64, false), 64, "extracted from creative");
        }
        assertIndex(helper, handler, 1, ItemResource.of(Items.STONE), amount, "creative index stays full");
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
        helper.assertValueEqual(handler.getLimit(), (long) GeneralConfig.itemBatteryCapacity, "limit");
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
        ResourceHandler<ItemResource> itemHandler = itemHandler(helper, POS);
        ISlotlessItemHandler slotless = helper.getLevel().getCapability(Capabilities.SlotlessItemHandler.BLOCK, helper.absolutePos(POS), Direction.UP);
        ItemStack stone = new ItemStack(Items.STONE, 10);
        // Empty resources are invalid arguments in the transfer API
        assertRejected(helper, () -> GameTestsBattery.insert(itemHandler, 0, ItemResource.EMPTY, 10, false), "empty resource");
        helper.assertValueEqual(GameTestsBattery.insert(itemHandler, 0, ItemResource.of(stone), 0, false), 0, "zero insertion");
        helper.assertValueEqual(GameTestsBattery.insert(itemHandler, -1, ItemResource.of(stone), 10, false), 0, "negative index");
        helper.assertValueEqual(GameTestsBattery.insert(itemHandler, 1, ItemResource.of(stone), 10, false), 0, "index above the size");
        helper.assertTrue(slotless.extractItem(64, false).isEmpty(), "extraction when empty");
        slotless.insertItem(stone, false);
        helper.assertTrue(slotless.extractItem(0, false).isEmpty(), "zero extraction");

        BlockPos fluidPos = POS.east();
        battery(helper, fluidPos, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        ResourceHandler<FluidResource> fluidHandler = fluidHandler(helper, fluidPos);
        helper.assertTrue(fluidHandler.isValid(0, FluidResource.of(Fluids.WATER)), "water is valid");
        assertRejected(helper, () -> GameTestsBattery.insert(fluidHandler, FluidResource.EMPTY, 1000, false), "empty fill");
        GameTestsBattery.insert(fluidHandler, FluidResource.of(Fluids.WATER), 1000, false);
        assertRejected(helper, () -> GameTestsBattery.extract(fluidHandler, FluidResource.EMPTY, 1000, false), "empty drain");
        helper.assertValueEqual(GameTestsBattery.extract(fluidHandler, FluidResource.of(Fluids.WATER), 0, false), 0, "zero drain");
        helper.assertValueEqual(GameTestsBattery.extract(fluidHandler, 5, FluidResource.of(Fluids.WATER), 1000, false), 0, "drain from an index above the size");
        assertIndex(helper, fluidHandler, 0, FluidResource.of(Fluids.WATER), 1000, "water is kept");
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
        ResourceHandler<FluidResource> handler = fluidHandler(helper, POS);
        FluidResource water = FluidResource.of(Fluids.WATER);
        FluidResource lava = FluidResource.of(Fluids.LAVA);
        helper.assertValueEqual(GameTestsBattery.insert(handler, water, 1000, false), 1000, "filled water");
        helper.assertValueEqual(GameTestsBattery.insert(handler, lava, 500, true), 500, "simulated lava");
        helper.assertValueEqual(handler.size(), 2, "tanks after simulation");
        helper.assertValueEqual(GameTestsBattery.insert(handler, lava, 500, false), 500, "filled lava");
        helper.assertValueEqual(handler.size(), 3, "tanks");
        assertIndex(helper, handler, 0, water, 1000, "water tank");
        assertIndex(helper, handler, 1, lava, 500, "lava tank");
        helper.assertTrue(handler.getResource(2).isEmpty() && handler.getAmountAsLong(2) == 0, "insert tank is empty");
        long free = GeneralConfig.fluidBatteryCapacity - 1500;
        helper.assertValueEqual(handler.getCapacityAsLong(0, water), 1000 + free, "water tank capacity");
        helper.assertValueEqual(handler.getCapacityAsLong(2, water), free, "insert tank capacity");
        helper.assertValueEqual(GameTestsBattery.extract(handler, water, 400, false), 400, "drained water");
        helper.assertValueEqual(GameTestsBattery.extract(handler, 0, handler.getResource(0), 10000, false), 600, "drained the first tank");
        assertIndex(helper, handler, 0, lava, 500, "lava moved into the freed tank");
        helper.assertValueEqual(GameTestsBattery.extract(handler, lava, 500, true), 500, "simulated drain");
        helper.assertValueEqual(GameTestsBattery.extract(handler, lava, 500, false), 500, "drained lava");
        helper.assertValueEqual(handler.size(), 1, "tanks after draining");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidHandlerCapacity(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        ResourceHandler<FluidResource> handler = fluidHandler(helper, POS);
        int capacity = GeneralConfig.fluidBatteryCapacity;
        helper.assertValueEqual(GameTestsBattery.insert(handler, FluidResource.of(Fluids.WATER), capacity + 1000, false), capacity, "filled up to capacity");
        helper.assertValueEqual(GameTestsBattery.insert(handler, FluidResource.of(Fluids.LAVA), 1, false), 0, "full");
        helper.assertValueEqual(handler.getCapacityAsLong(0, FluidResource.of(Fluids.WATER)), (long) capacity, "tank capacity");
        helper.succeed();
    }

    // Pipes move fluids between handlers in a transaction, which they only commit if both sides agree
    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidTransferLikePipes(GameTestHelper helper) {
        battery(helper, POS, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        ResourceHandler<FluidResource> battery = fluidHandler(helper, POS);
        FluidStacksResourceHandler waterTank = new FluidStacksResourceHandler(1, 5000);
        GameTestsBattery.insert(waterTank, FluidResource.of(Fluids.WATER), 5000, false);

        assertMoved(helper, ResourceHandlerUtil.moveFirst(waterTank, battery, resource -> true, 3000, null), Fluids.WATER, 3000, "water into the battery");
        helper.assertValueEqual(waterTank.getAmountAsLong(0), 2000L, "water left in the tank");

        FluidStacksResourceHandler lavaTank = new FluidStacksResourceHandler(1, 1000);
        GameTestsBattery.insert(lavaTank, FluidResource.of(Fluids.LAVA), 500, false);
        helper.assertTrue(ResourceHandlerUtil.moveFirst(battery, lavaTank, resource -> true, 1000, null) == null, "no water into a lava tank");
        assertMoved(helper, ResourceHandlerUtil.moveFirst(lavaTank, battery, resource -> true, 500, null), Fluids.LAVA, 500, "lava into the battery");

        assertMoved(helper, ResourceHandlerUtil.moveFirst(battery, new FluidStacksResourceHandler(1, 1000), resource -> true, 1000, null), Fluids.WATER, 1000, "water out of the battery");
        FluidStacksResourceHandler lavaOnly = new FluidStacksResourceHandler(1, 1000) {
            @Override
            public boolean isValid(int index, FluidResource resource) {
                return resource.is(Fluids.LAVA);
            }
        };
        assertMoved(helper, ResourceHandlerUtil.moveFirst(battery, lavaOnly, resource -> resource.is(Fluids.LAVA), 1000, null), Fluids.LAVA, 500, "lava out of the battery");

        int free = GeneralConfig.fluidBatteryCapacity - 2000;
        FluidStacksResourceHandler largeTank = new FluidStacksResourceHandler(1, GeneralConfig.fluidBatteryCapacity);
        GameTestsBattery.insert(largeTank, FluidResource.of(Fluids.WATER), GeneralConfig.fluidBatteryCapacity, false);
        assertMoved(helper, ResourceHandlerUtil.moveFirst(largeTank, battery, resource -> true, GeneralConfig.fluidBatteryCapacity, null), Fluids.WATER, free, "filled up to capacity");
        helper.assertValueEqual(largeTank.getAmountAsLong(0), (long) GeneralConfig.fluidBatteryCapacity - free, "rest left in the tank");
        helper.assertTrue(ResourceHandlerUtil.moveFirst(largeTank, battery, resource -> true, 1000, null) == null, "nothing into a full battery");
        helper.succeed();
    }

    private static void assertMoved(GameTestHelper helper, ResourceStack<FluidResource> actual, Fluid fluid, int amount, String message) {
        helper.assertTrue(actual != null && actual.resource().is(fluid) && actual.amount() == amount, message + ": expected " + amount + " " + fluid + ", got " + actual);
    }


}
