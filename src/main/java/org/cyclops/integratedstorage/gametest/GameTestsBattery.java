package org.cyclops.integratedstorage.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreMeta;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.CreativeIngredientStore;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.List;
import java.util.UUID;

/**
 * Tests the lifecycle of batteries and their stores.
 * @author rubensworks
 */
public class GameTestsBattery {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    private static final BlockPos POS_A = new BlockPos(2, 1, 2);
    private static final BlockPos POS_B = new BlockPos(6, 1, 6);

    static StoreManager manager() {
        return StoreManager.getInstance();
    }

    /**
     * Copy block entity data to an item, like pick block with data in creative mode.
     */
    static void saveToItem(BlockEntity blockEntity, ItemStack itemStack) {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(blockEntity.problemPath(), org.slf4j.LoggerFactory.getLogger(GameTestsBattery.class))) {
            TagValueOutput output = TagValueOutput.createWithContext(reporter, blockEntity.getLevel().registryAccess());
            blockEntity.saveCustomOnly(output);
            blockEntity.removeComponentsFromTag(output);
            BlockItem.setBlockEntityData(itemStack, blockEntity.getType(), output);
            itemStack.applyComponents(blockEntity.collectComponents());
        }
    }

    static <R extends Resource> int insert(ResourceHandler<R> handler, int index, R resource, int amount, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            int inserted = handler.insert(index, resource, amount, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return inserted;
        }
    }

    static <R extends Resource> int insert(ResourceHandler<R> handler, R resource, int amount, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            int inserted = handler.insert(resource, amount, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return inserted;
        }
    }

    static <R extends Resource> int extract(ResourceHandler<R> handler, int index, R resource, int amount, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            int extracted = handler.extract(index, resource, amount, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return extracted;
        }
    }

    static <R extends Resource> int extract(ResourceHandler<R> handler, R resource, int amount, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            int extracted = handler.extract(resource, amount, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return extracted;
        }
    }

    static <T> T insert(IIngredientStore<T, ?> store, T instance, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T remaining = store.insert(instance, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return remaining;
        }
    }

    static <T, M> T extract(IIngredientStore<T, M> store, T prototype, M matchCondition, long maxQuantity, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T extracted = store.extract(prototype, matchCondition, maxQuantity, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return extracted;
        }
    }

    static <T> T extract(IIngredientStore<T, ?> store, long maxQuantity, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T extracted = store.extract(maxQuantity, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return extracted;
        }
    }

    static FakePlayer player(GameTestHelper helper, GameType gameType) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "integratedstorage_test"));
        player.setGameMode(gameType);
        return player;
    }

    static BlockEntityIngredientBattery place(GameTestHelper helper, BlockPos pos, ItemStack itemStack) {
        placeItem(helper, pos, itemStack);
        return battery(helper, pos);
    }

    static void placeItem(GameTestHelper helper, BlockPos pos, ItemStack itemStack) {
        BlockPos absolutePos = helper.absolutePos(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.UP, absolutePos, false);
        FakePlayer player = player(helper, GameType.SURVIVAL);
        ((BlockItem) itemStack.getItem()).place(new BlockPlaceContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, itemStack.copy(), hit));
    }

    private static BlockEntityIngredientBattery battery(GameTestHelper helper, BlockPos pos) {
        if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof BlockEntityIngredientBattery battery) {
            return battery;
        }
        throw new GameTestAssertException(Component.literal("Expected a battery at " + pos), (int) helper.getTick());
    }

    @SuppressWarnings("unchecked")
    static IIngredientStore<ItemStack, Integer> itemStore(BlockEntityIngredientBattery battery) {
        return (IIngredientStore<ItemStack, Integer>) battery.getStore();
    }

    @SuppressWarnings("unchecked")
    static <T, M> CreativeIngredientStore<T, M> creativeStore(BlockEntityIngredientBattery battery) {
        return (CreativeIngredientStore<T, M>) battery.getStore();
    }

    static void breakBlock(GameTestHelper helper, BlockPos pos, GameType gameType) {
        player(helper, gameType).gameMode.destroyBlock(helper.absolutePos(pos));
    }

    static List<ItemStack> drops(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(pos)).inflate(2)).stream()
                .map(ItemEntity::getItem)
                .toList();
    }

    static ItemStack singleDrop(GameTestHelper helper, BlockPos pos) {
        List<ItemStack> drops = drops(helper, pos);
        helper.assertValueEqual(drops.size(), 1, "dropped items");
        return drops.get(0);
    }

    static StoreOwner owner(GameTestHelper helper, BlockPos pos) {
        return new StoreOwner.Block(helper.getLevel().dimension(), helper.absolutePos(pos));
    }

    private static int countStone(IIngredientStore<ItemStack, Integer> store) {
        return (int) store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryTypesByComponent(GameTestHelper helper) {
        helper.assertTrue(BatteryTypes.REGISTRY.getBatteryType(IngredientComponent.ITEMSTACK) == BatteryTypes.ITEM, "item type");
        helper.assertTrue(BatteryTypes.REGISTRY.getBatteryType(IngredientComponent.FLUIDSTACK) == BatteryTypes.FLUID, "fluid type");
        helper.assertTrue(BatteryTypes.REGISTRY.getBatteryType(IngredientComponent.ENERGY) == null, "no energy type");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFormatQuantity(GameTestHelper helper) {
        helper.assertValueEqual(BatteryTypes.ITEM.formatQuantity(1234567).getString(), "1,234,567", "items");
        helper.assertValueEqual(BatteryTypes.FLUID.formatQuantity(1234567).getString(), Component.translatable("general.integratedstorage.fluid_amount", "1,234,567").getString(), "fluids");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlaceCreatesStore(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        helper.assertTrue(battery.getStore() != null, "store resolved");
        int id = battery.getStoreId();
        helper.assertValueEqual(manager().getMeta(id), new StoreMeta(IngredientComponent.ITEMSTACK.getName(), GeneralConfig.itemBatteryCapacity, owner(helper, POS_A)), "meta");
        helper.assertValueEqual(battery.getCapacity(), (long) GeneralConfig.itemBatteryCapacity, "capacity");
        helper.assertTrue(battery.holdsStore(id), "holds store");
        helper.runAfterDelay(2, () -> {
            helper.assertValueEqual(battery.getStoreId(), id, "id after load");
            helper.assertValueEqual(manager().getReferences(id), 1, "references after load");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSetBlockCreatesStoreOnLoad(GameTestHelper helper) {
        helper.setBlock(POS_A, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        helper.runAfterDelay(2, () -> {
            BlockEntityIngredientBattery battery = battery(helper, POS_A);
            int id = battery.getStoreId();
            helper.assertTrue(id != StoreManager.NO_STORE, "store created on load");
            helper.assertValueEqual(manager().getMeta(id).component(), IngredientComponent.FLUIDSTACK.getName(), "component");
            helper.assertValueEqual(manager().getReferences(id), 1, "references");
            helper.succeed();
        });
    }

    static ContentSummary stoneSummary(long used, long quantity) {
        return new ContentSummary(used, 1, new ContentSummary.Top<>(BatteryTypes.ITEM,
                List.of(new ContentSummary.Entry<>(new ItemStack(Items.STONE), quantity))));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBreakAndPlaceRetainsContents(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        insert(itemStore(battery), new ItemStack(Items.STONE, 10), false);
        int id = battery.getStoreId();

        breakBlock(helper, POS_A, GameType.SURVIVAL);
        helper.assertBlockNotPresent(RegistryEntries.BLOCK_ITEM_BATTERY.get(), POS_A);
        ItemStack drop = singleDrop(helper, POS_A);
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_STORE_ID), id, "store id");
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_CAPACITY), (long) GeneralConfig.itemBatteryCapacity, "capacity");
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), stoneSummary(10, 10), "content summary");
        helper.assertValueEqual(manager().getMeta(id).owner(), StoreOwner.ITEM, "owned by item");
        helper.assertValueEqual(manager().getReferences(id), 0, "no references");

        BlockEntityIngredientBattery placed = place(helper, POS_B, drop);
        helper.assertValueEqual(countStone(itemStore(placed)), 10, "contents retained");
        helper.assertValueEqual(placed.getStoreId(), id, "same store");
        helper.assertValueEqual(manager().getMeta(id).owner(), owner(helper, POS_B), "owned by block B");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testDestroyDropsBeforeRemoval(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        insert(itemStore(battery), new ItemStack(Items.STONE, 3), false);
        int id = battery.getStoreId();

        // Like explosions, this creates drops before the block entity is removed
        helper.getLevel().destroyBlock(helper.absolutePos(POS_A), true);
        helper.assertValueEqual(singleDrop(helper, POS_A).get(RegistryEntries.COMPONENT_STORE_ID), id, "store id");
        helper.assertValueEqual(manager().getMeta(id).owner(), StoreOwner.ITEM, "owned by item");
        helper.assertValueEqual(manager().getReferences(id), 0, "no references");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBreakEmptyDeletesStore(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        battery.getStore();
        int id = battery.getStoreId();

        breakBlock(helper, POS_A, GameType.SURVIVAL);
        ItemStack drop = singleDrop(helper, POS_A);
        helper.assertFalse(drop.has(RegistryEntries.COMPONENT_STORE_ID), "no store id");
        helper.assertFalse(drop.has(RegistryEntries.COMPONENT_CONTENT_SUMMARY), "no content summary");
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_CAPACITY), (long) GeneralConfig.itemBatteryCapacity, "capacity");
        helper.assertTrue(manager().getMeta(id) == null, "store unregistered");
        helper.assertTrue(manager().get(id) == null, "store deleted");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlaceCopiedItemCopiesStore(GameTestHelper helper) {
        BlockEntityIngredientBattery batteryA = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        insert(itemStore(batteryA), new ItemStack(Items.STONE, 7), false);
        int id = batteryA.getStoreId();

        // Like an item that was copied in creative mode
        ItemStack copy = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        copy.applyComponents(batteryA.collectComponents());
        BlockEntityIngredientBattery batteryB = place(helper, POS_B, copy);
        IIngredientStore<ItemStack, Integer> storeB = itemStore(batteryB);

        helper.assertTrue(batteryB.getStoreId() != id, "copied to a new store");
        helper.assertValueEqual(countStone(storeB), 7, "copied contents");
        helper.assertValueEqual(manager().getMeta(id).owner(), owner(helper, POS_A), "original owned by block A");
        helper.assertValueEqual(manager().getMeta(batteryB.getStoreId()).owner(), owner(helper, POS_B), "copy owned by block B");
        insert(storeB, new ItemStack(Items.STONE, 1), false);
        helper.assertValueEqual(countStone(itemStore(batteryA)), 7, "original is separate");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlaceMissingStoreCreatesStore(GameTestHelper helper) {
        int missingId = manager().create(IngredientComponent.ITEMSTACK, 10);
        manager().delete(missingId);
        ItemStack itemStack = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        itemStack.set(RegistryEntries.COMPONENT_STORE_ID, missingId);
        itemStack.set(RegistryEntries.COMPONENT_CAPACITY, 50L);

        BlockEntityIngredientBattery battery = place(helper, POS_A, itemStack);
        helper.assertTrue(battery.getStore() != null, "store resolved");
        helper.assertTrue(battery.getStoreId() != missingId, "new store");
        helper.assertValueEqual(battery.getStore().getCapacity(), 50L, "capacity from item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlaceStoreOfOtherComponentCreatesStore(GameTestHelper helper) {
        int fluidId = manager().create(IngredientComponent.FLUIDSTACK, 1000);
        ItemStack itemStack = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        itemStack.set(RegistryEntries.COMPONENT_STORE_ID, fluidId);

        BlockEntityIngredientBattery battery = place(helper, POS_A, itemStack);
        helper.assertTrue(battery.getStore() != null, "store resolved");
        helper.assertTrue(battery.getStoreId() != fluidId, "new store");
        helper.assertValueEqual(battery.getStore().getComponent(), IngredientComponent.ITEMSTACK, "component");
        helper.assertValueEqual(manager().getMeta(fluidId).owner(), StoreOwner.NONE, "fluid store not claimed");
        manager().delete(fluidId);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeBreakDropsNonEmpty(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        insert(itemStore(battery), new ItemStack(Items.STONE, 2), false);
        int id = battery.getStoreId();
        BlockEntityIngredientBattery emptyBattery = place(helper, POS_B, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        emptyBattery.getStore();
        int emptyId = emptyBattery.getStoreId();

        breakBlock(helper, POS_A, GameType.CREATIVE);
        helper.assertValueEqual(singleDrop(helper, POS_A).get(RegistryEntries.COMPONENT_STORE_ID), id, "store id");
        helper.assertValueEqual(manager().getMeta(id).owner(), StoreOwner.ITEM, "owned by item");

        breakBlock(helper, POS_B, GameType.CREATIVE);
        helper.assertValueEqual(drops(helper, POS_B).size(), 0, "no drop for empty battery");
        helper.assertTrue(manager().getMeta(emptyId) == null, "empty store deleted");
        helper.succeed();
    }

    static void wrench(GameTestHelper helper, BlockPos pos, GameType gameType) {
        FakePlayer player = player(helper, gameType);
        ItemStack wrench = new ItemStack(org.cyclops.integrateddynamics.RegistryEntries.ITEM_WRENCH.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        player.setShiftKeyDown(true);
        BlockPos absolutePos = helper.absolutePos(pos);
        player.gameMode.useItemOn(player, helper.getLevel(), wrench, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.UP, absolutePos, false));
    }

    void assertWrenchRetainsContents(GameTestHelper helper, GameType gameType) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        insert(itemStore(battery), new ItemStack(Items.STONE, 10), false);
        int id = battery.getStoreId();

        wrench(helper, POS_A, gameType);
        helper.assertBlockNotPresent(RegistryEntries.BLOCK_ITEM_BATTERY.get(), POS_A);
        ItemStack drop = singleDrop(helper, POS_A);
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_STORE_ID), id, "store id");
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), stoneSummary(10, 10), "content summary");
        helper.assertValueEqual(manager().getMeta(id).owner(), StoreOwner.ITEM, "owned by item");

        BlockEntityIngredientBattery placed = place(helper, POS_B, drop);
        helper.assertValueEqual(countStone(itemStore(placed)), 10, "contents retained");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testWrenchRetainsContents(GameTestHelper helper) {
        assertWrenchRetainsContents(helper, GameType.SURVIVAL);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testWrenchRetainsContentsCreative(GameTestHelper helper) {
        // Wrenching skips the creative drop of playerWillDestroy, so the battery must still drop exactly once
        assertWrenchRetainsContents(helper, GameType.CREATIVE);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get()));
        CreativeIngredientStore<ItemStack, Integer> store = creativeStore(battery);
        helper.assertTrue(store.add(new ItemStack(Items.STONE)), "added");
        helper.assertTrue(insert(store, new ItemStack(Items.STONE, 5), false).isEmpty(), "insert of a provided type voids");
        helper.assertValueEqual(insert(store, new ItemStack(Items.DIRT, 5), false).getCount(), 5, "insert of another type is refused");
        ItemStack extracted = extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM, 1000, false);
        helper.assertValueEqual(extracted.getCount(), 1000, "infinite extraction");
        helper.assertValueEqual(countStone(store), Integer.MAX_VALUE, "infinite quantity");
        int id = battery.getStoreId();

        breakBlock(helper, POS_A, GameType.SURVIVAL);
        ItemStack drop = singleDrop(helper, POS_A);
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_STORE_ID), id, "store id");
        helper.assertFalse(drop.has(RegistryEntries.COMPONENT_CAPACITY), "no capacity");
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), stoneSummary(Long.MAX_VALUE, Integer.MAX_VALUE), "content summary");

        BlockEntityIngredientBattery placed = place(helper, POS_B, drop);
        helper.assertValueEqual(countStone(itemStore(placed)), Integer.MAX_VALUE, "prototypes retained");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get()));
        helper.assertValueEqual(battery.getStore().getCapacity(), (long) GeneralConfig.fluidBatteryCapacity, "capacity");
        @SuppressWarnings("unchecked")
        IIngredientStore<FluidStack, Integer> store = (IIngredientStore<FluidStack, Integer>) battery.getStore();
        insert(store, new FluidStack(Fluids.WATER, 1500), false);

        breakBlock(helper, POS_A, GameType.SURVIVAL);
        ItemStack drop = singleDrop(helper, POS_A);
        helper.assertValueEqual(drop.getItem(), RegistryEntries.BLOCK_FLUID_BATTERY.get().asItem(), "item");
        BlockEntityIngredientBattery placed = place(helper, POS_B, drop);
        helper.assertValueEqual(placed.getStore().getUsed(), 1500L, "contents retained");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testChunkUnloadKeepsClaim(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS_A, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        battery.getStore();
        int id = battery.getStoreId();

        // Simulate what happens to block entities when their chunk is unloaded
        battery.onChunkUnloaded();
        battery.setRemoved();
        helper.assertValueEqual(manager().getMeta(id).owner(), owner(helper, POS_A), "still owned by block A");
        helper.assertValueEqual(manager().getReferences(id), 0, "no references");
        helper.assertTrue(manager().get(id) != null, "empty store kept");
        helper.getLevel().removeBlockEntity(helper.absolutePos(POS_A));
        helper.setBlock(POS_A, Blocks.AIR);
        manager().delete(id);
        helper.succeed();
    }

}
