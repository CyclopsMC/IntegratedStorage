package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.util.thread.EffectiveSide;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidActionResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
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
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageHandler;
import org.cyclops.integrateddynamics.core.blockentity.BatteryAbsorbResult;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.manager;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.player;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.batteryItem;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.craft;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.itemBattery;

/**
 * Capabilities of battery items.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryItemCapabilities {

    public static final String TEMPLATE_EMPTY = "empty10";
    private static final BlockPos POS = new BlockPos(2, 1, 2);
    private static final BlockPos POS_TANK = new BlockPos(6, 1, 6);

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

    static IFluidHandler tank(GameTestHelper helper, int water) {
        GameTestsBattery.place(helper, POS_TANK, emptyFluidBattery());
        IFluidHandler tank = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, helper.absolutePos(POS_TANK), null);
        helper.assertTrue(tank != null, "tank");
        tank.fill(water(water), IFluidHandler.FluidAction.EXECUTE);
        return tank;
    }

    static long water(IFluidHandler tank) {
        long amount = 0;
        for (int i = 0; i < tank.getTanks(); i++) {
            if (tank.getFluidInTank(i).getFluid() == Fluids.WATER) {
                amount += tank.getFluidInTank(i).getAmount();
            }
        }
        return amount;
    }

    static FakePlayer holding(GameTestHelper helper, ItemStack itemStack) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, itemStack);
        return player;
    }

    static void assertNoCapabilities(GameTestHelper helper, ItemStack battery, String message) {
        helper.assertTrue(battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM) == null, message + ": item handler");
        helper.assertTrue(battery.getCapability(Capabilities.SlotlessItemHandler.ITEM) == null, message + ": slotless item handler");
        helper.assertTrue(battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM) == null, message + ": fluid handler");
        helper.assertTrue(battery.getCapability(Capabilities.IngredientComponentStorageHandler.ITEM) == null, message + ": ingredient storage");
    }

    /**
     * Threads outside of the server's thread group are on the client side, see {@link EffectiveSide}.
     */
    static <T> T onClient(Supplier<T> supplier) {
        try {
            return CompletableFuture.supplyAsync(() -> {
                if (!EffectiveSide.get().isClient()) {
                    throw new GameTestAssertException("Not on the client side");
                }
                return supplier.get();
            }, runnable -> new Thread(new ThreadGroup("client"), runnable).start()).join();
        } catch (CompletionException e) {
            throw e.getCause() instanceof RuntimeException cause ? cause : e;
        }
    }

    static void assertNoCapabilitiesOnClient(GameTestHelper helper, ItemStack battery, String message) {
        onClient(() -> {
            assertNoCapabilities(helper, battery, message);
            return null;
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemHandler(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        helper.assertTrue(handler != null, "item handler");
        helper.assertTrue(battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM) == null, "no fluid handler");

        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STONE, 10), false).isEmpty(), "inserted");
        Integer storeId = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        helper.assertTrue(storeId != null, "the first insert creates a store");
        helper.assertValueEqual(manager().getMeta(storeId).owner(), StoreOwner.ITEM, "owner");
        helper.assertValueEqual(handler.getSlots(), 2, "slots");
        helper.assertTrue(ItemStack.matches(handler.getStackInSlot(1), new ItemStack(Items.STONE, 10)), "slot contents");
        helper.assertValueEqual(handler.extractItem(1, 4, false).getCount(), 4, "extracted");
        helper.assertValueEqual(stone(itemStoreOf(battery)), 6L, "stored");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSlotlessItemHandler(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        ISlotlessItemHandler handler = battery.getCapability(Capabilities.SlotlessItemHandler.ITEM);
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
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        ItemStack simulated = handler.insertItem(0, new ItemStack(Items.STONE, 64), true);
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "no store after simulating");
        helper.assertTrue(ItemStack.matches(simulated, handler.insertItem(0, new ItemStack(Items.STONE, 64), false)), "simulation matches the insert");
        helper.assertTrue(battery.has(RegistryEntries.COMPONENT_STORE_ID), "store after inserting");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStacksAcceptNothing(GameTestHelper helper) {
        // Like stacks of buckets, so that slots that accept containers still accept them
        ItemStack items = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 2);
        IItemHandler itemHandler = items.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        helper.assertTrue(itemHandler != null, "item handler");
        helper.assertValueEqual(itemHandler.insertItem(0, new ItemStack(Items.STONE, 5), false).getCount(), 5, "item batteries accept nothing");
        helper.assertTrue(!items.has(RegistryEntries.COMPONENT_STORE_ID), "no store");

        ItemStack fluids = new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get(), 2);
        IFluidHandlerItem fluidHandler = fluids.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
        helper.assertTrue(fluidHandler != null, "fluid handler");
        helper.assertValueEqual(fluidHandler.fill(water(1000), IFluidHandler.FluidAction.EXECUTE), 0, "fluid batteries accept nothing");
        helper.assertTrue(!fluids.has(RegistryEntries.COMPONENT_STAGED_CHANGES), "nothing staged");

        // The stack became a single item after the lookup
        fluids.setCount(1);
        helper.assertValueEqual(fluidHandler.fill(water(1000), IFluidHandler.FluidAction.EXECUTE), 1000, "single item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStoreOfPlacedBatteryExposesNothing(GameTestHelper helper) {
        ItemStack battery = itemBattery(4096, new ItemStack(Items.STONE, 5));
        helper.assertTrue(battery.getCapability(Capabilities.SlotlessItemHandler.ITEM) != null, "before placing");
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
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        helper.assertTrue(handler != null, "item handler");
        helper.assertValueEqual(handler.getSlots(), 1, "no contents");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.DIRT, 3), false).isEmpty(), "inserted");
        helper.assertTrue(battery.get(RegistryEntries.COMPONENT_STORE_ID) != storeId, "new store");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testLockedItem(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        battery.set(RegistryEntries.COMPONENT_LOCKED_TYPES, new LockedTypes<>(BatteryTypes.ITEM, List.of(new ItemStack(Items.STONE))));
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        helper.assertValueEqual(handler.insertItem(0, new ItemStack(Items.DIRT, 5), false).getCount(), 5, "other types are refused");
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "no store for refused items");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STONE, 5), false).isEmpty(), "locked types are accepted");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVoidOverflowItem(GameTestHelper helper) {
        ItemStack battery = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 64);
        battery.set(RegistryEntries.COMPONENT_VOID_OVERFLOW, net.minecraft.util.Unit.INSTANCE);
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STONE, 64), false).isEmpty(), "inserted");
        long stored = stone(itemStoreOf(battery));
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STONE, 64), false).isEmpty(), "overflow of a held type is voided");
        helper.assertValueEqual(stone(itemStoreOf(battery)), stored, "nothing more is stored");
        helper.assertValueEqual(handler.insertItem(0, new ItemStack(Items.DIRT, 5), false).getCount(), 5, "overflow of a new type is not voided");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testEmptiedItemLosesStore(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        handler.insertItem(0, new ItemStack(Items.STONE, 5), false);
        int storeId = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        handler.extractItem(1, 5, false);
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
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        handler.insertItem(0, new ItemStack(Items.STONE, 5), false);
        int storeId = battery.get(RegistryEntries.COMPONENT_STORE_ID);
        handler.extractItem(1, 5, false);
        handler.insertItem(0, new ItemStack(Items.STONE, 3), false);
        helper.runAfterDelay(1, () -> {
            helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_STORE_ID), storeId, "same store");
            helper.assertValueEqual(stone(itemStoreOf(battery)), 3L, "stored");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContentSummaryFollowsStore(GameTestHelper helper) {
        ItemStack battery = emptyItemBattery();
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        handler.insertItem(0, new ItemStack(Items.STONE, 10), false);
        handler.insertItem(0, new ItemStack(Items.DIRT, 3), false);
        helper.runAfterDelay(1, () -> {
            helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), ContentSummary.of(BatteryTypes.ITEM, itemStoreOf(battery)), "summary after inserting");
            handler.extractItem(1, 4, false);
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
    public void testFluidHandlerStagesChanges(GameTestHelper helper) {
        ItemStack battery = emptyFluidBattery();
        IFluidHandlerItem handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
        helper.assertTrue(handler != null, "fluid handler");
        helper.assertTrue(handler.getContainer() == battery, "container");
        helper.assertTrue(battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM) == null, "no item handler");

        helper.assertValueEqual(handler.fill(water(1000), IFluidHandler.FluidAction.EXECUTE), 1000, "filled");
        helper.assertValueEqual(handler.drain(300, IFluidHandler.FluidAction.EXECUTE).getAmount(), 300, "drained");
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "no store yet");
        helper.assertTrue(battery.has(RegistryEntries.COMPONENT_STAGED_CHANGES), "staged changes");
        helper.assertTrue(handler.getFluidInTank(0).getAmount() == 700, "contents include staged changes");
        helper.assertValueEqual(handler.getTankCapacity(1), GeneralConfig.fluidBatteryCapacity - 700, "capacity includes staged changes");

        // In a player's inventory, the item itself is used, so its changes are applied
        FakePlayer player = holding(helper, battery);
        player.getInventory().tick();
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STAGED_CHANGES), "no staged changes");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 700L, "stored");
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 700L, "summary");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStagedChangesAcrossLookups(GameTestHelper helper) {
        ItemStack battery = fluidBattery(water(1000));
        battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).fill(water(500), IFluidHandler.FluidAction.EXECUTE);
        battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).drain(200, IFluidHandler.FluidAction.EXECUTE);
        helper.assertValueEqual(battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount(), 1300, "staged changes of earlier lookups");

        // Such as through a copy of the item
        fluidStoreOf(battery).insert(water(50), false);
        helper.assertValueEqual(battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount(), 1350, "store changes");

        ItemStack copy = battery.copy();
        copy.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).drain(1000, IFluidHandler.FluidAction.EXECUTE);
        helper.assertValueEqual(battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount(), 1350, "changes of a copy are its own");
        helper.assertValueEqual(copy.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount(), 350, "copy");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidIngredientStorageStagesChanges(GameTestHelper helper) {
        ItemStack battery = fluidBattery(water(1000));
        IIngredientComponentStorage<FluidStack, Integer> storage = battery.getCapability(Capabilities.IngredientComponentStorageHandler.ITEM)
                .getStorage(IngredientComponent.FLUIDSTACK);
        helper.assertValueEqual(storage.extract(water(400), FluidMatch.FLUID | FluidMatch.AMOUNT, false).getAmount(), 400, "extracted");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 1000L, "store unchanged");
        IFluidHandlerItem handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
        helper.assertValueEqual(handler.drain(1000, IFluidHandler.FluidAction.SIMULATE).getAmount(), 600, "both capabilities see the staged changes");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidUtilSimulationChangesNothing(GameTestHelper helper) {
        ItemStack battery = fluidBattery(water(1000));
        IFluidHandler tank = tank(helper, 5000);

        // These execute on copies of the battery to simulate
        FluidActionResult filled = FluidUtil.tryFillContainer(battery, tank, 2000, null, false);
        helper.assertTrue(filled.isSuccess(), "simulated fill");
        FluidActionResult emptied = FluidUtil.tryEmptyContainer(battery, tank, 500, null, false);
        helper.assertTrue(emptied.isSuccess(), "simulated empty");

        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STAGED_CHANGES), "no staged changes on the battery");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 1000L, "store unchanged");
        helper.assertValueEqual(water(tank), 5000L, "tank unchanged");
        helper.runAfterDelay(1, () -> {
            helper.assertValueEqual(water(fluidStoreOf(battery)), 1000L, "store unchanged after the tick");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidUtilInteraction(GameTestHelper helper) {
        IFluidHandler tank = tank(helper, 5000);
        FakePlayer player = holding(helper, emptyFluidBattery());

        helper.assertTrue(FluidUtil.interactWithFluidHandler(player, InteractionHand.MAIN_HAND, tank), "filled from the tank");
        helper.assertValueEqual(water(tank), 0L, "tank emptied");
        player.getInventory().tick();
        ItemStack battery = player.getMainHandItem();
        helper.assertValueEqual(water(fluidStoreOf(battery)), 5000L, "battery filled");

        helper.assertTrue(FluidUtil.interactWithFluidHandler(player, InteractionHand.MAIN_HAND, tank), "emptied into the tank");
        helper.assertValueEqual(water(tank), 5000L, "tank filled");
        player.getInventory().tick();
        battery = player.getMainHandItem();
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STORE_ID), "empty battery has no store");
        helper.assertTrue(ItemStack.isSameItemSameComponents(battery, emptyFluidBattery()), "stacks with new batteries");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidUtilInteractionWithStack(GameTestHelper helper) {
        IFluidHandler tank = tank(helper, 5000);
        FakePlayer player = holding(helper, new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get(), 2));
        int stores = manager().getRegistry().getStores().size();

        // This first simulates on a copy, and then fills another copy that is stowed in the inventory
        helper.assertTrue(FluidUtil.interactWithFluidHandler(player, InteractionHand.MAIN_HAND, tank), "filled from the tank");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "one empty battery left in the hand");
        player.getInventory().tick();
        helper.assertValueEqual(manager().getRegistry().getStores().size(), stores + 1, "one new store");
        long stored = 0;
        for (ItemStack itemStack : player.getInventory().items) {
            if (itemStack.getItem() == RegistryEntries.BLOCK_FLUID_BATTERY.get().asItem()) {
                stored += water(fluidStoreOf(itemStack));
            }
        }
        helper.assertValueEqual(stored, 5000L, "stored in batteries");
        helper.assertValueEqual(water(tank), 0L, "tank emptied");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlacingAppliesStagedChanges(GameTestHelper helper) {
        ItemStack battery = emptyFluidBattery();
        battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).fill(water(1000), IFluidHandler.FluidAction.EXECUTE);
        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, POS, battery);
        @SuppressWarnings("unchecked")
        IIngredientStore<FluidStack, Integer> store = (IIngredientStore<FluidStack, Integer>) placed.getStore();
        helper.assertValueEqual(water(store), 1000L, "placed contents");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbAppliesStagedChanges(GameTestHelper helper) {
        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, POS, emptyFluidBattery());
        ItemStack battery = emptyFluidBattery();
        battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).fill(water(1000), IFluidHandler.FluidAction.EXECUTE);
        helper.assertValueEqual(placed.absorb(battery), BatteryAbsorbResult.ABSORBED, "absorbed");
        @SuppressWarnings("unchecked")
        IIngredientStore<FluidStack, Integer> store = (IIngredientStore<FluidStack, Integer>) placed.getStore();
        helper.assertValueEqual(water(store), 1000L, "absorbed contents");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStagedChangesAreNotCombined(GameTestHelper helper) {
        ItemStack battery = emptyFluidBattery();
        battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM).fill(water(1000), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(craft(helper, battery, emptyFluidBattery()).isEmpty(), "no combination with staged changes");
        helper.assertTrue(!BatteryTypes.ITEM.canStore(battery), "can not be stored in item batteries");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeItemBattery(GameTestHelper helper) {
        assertNoCapabilities(helper, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get()), "creative battery without types");

        ItemStack battery = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get(), IngredientComponent.ITEMSTACK, 4096,
                store -> store.insert(new ItemStack(Items.STONE), false));
        IItemHandler handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        helper.assertTrue(handler != null, "item handler");
        for (int i = 0; i < 3; i++) {
            helper.assertValueEqual(handler.extractItem(1, 64, false).getCount(), 64, "infinite extraction");
        }
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STONE, 64), false).isEmpty(), "provided types are accepted");
        helper.assertValueEqual(handler.insertItem(0, new ItemStack(Items.DIRT, 64), false).getCount(), 64, "other types are refused");
        helper.assertValueEqual(itemStoreOf(battery).getTypeCount(), 1, "provided types unchanged");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeFluidBattery(GameTestHelper helper) {
        ItemStack battery = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY_CREATIVE.get(), IngredientComponent.FLUIDSTACK, 16000,
                store -> store.insert(water(1), false));
        IFluidHandlerItem handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
        for (int i = 0; i < 3; i++) {
            helper.assertValueEqual(handler.drain(water(100000), IFluidHandler.FluidAction.EXECUTE).getAmount(), 100000, "infinite draining");
        }
        helper.assertTrue(!battery.has(RegistryEntries.COMPONENT_STAGED_CHANGES), "nothing is staged");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClientPredictsEmptyFluidBattery(GameTestHelper helper) {
        ItemStack battery = emptyFluidBattery();
        onClient(() -> {
            IFluidHandlerItem handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
            helper.assertTrue(handler != null, "fluid handler on the client");
            helper.assertTrue(handler.getContainer() == battery, "container");
            helper.assertTrue(handler.drain(1000, IFluidHandler.FluidAction.SIMULATE).isEmpty(), "nothing to drain");
            helper.assertValueEqual(handler.fill(water(1000), IFluidHandler.FluidAction.EXECUTE), 1000, "filled");
            return null;
        });
        helper.assertTrue(ItemStack.isSameItemSameComponents(battery, emptyFluidBattery()), "the item is unchanged");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClientPredictsFluidBatteryContents(GameTestHelper helper) {
        ItemStack battery = fluidBattery(water(5000));
        ItemStack before = battery.copy();
        onClient(() -> {
            IFluidHandlerItem handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
            helper.assertValueEqual(handler.drain(water(16000), IFluidHandler.FluidAction.SIMULATE).getAmount(), 5000, "drainable");
            helper.assertValueEqual(handler.fill(water(16000), IFluidHandler.FluidAction.SIMULATE), 11000, "fillable");
            helper.assertValueEqual(handler.drain(water(16000), IFluidHandler.FluidAction.EXECUTE).getAmount(), 5000, "drained");
            return null;
        });
        helper.assertTrue(ItemStack.isSameItemSameComponents(battery, before), "the item is unchanged");
        helper.assertValueEqual(water(fluidStoreOf(battery)), 5000L, "the store is unchanged");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClientPredictsFluidUtilLikeServer(GameTestHelper helper) {
        // Like a drying basin that is filled with water, which fills held items on both sides
        FluidTank clientTank = new FluidTank(1000);
        clientTank.fill(water(1000), IFluidHandler.FluidAction.EXECUTE);
        ItemStack battery = emptyFluidBattery();
        FluidActionResult clientResult = onClient(() -> FluidUtil.tryFillContainer(battery, clientTank, Integer.MAX_VALUE, null, true));
        helper.assertTrue(clientResult.isSuccess(), "filled on the client");
        helper.assertValueEqual(clientTank.getFluidAmount(), 0, "client tank emptied");
        helper.assertTrue(ItemStack.isSameItemSameComponents(battery, emptyFluidBattery()), "the item is unchanged on the client");

        FluidTank serverTank = new FluidTank(1000);
        serverTank.fill(water(1000), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(FluidUtil.tryFillContainer(battery, serverTank, Integer.MAX_VALUE, null, true).isSuccess(), "filled on the server");
        helper.assertValueEqual(serverTank.getFluidAmount(), 0, "server tank emptied");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClientPredictsStacks(GameTestHelper helper) {
        ItemStack fluids = new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get(), 2);
        onClient(() -> {
            IFluidHandlerItem handler = fluids.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
            helper.assertTrue(handler != null, "fluid handler on the client");
            helper.assertValueEqual(handler.fill(water(1000), IFluidHandler.FluidAction.SIMULATE), 0, "stacks accept nothing");
            return null;
        });
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClientPredictsLockedTypes(GameTestHelper helper) {
        ItemStack battery = emptyFluidBattery();
        battery.set(RegistryEntries.COMPONENT_LOCKED_TYPES, new LockedTypes<>(BatteryTypes.FLUID, List.of(new FluidStack(Fluids.LAVA, 1))));
        onClient(() -> {
            IFluidHandlerItem handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
            helper.assertValueEqual(handler.fill(water(1000), IFluidHandler.FluidAction.SIMULATE), 0, "other types are refused");
            helper.assertValueEqual(handler.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.SIMULATE), 1000, "locked types are accepted");
            return null;
        });
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClientPredictsTypesOutsideSummary(GameTestHelper helper) {
        ItemStack battery = itemBattery(150, new ItemStack(Items.STONE, 10), new ItemStack(Items.DIRT, 10), new ItemStack(Items.COBBLESTONE, 10),
                new ItemStack(Items.SAND, 10), new ItemStack(Items.GRAVEL, 10), new ItemStack(Items.OAK_LOG, 10), new ItemStack(Items.OAK_PLANKS, 10),
                new ItemStack(Items.GLASS, 10), new ItemStack(Items.BRICKS, 10), new ItemStack(Items.CLAY_BALL, 10), new ItemStack(Items.STICK, 10),
                new ItemStack(Items.APPLE, 10));
        helper.assertTrue(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).typeCount() > ContentSummary.MAX_TOP_ENTRIES, "types outside the summary");
        int server = battery.getCapability(Capabilities.SlotlessItemHandler.ITEM).insertItem(new ItemStack(Items.DIAMOND, 64), true).getCount();
        int client = onClient(() -> battery.getCapability(Capabilities.SlotlessItemHandler.ITEM).insertItem(new ItemStack(Items.DIAMOND, 64), true).getCount());
        helper.assertTrue(server > 0, "the battery is almost full");
        helper.assertValueEqual(client, server, "remaining after inserting");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClientPredictsCreativeFluidBattery(GameTestHelper helper) {
        assertNoCapabilitiesOnClient(helper, new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY_CREATIVE.get()), "creative battery without types");
        ItemStack battery = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY_CREATIVE.get(), IngredientComponent.FLUIDSTACK, 16000,
                store -> store.insert(water(1), false));
        onClient(() -> {
            IFluidHandlerItem handler = battery.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
            helper.assertValueEqual(handler.drain(water(100000), IFluidHandler.FluidAction.SIMULATE).getAmount(), 100000, "infinite draining");
            helper.assertValueEqual(handler.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.SIMULATE), 0, "other types are refused");
            return null;
        });
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClientPredictsNothingForPendingStores(GameTestHelper helper) {
        ItemStack output = craft(helper, itemBattery(100, new ItemStack(Items.STONE, 5)), itemBattery(100, new ItemStack(Items.DIRT, 5)));
        helper.assertTrue(output.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS), "pending stores");
        assertNoCapabilitiesOnClient(helper, output, "pending stores");
        helper.succeed();
    }

}
