package org.cyclops.integratedstorage.gametest;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.util.Unit;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.core.blockentity.BatteryAbsorbResult;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;

import java.util.Arrays;
import java.util.List;

import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.battery;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.cable;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.ingredientNetwork;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.store;

/**
 * Tests for locking batteries to their types, and for voiding what does not fit.
 * @author rubensworks
 */
public class GameTestsBatteryLockVoid {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos BATTERY = CABLE.east();
    private static final BlockPos BATTERY_OTHER = CABLE.west();

    private static BlockEntityIngredientBattery itemBattery(GameTestHelper helper, BlockPos pos) {
        return battery(helper, pos, RegistryEntries.BLOCK_ITEM_BATTERY.get());
    }

    @SuppressWarnings("unchecked")
    private static IngredientComponentStorageBattery<ItemStack, Integer> storage(BlockEntityIngredientBattery battery) {
        return (IngredientComponentStorageBattery<ItemStack, Integer>) battery.getIngredientStorage();
    }

    private static long count(BlockEntityIngredientBattery battery, Item item) {
        IIngredientStore<ItemStack, Integer> store = store(battery);
        return store.getQuantity(new ItemStack(item), ItemMatch.ITEM);
    }

    private static int insertedCount(ItemStack inserted, ItemStack remaining) {
        return inserted.getCount() - remaining.getCount();
    }

    private static ItemStack named(Item item, String name) {
        ItemStack itemStack = new ItemStack(item);
        itemStack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return itemStack;
    }

    private static LockedTypes<ItemStack> lockedTo(Item... items) {
        return new LockedTypes<>(BatteryTypes.ITEM, Arrays.stream(items).map(ItemStack::new).toList());
    }

    private static void fill(BlockEntityIngredientBattery battery, Item item) {
        GameTestsBattery.insert(store(battery), new ItemStack(item, Integer.MAX_VALUE), false);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockRefusesNewTypes(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        battery.setLocked(true);
        helper.assertTrue(battery.isLocked(), "locked");
        IngredientComponentStorageBattery<ItemStack, Integer> storage = storage(battery);
        helper.assertValueEqual(storage.insert(new ItemStack(Items.DIRT, 5), false).getCount(), 5, "dirt is refused");
        helper.assertValueEqual(storage.insert(new ItemStack(Items.DIRT, 5), true).getCount(), 5, "dirt is refused when simulating");
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 5), false).isEmpty(), "stone is accepted");
        helper.assertValueEqual(count(battery, Items.STONE), 15L, "stone in the battery");
        helper.assertValueEqual(count(battery, Items.DIRT), 0L, "dirt in the battery");

        ResourceHandler<ItemResource> itemHandler = battery.getItemHandler();
        helper.assertFalse(itemHandler.isValid(0, ItemResource.of(Items.DIRT)), "dirt is not valid for the item handler");
        helper.assertTrue(itemHandler.isValid(0, ItemResource.of(Items.STONE)), "stone is valid for the item handler");
        helper.assertValueEqual(GameTestsBattery.insert(itemHandler, 0, ItemResource.of(Items.DIRT), 3, false), 0, "dirt is refused by the item handler");
        helper.assertValueEqual(battery.getSlotlessItemHandler().insertItem(new ItemStack(Items.DIRT, 3), false).getCount(), 3, "dirt is refused by the slotless item handler");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockKeepsTypesThatWereTakenOut(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.DIRT, 2), false);
        battery.setLocked(true);
        GameTestsBattery.extract(store(battery), new ItemStack(Items.STONE), ItemMatch.ITEM, 10, false);
        helper.assertValueEqual(count(battery, Items.STONE), 0L, "stone was taken out");

        IngredientComponentStorageBattery<ItemStack, Integer> storage = storage(battery);
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 4), false).isEmpty(), "stone is still accepted");
        helper.assertValueEqual(storage.insert(new ItemStack(Items.GLASS, 1), false).getCount(), 1, "glass is refused");

        battery.setLocked(false);
        helper.assertFalse(battery.isLocked(), "unlocked");
        helper.assertTrue(storage.insert(new ItemStack(Items.GLASS, 1), false).isEmpty(), "glass is accepted after unlocking");

        // Locking again takes a new snapshot
        battery.setLocked(true);
        helper.assertValueEqual(battery.getLockedTypes().size(), 3, "locked types after locking again");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockEmptyBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        battery.setLocked(true);
        helper.assertTrue(battery.isLocked(), "locked");
        helper.assertValueEqual(battery.getLockedTypes().size(), 0, "locked types");
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.STONE, 3), false).getCount(), 3, "stone is refused");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockMatchesExactly(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), named(Items.STONE, "A"), false);
        battery.setLocked(true);
        IngredientComponentStorageBattery<ItemStack, Integer> storage = storage(battery);
        helper.assertValueEqual(storage.insert(new ItemStack(Items.STONE, 2), false).getCount(), 2, "unnamed stone is refused");
        helper.assertValueEqual(storage.insert(named(Items.STONE, "B"), false).getCount(), 1, "stone with another name is refused");
        helper.assertTrue(storage.insert(named(Items.STONE, "A").copyWithCount(5), false).isEmpty(), "stone with the same name is accepted");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVoidOverflowOfHeldTypes(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        fill(battery, Items.STONE);
        helper.assertValueEqual(count(battery, Items.STONE), (long) GeneralConfig.itemBatteryCapacity, "battery is full");
        IngredientComponentStorageBattery<ItemStack, Integer> storage = storage(battery);
        helper.assertValueEqual(storage.insert(new ItemStack(Items.STONE, 64), false).getCount(), 64, "stone does not fit without voiding");

        battery.setVoidOverflow(true);
        helper.assertTrue(battery.isVoidOverflow(), "voids overflow");
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 64), true).isEmpty(), "stone is accepted when simulating");
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 64), false).isEmpty(), "stone is accepted");
        helper.assertValueEqual(GameTestsBattery.insert(battery.getItemHandler(), 0, ItemResource.of(Items.STONE), 10, false), 10, "stone is accepted by the item handler");
        helper.assertValueEqual(count(battery, Items.STONE), (long) GeneralConfig.itemBatteryCapacity, "stone in the battery");
        helper.assertValueEqual(storage.insert(new ItemStack(Items.DIRT, 64), false).getCount(), 64, "dirt does not fit and is not destroyed");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVoidOverflowKeepsOverflowOfNewTypes(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, GeneralConfig.itemBatteryCapacity - 6), false);
        battery.setVoidOverflow(true);
        IngredientComponentStorageBattery<ItemStack, Integer> storage = storage(battery);
        helper.assertValueEqual(storage.insert(new ItemStack(Items.DIRT, 10), false).getCount(), 4, "the dirt that does not fit is returned");
        helper.assertValueEqual(count(battery, Items.DIRT), 6L, "dirt in the battery");
        // Now that the battery holds dirt, its overflow is destroyed
        helper.assertTrue(storage.insert(new ItemStack(Items.DIRT, 10), false).isEmpty(), "dirt is accepted");
        helper.assertValueEqual(count(battery, Items.DIRT), 6L, "dirt in the battery after voiding");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVoidOverflowOfLockedTypes(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 1), false);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.DIRT, 1), false);
        battery.setLocked(true);
        battery.setVoidOverflow(true);
        GameTestsBattery.extract(store(battery), new ItemStack(Items.STONE), ItemMatch.ITEM, 1, false);
        fill(battery, Items.DIRT);
        IngredientComponentStorageBattery<ItemStack, Integer> storage = storage(battery);
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 5), false).isEmpty(), "stone of the locked types is destroyed");
        helper.assertValueEqual(count(battery, Items.STONE), 0L, "stone in the battery");
        helper.assertValueEqual(storage.insert(new ItemStack(Items.GLASS, 5), false).getCount(), 5, "glass is refused");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVoidOverflowCapacity(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        fill(battery, Items.STONE);
        ResourceHandler<ItemResource> itemHandler = battery.getItemHandler();
        long capacity = GeneralConfig.itemBatteryCapacity;
        helper.assertTrue(ResourceHandlerUtil.isFull(itemHandler), "full without voiding");
        helper.assertValueEqual(itemHandler.getCapacityAsLong(1, ItemResource.of(Items.STONE)), capacity, "stone capacity without voiding");

        battery.setVoidOverflow(true);
        helper.assertFalse(ResourceHandlerUtil.isFull(itemHandler), "not full when voiding");
        helper.assertValueEqual(itemHandler.getCapacityAsLong(0, ItemResource.of(Items.STONE)), Long.MAX_VALUE, "stone capacity of the empty index");
        helper.assertValueEqual(itemHandler.getCapacityAsLong(1, ItemResource.of(Items.STONE)), Long.MAX_VALUE, "stone capacity of the stone index");
        helper.assertValueEqual(itemHandler.getCapacityAsLong(0, ItemResource.of(Items.DIRT)), 0L, "dirt capacity of the empty index");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = 100)
    public void testVoidOverflowHopperIntoFullBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        fill(battery, Items.STONE);
        battery.setVoidOverflow(true);
        helper.setBlock(BATTERY.above(), Blocks.HOPPER);
        HopperBlockEntity hopper = helper.getBlockEntity(BATTERY.above(), HopperBlockEntity.class);
        hopper.setItem(0, new ItemStack(Items.STONE, 3));
        hopper.setItem(1, new ItemStack(Items.DIRT, 1));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(hopper.countItem(Items.STONE), 0, "stone is voided");
            helper.assertValueEqual(hopper.countItem(Items.DIRT), 1, "dirt stays in the hopper");
            helper.assertValueEqual(count(battery, Items.STONE), (long) GeneralConfig.itemBatteryCapacity, "stone in the battery");
            helper.assertValueEqual(count(battery, Items.DIRT), 0L, "dirt in the battery");
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVoidOverflowCapacityLocked(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 1), false);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.DIRT, 1), false);
        battery.setLocked(true);
        battery.setVoidOverflow(true);
        GameTestsBattery.extract(store(battery), new ItemStack(Items.STONE), ItemMatch.ITEM, 1, false);
        fill(battery, Items.DIRT);
        ResourceHandler<ItemResource> itemHandler = battery.getItemHandler();
        helper.assertFalse(ResourceHandlerUtil.isFull(itemHandler), "not full when voiding");
        helper.assertValueEqual(itemHandler.getCapacityAsLong(0, ItemResource.of(Items.STONE)), Long.MAX_VALUE, "capacity of a locked type that was taken out");
        helper.assertValueEqual(itemHandler.getCapacityAsLong(0, ItemResource.of(named(Items.STONE, "A"))), 0L, "capacity of a locked type with other data");
        helper.assertValueEqual(itemHandler.getCapacityAsLong(0, ItemResource.of(Items.GLASS)), 0L, "capacity of a type that is not locked");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = 100)
    public void testVoidOverflowHopperIntoFullLockedBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 1), false);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.DIRT, 1), false);
        battery.setLocked(true);
        battery.setVoidOverflow(true);
        GameTestsBattery.extract(store(battery), new ItemStack(Items.STONE), ItemMatch.ITEM, 1, false);
        fill(battery, Items.DIRT);
        helper.setBlock(BATTERY.above(), Blocks.HOPPER);
        HopperBlockEntity hopper = helper.getBlockEntity(BATTERY.above(), HopperBlockEntity.class);
        hopper.setItem(0, new ItemStack(Items.GLASS, 1));
        hopper.setItem(1, new ItemStack(Items.STONE, 2));
        hopper.setItem(2, new ItemStack(Items.DIRT, 2));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(hopper.countItem(Items.STONE), 0, "locked stone is voided");
            helper.assertValueEqual(hopper.countItem(Items.DIRT), 0, "held dirt is voided");
            helper.assertValueEqual(hopper.countItem(Items.GLASS), 1, "glass stays in the hopper");
            helper.assertValueEqual(count(battery, Items.STONE), 0L, "stone in the battery");
            helper.assertValueEqual(count(battery, Items.DIRT), (long) GeneralConfig.itemBatteryCapacity, "dirt in the battery");
            helper.assertValueEqual(count(battery, Items.GLASS), 0L, "glass in the battery");
        });
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = 100)
    public void testVoidOverflowHopperIntoLockedEmptyBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        battery.setLocked(true);
        battery.setVoidOverflow(true);
        helper.setBlock(BATTERY.above(), Blocks.HOPPER);
        HopperBlockEntity hopper = helper.getBlockEntity(BATTERY.above(), HopperBlockEntity.class);
        hopper.setItem(0, new ItemStack(Items.STONE, 2));
        helper.runAfterDelay(40, () -> {
            helper.assertValueEqual(hopper.countItem(Items.STONE), 2, "stone stays in the hopper");
            helper.assertValueEqual(battery.getStore().getTypeCount(), 0, "battery is empty");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidBatteryLockAndVoid(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        IIngredientStore<FluidStack, Integer> store = store(battery);
        GameTestsBattery.insert(store, new FluidStack(Fluids.WATER, 1000), false);
        battery.setLocked(true);
        battery.setVoidOverflow(true);
        ResourceHandler<FluidResource> fluidHandler = battery.getFluidHandler();
        helper.assertFalse(fluidHandler.isValid(0, FluidResource.of(Fluids.LAVA)), "lava is not valid");
        helper.assertValueEqual(GameTestsBattery.insert(fluidHandler, FluidResource.of(Fluids.LAVA), 1000, false), 0, "lava is refused");
        helper.assertValueEqual(GameTestsBattery.insert(fluidHandler, FluidResource.of(Fluids.WATER), GeneralConfig.fluidBatteryCapacity, false),
                GeneralConfig.fluidBatteryCapacity, "all water is accepted");
        helper.assertFalse(ResourceHandlerUtil.isFull(fluidHandler), "not full when voiding");
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID), (long) GeneralConfig.fluidBatteryCapacity, "water in the battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNetworkSkipsLockedBattery(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery locked = itemBattery(helper, BATTERY);
        BlockEntityIngredientBattery other = itemBattery(helper, BATTERY_OTHER);
        GameTestsBattery.insert(store(locked), new ItemStack(Items.STONE, 1), false);
        locked.setLocked(true);
        locked.setPriorityAndChannel(5, IPositionedAddonsNetwork.DEFAULT_CHANNEL);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(GameTestsBatteryNetwork.hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY_OTHER)
                        && GameTestsBatteryNetwork.hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY), "both batteries in the network"))
                .thenExecute(() -> {
                    var channel = ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    helper.assertTrue(channel.insert(new ItemStack(Items.DIRT, 10), false).isEmpty(), "dirt is inserted into the network");
                    helper.assertTrue(channel.insert(new ItemStack(Items.STONE, 10), false).isEmpty(), "stone is inserted into the network");
                    helper.assertValueEqual(count(locked, Items.DIRT), 0L, "dirt in the locked battery");
                    helper.assertValueEqual(count(other, Items.DIRT), 10L, "dirt in the other battery");
                    helper.assertValueEqual(count(locked, Items.STONE), 11L, "stone in the locked battery");
                    helper.assertValueEqual(count(other, Items.STONE), 0L, "stone in the other battery");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNetworkVoidOverflow(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery voiding = itemBattery(helper, BATTERY);
        BlockEntityIngredientBattery other = itemBattery(helper, BATTERY_OTHER);
        fill(voiding, Items.STONE);
        voiding.setVoidOverflow(true);
        voiding.setPriorityAndChannel(5, IPositionedAddonsNetwork.DEFAULT_CHANNEL);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(GameTestsBatteryNetwork.hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY_OTHER)
                        && GameTestsBatteryNetwork.hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY), "both batteries in the network"))
                .thenExecute(() -> {
                    var channel = ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    helper.assertTrue(channel.insert(new ItemStack(Items.STONE, 64), false).isEmpty(), "stone is inserted into the network");
                    helper.assertTrue(channel.insert(new ItemStack(Items.DIRT, 64), false).isEmpty(), "dirt is inserted into the network");
                    helper.assertValueEqual(count(other, Items.STONE), 0L, "stone in the other battery");
                    helper.assertValueEqual(count(other, Items.DIRT), 64L, "dirt in the other battery");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSettingsSaveAndLoad(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        battery.setLocked(true);
        battery.setVoidOverflow(true);
        CompoundTag tag = battery.saveWithFullMetadata(helper.getLevel().registryAccess());
        helper.assertTrue(tag.contains(BlockEntityIngredientBattery.NBT_LOCKED_TYPES), "saved locked types");
        helper.assertTrue(tag.getBooleanOr(BlockEntityIngredientBattery.NBT_VOID_OVERFLOW, false), "saved void overflow");
        BlockEntity loaded = BlockEntity.loadStatic(battery.getBlockPos(), battery.getBlockState(), tag, helper.getLevel().registryAccess());
        helper.assertTrue(loaded instanceof BlockEntityIngredientBattery, "loaded a battery");
        BlockEntityIngredientBattery loadedBattery = (BlockEntityIngredientBattery) loaded;
        helper.assertValueEqual(loadedBattery.getLockedTypes(), lockedTo(Items.STONE), "loaded locked types");
        helper.assertTrue(loadedBattery.isVoidOverflow(), "loaded void overflow");

        // Clients do not need the locked types
        CompoundTag updateTag = battery.getUpdateTag(helper.getLevel().registryAccess());
        helper.assertFalse(updateTag.contains(BlockEntityIngredientBattery.NBT_LOCKED_TYPES), "no locked types in the update tag");

        CompoundTag defaultTag = itemBattery(helper, BATTERY_OTHER).saveWithFullMetadata(helper.getLevel().registryAccess());
        helper.assertFalse(defaultTag.contains(BlockEntityIngredientBattery.NBT_LOCKED_TYPES), "default locked types are not saved");
        helper.assertFalse(defaultTag.contains(BlockEntityIngredientBattery.NBT_VOID_OVERFLOW), "default void overflow is not saved");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSettingsSurviveBreaking(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, BATTERY, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        battery.setLocked(true);
        battery.setVoidOverflow(true);
        GameTestsBattery.breakBlock(helper, BATTERY, GameType.SURVIVAL);
        ItemStack drop = GameTestsBattery.singleDrop(helper, BATTERY);
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_LOCKED_TYPES), lockedTo(Items.STONE), "locked types of the item");
        helper.assertTrue(drop.has(RegistryEntries.COMPONENT_VOID_OVERFLOW), "void overflow of the item");

        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, BATTERY_OTHER, drop);
        helper.assertTrue(placed.isLocked(), "placed battery is locked");
        helper.assertTrue(placed.isVoidOverflow(), "placed battery voids overflow");
        helper.assertValueEqual(storage(placed).insert(new ItemStack(Items.DIRT, 1), false).getCount(), 1, "placed battery refuses dirt");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockSurvivesBreakingEmpty(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, BATTERY, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        battery.setLocked(true);
        GameTestsBattery.extract(store(battery), new ItemStack(Items.STONE), ItemMatch.ITEM, 10, false);
        GameTestsBattery.breakBlock(helper, BATTERY, GameType.SURVIVAL);
        ItemStack drop = GameTestsBattery.singleDrop(helper, BATTERY);
        helper.assertFalse(drop.has(RegistryEntries.COMPONENT_STORE_ID), "empty item has no store");
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_LOCKED_TYPES), lockedTo(Items.STONE), "locked types of the item");

        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, BATTERY_OTHER, drop);
        IngredientComponentStorageBattery<ItemStack, Integer> storage = storage(placed);
        helper.assertValueEqual(storage.insert(new ItemStack(Items.DIRT, 1), false).getCount(), 1, "placed battery refuses dirt");
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 1), false).isEmpty(), "placed battery accepts stone");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSettingsSurviveCopying(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        battery.setLocked(true);
        battery.setVoidOverflow(true);

        // Like a battery that is copied with pick block in creative mode
        ItemStack copy = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        GameTestsBattery.saveToItem(battery, copy);
        helper.assertValueEqual(copy.get(RegistryEntries.COMPONENT_LOCKED_TYPES), lockedTo(Items.STONE), "locked types of the item");
        helper.assertTrue(copy.has(RegistryEntries.COMPONENT_VOID_OVERFLOW), "void overflow of the item");
        TypedEntityData<?> typedData = copy.get(DataComponents.BLOCK_ENTITY_DATA);
        CompoundTag blockEntityData = typedData == null ? new CompoundTag() : typedData.copyTagWithoutId();
        helper.assertFalse(blockEntityData.contains(BlockEntityIngredientBattery.NBT_LOCKED_TYPES), "no locked types in the block entity data");
        helper.assertFalse(blockEntityData.contains(BlockEntityIngredientBattery.NBT_VOID_OVERFLOW), "no void overflow in the block entity data");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeIgnoresSettings(GameTestHelper helper) {
        ItemStack itemStack = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        itemStack.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTo(Items.STONE));
        itemStack.set(RegistryEntries.COMPONENT_VOID_OVERFLOW, Unit.INSTANCE);
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, BATTERY, itemStack);
        helper.assertFalse(battery.isLocked(), "placed creative battery is not locked");
        helper.assertFalse(battery.isVoidOverflow(), "placed creative battery does not void");

        battery.setLocked(true);
        battery.setVoidOverflow(true);
        helper.assertFalse(battery.isLocked(), "creative battery is not locked");
        helper.assertFalse(battery.isVoidOverflow(), "creative battery does not void");
        GameTestsBattery.<ItemStack, Integer>creativeStore(battery).add(new ItemStack(Items.DIRT));
        helper.assertTrue(storage(battery).insert(new ItemStack(Items.DIRT, 1), false).isEmpty(), "creative battery accepts provided dirt despite the lock");
        helper.succeed();
    }

    // Like a server player opening the container, which initializes its values
    private static ContainerIngredientBattery openContainer(GameTestHelper helper, BlockEntityIngredientBattery battery) {
        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        ContainerIngredientBattery container = new ContainerIngredientBattery(0, player.getInventory(), battery);
        container.addSlotListener(new ContainerListener() {
            @Override
            public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack itemStack) {
            }

            @Override
            public void dataChanged(AbstractContainerMenu menu, int id, int value) {
            }
        });
        return container;
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContainerToggles(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        battery.setVoidOverflow(true);
        ContainerIngredientBattery container = openContainer(helper, battery);
        helper.assertFalse(container.isLocked(), "initially unlocked");
        helper.assertTrue(container.isVoidOverflow(), "initially voids overflow");

        // Like the value packets that the gui sends when clicking the toggles
        ValueNotifierHelpers.setValue(container, container.getLockedValueId(), true);
        container.onUpdate(container.getLockedValueId(), container.getValue(container.getLockedValueId()));
        ValueNotifierHelpers.setValue(container, container.getVoidOverflowValueId(), false);
        container.onUpdate(container.getVoidOverflowValueId(), container.getValue(container.getVoidOverflowValueId()));
        helper.assertValueEqual(battery.getLockedTypes(), lockedTo(Items.STONE), "locked types");
        helper.assertFalse(battery.isVoidOverflow(), "void overflow");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineSettings(GameTestHelper helper) {
        ItemStack inputA = GameTestsBatteryCombination.batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        inputA.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTo(Items.STONE));
        inputA.set(RegistryEntries.COMPONENT_VOID_OVERFLOW, Unit.INSTANCE);
        ItemStack inputB = GameTestsBatteryCombination.batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        inputB.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTo(Items.DIRT, Items.STONE));
        inputB.set(RegistryEntries.COMPONENT_VOID_OVERFLOW, Unit.INSTANCE);
        ItemStack output = GameTestsBatteryCombination.craft(helper, inputA, inputB);
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_LOCKED_TYPES), lockedTo(Items.STONE, Items.DIRT), "locked to the types of both");
        helper.assertTrue(output.has(RegistryEntries.COMPONENT_VOID_OVERFLOW), "voids overflow");

        ItemStack unlocked = GameTestsBatteryCombination.batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ItemStack outputUnlocked = GameTestsBatteryCombination.craft(helper, inputA, unlocked);
        helper.assertFalse(outputUnlocked.has(RegistryEntries.COMPONENT_LOCKED_TYPES), "not locked if an input is not");
        helper.assertFalse(outputUnlocked.has(RegistryEntries.COMPONENT_VOID_OVERFLOW), "no void overflow if an input does not");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbExtendsLock(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBatteryAbsorb.itemBatteryBlock(helper, BATTERY, new ItemStack(Items.STONE, 20));
        battery.setLocked(true);
        ItemStack item = GameTestsBatteryCombination.itemBattery(100, new ItemStack(Items.DIRT, 3));
        item.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTo(Items.DIRT, Items.GLASS));
        helper.assertValueEqual(battery.absorb(item), BatteryAbsorbResult.ABSORBED, "absorbed");
        helper.assertValueEqual(battery.getLockedTypes(), lockedTo(Items.STONE, Items.DIRT, Items.GLASS), "locked to the absorbed types");

        GameTestsBattery.extract(store(battery), new ItemStack(Items.DIRT), ItemMatch.ITEM, 3, false);
        ItemStack dirt = new ItemStack(Items.DIRT, 5);
        helper.assertValueEqual(insertedCount(dirt, storage(battery).insert(dirt.copy(), false)), 5, "absorbed type accepted after taking it out");
        ItemStack sand = new ItemStack(Items.SAND, 5);
        helper.assertValueEqual(insertedCount(sand, storage(battery).insert(sand.copy(), false)), 0, "other types refused");

        BlockEntityIngredientBattery unlocked = GameTestsBatteryAbsorb.itemBatteryBlock(helper, BATTERY_OTHER, new ItemStack(Items.STONE, 20));
        ItemStack lockedItem = GameTestsBatteryCombination.itemBattery(100, new ItemStack(Items.DIRT, 3));
        lockedItem.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTo(Items.DIRT));
        helper.assertValueEqual(unlocked.absorb(lockedItem), BatteryAbsorbResult.ABSORBED, "absorbed into unlocked");
        helper.assertFalse(unlocked.isLocked(), "absorbing does not lock");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipLines(GameTestHelper helper) {
        ItemStack itemStack = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.assertFalse(GameTestsBatteryItem.tooltip(itemStack).stream().anyMatch(line -> line.contains("locked") || line.contains("void")), "no lines by default");
        itemStack.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTo(Items.STONE, Items.DIRT));
        itemStack.set(RegistryEntries.COMPONENT_VOID_OVERFLOW, Unit.INSTANCE);
        List<String> lines = GameTestsBatteryItem.tooltip(itemStack);
        helper.assertTrue(lines.contains("tooltip.integratedstorage.battery.locked.integratedstorage.item()"), "locked line in " + lines);
        helper.assertTrue(lines.contains("tooltip.integratedstorage.battery.void_overflow()"), "void overflow line in " + lines);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockedTypesEquality(GameTestHelper helper) {
        helper.assertValueEqual(lockedTo(Items.STONE, Items.DIRT), lockedTo(Items.DIRT, Items.STONE), "order does not matter");
        helper.assertValueEqual(lockedTo(Items.STONE, Items.STONE).size(), 1, "duplicates are removed");
        helper.assertTrue(lockedTo(Items.STONE).contains(new ItemStack(Items.STONE, 30)), "quantities are ignored");
        helper.assertFalse(lockedTo(Items.STONE).equals(lockedTo(Items.DIRT)), "other types differ");

        ItemStack itemA = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        itemA.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTo(Items.STONE, Items.DIRT));
        ItemStack itemB = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        itemB.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTo(Items.DIRT, Items.STONE));
        helper.assertTrue(ItemStack.isSameItemSameComponents(itemA, itemB), "items with the same locked types stack");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockedTypesCodecs(GameTestHelper helper) {
        LockedTypes<ItemStack> lockedTypes = new LockedTypes<>(BatteryTypes.ITEM, List.of(new ItemStack(Items.STONE), named(Items.DIRT, "A")));
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Tag tag = LockedTypes.CODEC.encodeStart(ops, lockedTypes).getOrThrow();
        helper.assertValueEqual(LockedTypes.CODEC.parse(ops, tag).getOrThrow(), lockedTypes, "decoded locked types");

        // Types that can not be read anymore are dropped, instead of the item that holds them
        CompoundTag unknown = new CompoundTag();
        unknown.putString("id", "integratedstorage:removed_item");
        unknown.putInt("count", 1);
        ((ListTag) ((CompoundTag) tag).get("prototypes")).add(unknown);
        helper.assertValueEqual(LockedTypes.CODEC.parse(ops, tag).getOrThrow(), lockedTypes, "decoded locked types with an unknown type");

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        LockedTypes.STREAM_CODEC.encode(buf, lockedTypes);
        helper.assertValueEqual(LockedTypes.STREAM_CODEC.decode(buf), lockedTypes, "streamed locked types");
        helper.succeed();
    }

}
