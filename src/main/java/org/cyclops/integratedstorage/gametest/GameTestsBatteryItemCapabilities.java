package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.cyclops.commoncapabilities.api.capability.Capabilities;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ISlotlessItemHandler;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageHandler;
import org.cyclops.integrateddynamics.core.blockentity.BatteryAbsorbResult;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.battery.StagedChanges;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nullable;
import java.nio.file.Files;
import java.util.List;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.manager;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.player;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.batteryItem;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.craft;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.itemBattery;

/**
 * Capabilities of battery items.
 * @author rubensworks
 */
public class GameTestsBatteryItemCapabilities {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    private static final BlockPos POS = new BlockPos(2, 1, 2);
    private static final BlockPos POS_TANK = new BlockPos(6, 1, 6);
    private static final ItemResource STONE = ItemResource.of(Items.STONE);
    private static final FluidResource WATER = FluidResource.of(Fluids.WATER);

    static ItemStack emptyItemBattery() {
        return new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
    }

    static ItemStack emptyFluidBattery() {
        return new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get());
    }

    static FluidStack water(int amount) {
        return new FluidStack(Fluids.WATER, amount);
    }

    static ItemStack fluidBattery(FluidStack... contents) {
        return batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get(), IngredientComponent.FLUIDSTACK, 16000, store -> {
            for (FluidStack content : contents) {
                store.insert(content, false);
            }
        });
    }

    @Nullable
    static ResourceHandler<ItemResource> itemHandler(ItemStack battery) {
        return battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Item.ITEM, ItemAccess.forStack(battery));
    }

    @Nullable
    static ResourceHandler<FluidResource> fluidHandler(ItemStack battery) {
        return battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Fluid.ITEM, ItemAccess.forStack(battery));
    }

    @Nullable
    static ISlotlessItemHandler slotlessItemHandler(ItemStack battery) {
        return battery.getCapability(Capabilities.SlotlessItemHandler.ITEM, ItemAccess.forStack(battery));
    }

    @Nullable
    static IIngredientStore<ItemStack, Integer> itemStoreOf(ItemStack battery) {
        Integer id = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        return id == null ? null : manager().get(id, IngredientComponent.ITEMSTACK);
    }

    @Nullable
    static IIngredientStore<FluidStack, Integer> fluidStoreOf(ItemStack battery) {
        Integer id = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        return id == null ? null : manager().get(id, IngredientComponent.FLUIDSTACK);
    }

    static long stone(@Nullable IIngredientStore<ItemStack, Integer> store) {
        return store == null ? 0 : store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM);
    }

    static long water(@Nullable IIngredientStore<FluidStack, Integer> store) {
        return store == null ? 0 : store.getQuantity(water(1), FluidMatch.FLUID);
    }

    static ResourceHandler<FluidResource> tank(GameTestHelper helper, int water) {
        GameTestsBattery.place(helper, POS_TANK, emptyFluidBattery());
        ResourceHandler<FluidResource> tank = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.Fluid.BLOCK, helper.absolutePos(POS_TANK), null);
        helper.assertTrue(tank != null, "tank");
        helper.assertValueEqual(GameTestsBattery.insert(tank, WATER, water, false), water, "filled the tank");
        return tank;
    }

    static long water(ResourceHandler<FluidResource> tank) {
        long amount = 0;
        for (int i = 0; i < tank.size(); i++) {
            if (tank.getResource(i).is(Fluids.WATER)) {
                amount += tank.getAmountAsLong(i);
            }
        }
        return amount;
    }

    static FakePlayer holding(GameTestHelper helper, ItemStack itemStack) {
        return holding(helper, itemStack, GameType.SURVIVAL);
    }

    static FakePlayer holding(GameTestHelper helper, ItemStack itemStack, GameType gameType) {
        FakePlayer player = player(helper, gameType);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, itemStack);
        return player;
    }

    static List<ItemStack> batteries(FakePlayer player) {
        return player.getInventory().getNonEquipmentItems().stream()
                .filter(itemStack -> itemStack.getItem() instanceof org.cyclops.integratedstorage.item.ItemBlockIngredientBattery)
                .toList();
    }

    static void assertNoCapabilities(GameTestHelper helper, ItemStack battery, String message) {
        helper.assertTrue(itemHandler(battery) == null, message + ": item handler");
        helper.assertTrue(slotlessItemHandler(battery) == null, message + ": slotless item handler");
        helper.assertTrue(fluidHandler(battery) == null, message + ": fluid handler");
        helper.assertTrue(battery.getCapability(Capabilities.IngredientComponentStorageHandler.ITEM) == null, message + ": ingredient storage");
    }

    static <T> ItemStack withStagedChanges(ItemStack battery, StagedChanges<T> changes) {
        battery.set(RegistryEntries.COMPONENT_STAGED_CHANGES, changes);
        return battery;
    }

    static ItemStack withStagedWater(ItemStack battery, long amount) {
        return withStagedChanges(battery, StagedChanges.create(BatteryTypes.FLUID).with(water(1), amount));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandler(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        helper.assertTrue(handler != null, "item handler");
        helper.assertTrue(fluidHandler(battery) == null, "no fluid handler");

        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 10, false), 10, "inserted");
        Integer storeId = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        helper.assertTrue(storeId != null, "the first insert sets a store on the item through its access");
        helper.assertValueEqual(manager().getMeta(storeId).owner(), StoreOwner.ITEM, "owner");
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), ContentSummary.of(BatteryTypes.ITEM, itemStoreOf(battery)), "summary of the new store");
        helper.assertValueEqual(handler.size(), 2, "indexes");
        helper.assertTrue(handler.getResource(1).equals(STONE) && handler.getAmountAsLong(1) == 10, "index contents");
        helper.assertValueEqual(GameTestsBattery.extract(handler, 1, STONE, 4, false), 4, "extracted");
        helper.assertValueEqual(stone(itemStoreOf(battery)), 6L, "stored");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSlotlessItemHandler(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        ISlotlessItemHandler handler = slotlessItemHandler(battery);
        helper.assertTrue(handler != null, "slotless item handler");
        helper.assertTrue(handler.insertItem(new ItemStack(Items.STONE, 10), false).isEmpty(), "inserted");
        helper.assertValueEqual(handler.extractItem(new ItemStack(Items.STONE, 3), ItemMatch.ITEM | ItemMatch.STACKSIZE, false).getCount(), 3, "extracted");
        helper.assertValueEqual(stone(itemStoreOf(battery)), 7L, "stored");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIngredientStorage(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        IIngredientComponentStorageHandler handler = battery.getCapability(Capabilities.IngredientComponentStorageHandler.ITEM);
        helper.assertTrue(handler != null, "ingredient storage handler");
        helper.assertValueEqual(List.copyOf(handler.getComponents()), List.of(IngredientComponent.ITEMSTACK), "components");
        helper.assertTrue(handler.getStorage(IngredientComponent.FLUIDSTACK) == null, "no fluid storage");
        IIngredientComponentStorage<ItemStack, Integer> storage = handler.getStorage(IngredientComponent.ITEMSTACK);
        helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 10), false).isEmpty(), "inserted");
        helper.assertValueEqual(storage.extract(new ItemStack(Items.STONE, 2), ItemMatch.ITEM | ItemMatch.STACKSIZE, false).getCount(), 2, "extracted");
        helper.assertValueEqual(storage.getMaxQuantity(), 4096L, "capacity");
        helper.assertValueEqual(stone(itemStoreOf(battery)), 8L, "stored");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSimulatedInsertCreatesNoStore(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        int simulated = GameTestsBattery.insert(handler, 0, STONE, 64, true);
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "no store after simulating");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 64, false), simulated, "simulation matches the insert");
        helper.assertTrue(battery.has(RegistryEntries.COMPONENT_STORE_ID), "store after inserting");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbortedInsertLeavesNoStore(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        ItemAccess access = ItemAccess.forStack(battery);
        ResourceHandler<ItemResource> handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Item.ITEM, access);
        int storeId;
        try (Transaction transaction = Transaction.openRoot()) {
            // A committed nested transaction is still undone by its outer transaction
            try (Transaction nested = Transaction.open(transaction)) {
                helper.assertValueEqual(handler.insert(0, STONE, 10, nested), 10, "inserted in the transaction");
                nested.commit();
            }
            Integer id = access.getResource().get(RegistryEntries.COMPONENT_STORE_ID);
            helper.assertTrue(id != null, "store through the access within the transaction");
            storeId = id;
            helper.assertTrue(manager().getMeta(storeId) != null, "store registered within the transaction");
            helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "item unchanged before the commit");
        }
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "no store on the item");
        helper.assertTrue(manager().getMeta(storeId) == null, "store unregistered");
        // Before any lookup, as the data storage caches absent data too
        helper.assertTrue(!manager().getStorage().cache.containsKey(manager().getType(storeId)), "store not in the data storage");
        helper.assertTrue(!manager().isLoaded(storeId) && manager().get(storeId) == null, "store not loaded");
        manager().waitForIO();
        helper.assertTrue(!Files.exists(manager().getDataFile(storeId)), "no store file");

        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 10, false), 10, "inserted");
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_STORE_ID), storeId, "the discarded id is reused");
        manager().waitForIO();
        helper.assertTrue(Files.exists(manager().getDataFile(storeId)), "store file after the commit");
        helper.assertValueEqual(stone(itemStoreOf(battery)), 10L, "stored");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStacksAcceptNothing(GameTestHelper helper) {
        // Like stacks of buckets, so that slots that accept containers still accept them
        ItemStack items = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 2);
        ResourceHandler<ItemResource> itemHandler = itemHandler(items);
        helper.assertTrue(itemHandler != null, "item handler");
        helper.assertValueEqual(GameTestsBattery.insert(itemHandler, 0, STONE, 5, false), 0, "item batteries accept nothing");
        helper.assertTrue(!items.has(RegistryEntries.COMPONENT_STORE_ID), "no store");

        ItemStack fluids = new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get(), 2);
        ResourceHandler<FluidResource> fluidHandler = fluidHandler(fluids);
        helper.assertTrue(fluidHandler != null, "fluid handler");
        helper.assertValueEqual(GameTestsBattery.insert(fluidHandler, WATER, 1000, false), 0, "fluid batteries accept nothing");
        helper.assertTrue(!fluids.has(RegistryEntries.COMPONENT_STORE_ID), "no store");

        // The stack became a single item after the lookup
        fluids.setCount(1);
        helper.assertValueEqual(GameTestsBattery.insert(fluidHandler, WATER, 1000, false), 1000, "single item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStoreOfPlacedBatteryExposesNothing(GameTestHelper helper) {
        ItemStack battery = itemBattery(4096, new ItemStack(Items.STONE, 5));
        helper.assertTrue(slotlessItemHandler(battery) != null, "before placing");
        // Placing uses a copy, like creative pick-block gives a copy of a placed battery
        GameTestsBattery.place(helper, POS, battery);
        assertNoCapabilities(helper, battery, "copy of a placed battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPendingStoresExposeNothing(GameTestHelper helper) {
        ItemStack output = craft(helper, itemBattery(100, new ItemStack(Items.STONE, 5)), itemBattery(100, new ItemStack(Items.DIRT, 5)));
        helper.assertTrue(output.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS), "pending stores");
        assertNoCapabilities(helper, output, "pending stores");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStoreOfOtherComponentExposesNothing(GameTestHelper helper) {
        ItemStack battery = itemBattery(4096, new ItemStack(Items.STONE, 5));
        // Like a store that can not be used as the store of this battery
        battery.set(RegistryEntries.COMPONENT_STORE_ID, fluidBattery(water(1)).get(RegistryEntries.COMPONENT_STORE_ID));
        assertNoCapabilities(helper, battery, "store of another component");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testDeletedStoreIsEmpty(GameTestHelper helper) {
        ItemStack battery = itemBattery(4096, new ItemStack(Items.STONE, 5));
        int storeId = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        manager().delete(storeId);
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        helper.assertTrue(handler != null, "item handler");
        helper.assertValueEqual(handler.size(), 1, "no contents");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 3, false), 3, "inserted");
        helper.assertTrue(battery.get(RegistryEntries.COMPONENT_STORE_ID) != storeId, "new store");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockedItem(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        battery.set(RegistryEntries.COMPONENT_LOCKED_TYPES, new LockedTypes<>(BatteryTypes.ITEM, List.of(new ItemStack(Items.STONE))));
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 5, false), 0, "other types are refused");
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "no store for refused items");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 5, false), 5, "locked types are accepted");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVoidOverflowItem(GameTestHelper helper) {
        ItemStack battery = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 64);
        battery.set(RegistryEntries.COMPONENT_VOID_OVERFLOW, net.minecraft.util.Unit.INSTANCE);
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 64, false), 64, "inserted");
        long stored = stone(itemStoreOf(battery));
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 64, false), 64, "overflow of a held type is voided");
        helper.assertValueEqual(stone(itemStoreOf(battery)), stored, "nothing more is stored");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 5, false), 0, "overflow of a new type is not voided");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testEmptiedItemLosesStore(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        GameTestsBattery.insert(handler, 0, STONE, 5, false);
        int storeId = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        GameTestsBattery.extract(handler, 1, STONE, 5, false);
        helper.assertTrue(battery.has(RegistryEntries.COMPONENT_STORE_ID), "the store is kept within the tick");
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "no store");
            helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_CONTENT_SUMMARY), "no summary");
            helper.assertTrue(manager().getMeta(storeId) == null, "store deleted");
            helper.assertTrue(ItemStack.isSameItemSameComponents(battery, emptyItemBattery()), "stacks with new batteries");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testExtractThenInsertKeepsStore(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        GameTestsBattery.insert(handler, 0, STONE, 5, false);
        int storeId = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        GameTestsBattery.extract(handler, 1, STONE, 5, false);
        GameTestsBattery.insert(handler, 0, STONE, 3, false);
        helper.runAfterDelay(1, () -> {
            helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_STORE_ID), storeId, "same store");
            helper.assertValueEqual(stone(itemStoreOf(battery)), 3L, "stored");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContentSummaryFollowsStore(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        GameTestsBattery.insert(handler, 0, STONE, 10, false);
        GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 3, false);
        helper.runAfterDelay(1, () -> {
            helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), ContentSummary.of(BatteryTypes.ITEM, itemStoreOf(battery)), "summary after inserting");
            GameTestsBattery.extract(handler, 1, STONE, 4, false);
            helper.runAfterDelay(1, () -> {
                helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 9L, "summary after extracting");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testInventoryTickUpdatesSummary(GameTestHelper helper) {
        ItemStack battery = itemBattery(4096, new ItemStack(Items.STONE, 5));
        FakePlayer player = holding(helper, battery);
        // Such as through a copy of the item
        itemStoreOf(battery).insert(new ItemStack(Items.STONE, 7), false);
        player.getInventory().tick();
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 12L, "summary");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testInventoryTickRemovesEmptiedStore(GameTestHelper helper) {
        ItemStack battery = itemBattery(4096, new ItemStack(Items.STONE, 5));
        int storeId = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        FakePlayer player = holding(helper, battery);
        // Such as through a copy of the item
        itemStoreOf(battery).clear();
        player.getInventory().tick();
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "no store");
        helper.assertTrue(manager().getMeta(storeId) == null, "store deleted");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlayerSlotAccess(GameTestHelper helper) {
        FakePlayer player = holding(helper, emptyItemBattery());
        ItemStack held = player.getMainHandItem();
        ItemAccess access = ItemAccess.forPlayerSlot(player, player.getInventory().getSelectedSlot());
        ResourceHandler<ItemResource> handler = access.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Item.ITEM);
        helper.assertTrue(handler != null, "item handler");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 10, false), 10, "inserted");
        helper.assertTrue(player.getMainHandItem() == held, "the held item is changed in place");
        helper.assertTrue(held.has(RegistryEntries.COMPONENT_STORE_ID), "store on the held item");
        helper.assertValueEqual(GameTestsBattery.extract(handler, 1, STONE, 4, false), 4, "extracted");
        helper.runAfterDelay(1, () -> {
            helper.assertValueEqual(held.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 6L, "summary of the held item");
            helper.assertValueEqual(batteries(player).size(), 1, "no other batteries");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlayerSlotAccessWithStack(GameTestHelper helper) {
        FakePlayer player = holding(helper, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 2));
        ItemAccess access = ItemAccess.forPlayerSlot(player, player.getInventory().getSelectedSlot()).oneByOne();
        ResourceHandler<ItemResource> handler = access.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Item.ITEM);
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 10, false), 10, "inserted into one item of the stack");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "one empty battery left in the hand");
        helper.assertTrue(!player.getMainHandItem().has(RegistryEntries.COMPONENT_STORE_ID), "the held battery has no store");
        List<ItemStack> filled = batteries(player).stream().filter(itemStack -> itemStack.has(RegistryEntries.COMPONENT_STORE_ID)).toList();
        helper.assertValueEqual(filled.size(), 1, "one battery with a store is stowed in the inventory");
        helper.assertValueEqual(stone(itemStoreOf(filled.getFirst())), 10L, "stored");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidHandler(GameTestHelper helper) {
        ItemStack battery = emptyFluidBattery();
        ResourceHandler<FluidResource> handler = fluidHandler(battery);
        helper.assertTrue(handler != null, "fluid handler");
        helper.assertTrue(itemHandler(battery) == null, "no item handler");

        helper.assertValueEqual(GameTestsBattery.insert(handler, WATER, 1000, false), 1000, "filled");
        helper.assertValueEqual(GameTestsBattery.extract(handler, WATER, 300, false), 300, "drained");
        helper.assertTrue(battery.has(RegistryEntries.COMPONENT_STORE_ID), "changes are made in the store of the item");
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STAGED_CHANGES), "nothing is staged");
        helper.assertValueEqual(handler.getAmountAsLong(0), 700L, "contents");
        helper.assertValueEqual(handler.getCapacityAsLong(1, WATER), (long) GeneralConfig.fluidBatteryCapacity - 700, "capacity of the empty index");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 700L, "stored");
        helper.runAfterDelay(1, () -> {
            helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 700L, "summary");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testChangesAcrossLookupsAndCopies(GameTestHelper helper) {
        ItemStack battery = fluidBattery(water(1000));
        GameTestsBattery.insert(fluidHandler(battery), WATER, 500, false);
        GameTestsBattery.extract(fluidHandler(battery), WATER, 200, false);
        helper.assertValueEqual(fluidHandler(battery).getAmountAsLong(0), 1300L, "changes of earlier lookups");

        // Such as through a copy of the item
        fluidStoreOf(battery).insert(water(50), false);
        helper.assertValueEqual(fluidHandler(battery).getAmountAsLong(0), 1350L, "store changes");

        // Copies refer to the same store
        ItemStack copy = battery.copy();
        helper.assertValueEqual(GameTestsBattery.extract(fluidHandler(copy), WATER, 1000, false), 1000, "drained the copy");
        helper.assertValueEqual(fluidHandler(battery).getAmountAsLong(0), 350L, "changes of a copy are in the shared store");
        helper.assertValueEqual(fluidHandler(copy).getAmountAsLong(0), 350L, "copy");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidIngredientStorage(GameTestHelper helper) {
        ItemStack battery = fluidBattery(water(1000));
        IIngredientComponentStorage<FluidStack, Integer> storage = battery.getCapability(Capabilities.IngredientComponentStorageHandler.ITEM)
                .getStorage(IngredientComponent.FLUIDSTACK);
        helper.assertValueEqual(storage.extract(water(400), FluidMatch.FLUID | FluidMatch.AMOUNT, false).getAmount(), 400, "extracted");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 600L, "extracted from the store");
        helper.assertValueEqual(GameTestsBattery.extract(fluidHandler(battery), WATER, 1000, true), 600, "both capabilities see the change");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSimulationsChangeNothing(GameTestHelper helper) {
        ItemStack battery = fluidBattery(water(1000));
        ItemStack before = battery.copy();
        ItemStack empty = emptyFluidBattery();
        ResourceHandler<FluidResource> tank = tank(helper, 5000);

        // Simulations move contents in a transaction that is not committed
        try (Transaction transaction = Transaction.openRoot()) {
            helper.assertValueEqual(ResourceHandlerUtil.move(tank, fluidHandler(battery), resource -> true, 2000, transaction), 2000, "simulated fill");
            helper.assertValueEqual(ResourceHandlerUtil.move(fluidHandler(battery), tank, resource -> true, 500, transaction), 500, "simulated empty");
            helper.assertValueEqual(ResourceHandlerUtil.move(tank, fluidHandler(empty), resource -> true, 1000, transaction), 1000, "simulated fill of an empty battery");
        }
        helper.assertTrue(FluidStack.matches(FluidUtil.getFirstStackContained(battery), water(1000)), "contents read through FluidUtil");

        helper.assertTrue(ItemStack.isSameItemSameComponents(battery, before), "battery unchanged");
        helper.assertTrue(ItemStack.isSameItemSameComponents(empty, emptyFluidBattery()), "empty battery unchanged");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 1000L, "store unchanged");
        helper.assertValueEqual(water(tank), 5000L, "tank unchanged");
        helper.runAfterDelay(1, () -> {
            helper.assertValueEqual(water(fluidStoreOf(battery)), 1000L, "store unchanged after the tick");
            helper.assertTrue(ItemStack.isSameItemSameComponents(battery, before), "battery unchanged after the tick");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidUtilInteraction(GameTestHelper helper) {
        ResourceHandler<FluidResource> tank = tank(helper, 5000);
        FakePlayer player = holding(helper, emptyFluidBattery());

        helper.assertTrue(FluidUtil.interactWithFluidHandler(player, InteractionHand.MAIN_HAND, null, tank), "filled from the tank");
        helper.assertValueEqual(water(tank), 0L, "tank emptied");
        ItemStack battery = player.getMainHandItem();
        helper.assertValueEqual(water(fluidStoreOf(battery)), 5000L, "battery filled");
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 5000L, "summary");

        helper.assertTrue(FluidUtil.interactWithFluidHandler(player, InteractionHand.MAIN_HAND, null, tank), "emptied into the tank");
        helper.assertValueEqual(water(tank), 5000L, "tank filled");
        player.getInventory().tick();
        battery = player.getMainHandItem();
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "empty battery has no store");
        helper.assertTrue(ItemStack.isSameItemSameComponents(battery, emptyFluidBattery()), "stacks with new batteries");
        helper.assertValueEqual(batteries(player).size(), 1, "no other batteries");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidUtilInteractionWithStack(GameTestHelper helper) {
        ResourceHandler<FluidResource> tank = tank(helper, 5000);
        FakePlayer player = holding(helper, new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get(), 2));
        int stores = manager().getRegistry().getStores().size();

        // This fills one battery of the stack, which is stowed in the inventory
        helper.assertTrue(FluidUtil.interactWithFluidHandler(player, InteractionHand.MAIN_HAND, null, tank), "filled from the tank");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "one empty battery left in the hand");
        helper.assertValueEqual(manager().getRegistry().getStores().size(), stores + 1, "one new store");
        long stored = 0;
        for (ItemStack itemStack : batteries(player)) {
            stored += water(fluidStoreOf(itemStack));
        }
        helper.assertValueEqual(stored, 5000L, "stored in batteries");
        helper.assertValueEqual(water(tank), 0L, "tank emptied");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeInteractionAddsFilledCopy(GameTestHelper helper) {
        ResourceHandler<FluidResource> tank = tank(helper, 5000);
        FakePlayer player = holding(helper, emptyFluidBattery(), GameType.CREATIVE);
        ItemStack held = player.getMainHandItem();

        // Like buckets in creative mode
        helper.assertTrue(FluidUtil.interactWithFluidHandler(player, InteractionHand.MAIN_HAND, null, tank), "filled from the tank");
        helper.assertValueEqual(water(tank), 0L, "tank emptied");
        helper.assertTrue(player.getMainHandItem() == held && ItemStack.isSameItemSameComponents(held, emptyFluidBattery()), "the held battery is unchanged");
        List<ItemStack> filled = batteries(player).stream().filter(itemStack -> itemStack.has(RegistryEntries.COMPONENT_STORE_ID)).toList();
        helper.assertValueEqual(filled.size(), 1, "a filled copy is added");
        helper.assertValueEqual(water(fluidStoreOf(filled.getFirst())), 5000L, "contents of the copy");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeInteractionUpdatesWithoutCopies(GameTestHelper helper) {
        ResourceHandler<FluidResource> tank = tank(helper, 5000);
        ItemStack battery = fluidBattery(water(1000));
        FakePlayer player = holding(helper, battery, GameType.CREATIVE);

        helper.assertTrue(FluidUtil.interactWithFluidHandler(player, InteractionHand.MAIN_HAND, null, tank), "filled from the tank");
        helper.assertValueEqual(water(tank), 0L, "tank emptied");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 6000L, "stored in the store of the held battery");
        helper.runAfterDelay(1, () -> {
            // The summary can not be changed through the access of a player in creative mode, which would add a copy
            helper.assertValueEqual(batteries(player).size(), 1, "no copies are added");
            player.getInventory().tick();
            helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 6000L, "summary after the inventory tick");
            helper.assertValueEqual(batteries(player).size(), 1, "still no copies");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLegacyStagedChangesAreUnusable(GameTestHelper helper) {
        ItemStack battery = withStagedWater(fluidBattery(water(1000)), 500);
        assertNoCapabilities(helper, battery, "staged changes");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 1000L, "store unchanged");

        // In a player's inventory, the item itself is used, so its changes are applied
        FakePlayer player = holding(helper, battery);
        player.getInventory().tick();
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STAGED_CHANGES), "no staged changes");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 1500L, "stored");
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 1500L, "summary");
        helper.assertTrue(fluidHandler(battery) != null, "usable after applying");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLegacyStagedChangesWithoutStore(GameTestHelper helper) {
        ItemStack battery = withStagedWater(emptyFluidBattery(), 700);
        assertNoCapabilities(helper, battery, "staged changes");
        FakePlayer player = holding(helper, battery);
        player.getInventory().tick();
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STAGED_CHANGES), "no staged changes");
        helper.assertValueEqual(manager().getMeta(battery.get(RegistryEntries.COMPONENT_STORE_ID)).owner(), StoreOwner.ITEM, "new store held by the item");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 700L, "stored");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlacingAppliesStagedChanges(GameTestHelper helper) {
        ItemStack battery = withStagedWater(emptyFluidBattery(), 1000);
        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, POS, battery);
        @SuppressWarnings("unchecked")
        IIngredientStore<FluidStack, Integer> store = (IIngredientStore<FluidStack, Integer>) placed.getStore();
        helper.assertValueEqual(water(store), 1000L, "placed contents");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbAppliesStagedChanges(GameTestHelper helper) {
        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, POS, emptyFluidBattery());
        ItemStack battery = withStagedWater(emptyFluidBattery(), 1000);
        helper.assertValueEqual(placed.absorb(battery), BatteryAbsorbResult.ABSORBED, "absorbed");
        @SuppressWarnings("unchecked")
        IIngredientStore<FluidStack, Integer> store = (IIngredientStore<FluidStack, Integer>) placed.getStore();
        helper.assertValueEqual(water(store), 1000L, "absorbed contents");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStagedChangesAreNotCombined(GameTestHelper helper) {
        ItemStack battery = withStagedWater(emptyFluidBattery(), 1000);
        helper.assertTrue(craft(helper, battery, emptyFluidBattery()).isEmpty(), "no combination with staged changes");
        helper.assertTrue(!BatteryTypes.ITEM.canStore(battery), "can not be stored in item batteries");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeItemBattery(GameTestHelper helper) {
        assertNoCapabilities(helper, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get()), "creative battery without types");

        ItemStack battery = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get(), IngredientComponent.ITEMSTACK, 4096,
                store -> store.insert(new ItemStack(Items.STONE), false));
        ResourceHandler<ItemResource> handler = itemHandler(battery);
        helper.assertTrue(handler != null, "item handler");
        for (int i = 0; i < 3; i++) {
            helper.assertValueEqual(GameTestsBattery.extract(handler, 1, STONE, 64, false), 64, "infinite extraction");
        }
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, STONE, 64, false), 64, "provided types are accepted");
        helper.assertValueEqual(GameTestsBattery.insert(handler, 0, ItemResource.of(Items.DIRT), 64, false), 0, "other types are refused");
        helper.assertValueEqual(itemStoreOf(battery).getTypeCount(), 1, "provided types unchanged");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeFluidBattery(GameTestHelper helper) {
        ItemStack battery = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY_CREATIVE.get(), IngredientComponent.FLUIDSTACK, 16000,
                store -> store.insert(water(1), false));
        ItemStack before = battery.copy();
        ResourceHandler<FluidResource> handler = fluidHandler(battery);
        for (int i = 0; i < 3; i++) {
            helper.assertValueEqual(GameTestsBattery.extract(handler, WATER, 100000, false), 100000, "infinite draining");
        }
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(ItemStack.isSameItemSameComponents(battery, before), "the item is unchanged");
            helper.succeed();
        });
    }

}
