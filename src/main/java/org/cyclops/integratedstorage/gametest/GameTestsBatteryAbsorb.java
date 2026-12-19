package org.cyclops.integratedstorage.gametest;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integrateddynamics.core.blockentity.BatteryAbsorbResult;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.persist.PersistedStore;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreSavedData;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.cyclops.integratedstorage.recipe.RecipeBatteryCombination;

import java.util.OptionalLong;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.TEMPLATE_EMPTY;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.manager;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.addUnknownEntry;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.assertDeleted;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.batteryItem;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.count;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.craft;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.itemBattery;

/**
 * Tests absorbing battery items into placed batteries.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryAbsorb {

    private static final BlockPos POS = new BlockPos(2, 1, 2);
    private static final BlockPos POS_OTHER = new BlockPos(6, 1, 6);
    private static final long BASE = GeneralConfig.itemBatteryCapacity;

    static BlockEntityIngredientBattery itemBatteryBlock(GameTestHelper helper, BlockPos pos, ItemStack... contents) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, pos, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        for (ItemStack content : contents) {
            GameTestsBattery.itemStore(battery).insert(content, false);
        }
        return battery;
    }

    static ItemStack emptyItemBatteries(int count) {
        return new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get(), count);
    }

    static void assertCapacity(GameTestHelper helper, BlockEntityIngredientBattery battery, long capacity) {
        helper.assertValueEqual(battery.getCapacity(), capacity, "capacity of the battery");
        helper.assertValueEqual(battery.getStore().getCapacity(), capacity, "capacity of the store");
        helper.assertValueEqual(manager().getMeta(battery.getStoreId()).capacity(), capacity, "capacity of the store meta");
    }

    static int playerSlotIndex(ContainerIngredientBattery container, FakePlayer player, int inventorySlot) {
        return container.slots.stream()
                .filter(slot -> slot.container == player.getInventory() && slot.getContainerSlot() == inventorySlot)
                .findFirst()
                .orElseThrow()
                .index;
    }

    static ContainerIngredientBattery openContainer(Player player, BlockEntityIngredientBattery battery) {
        ContainerIngredientBattery container = new ContainerIngredientBattery(0, player.getInventory(), battery);
        // Like a server player opening the container, which initializes its values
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

    static ContainerIngredientBattery openClientContainer(GameTestHelper helper, BlockEntityIngredientBattery battery, FakePlayer player) {
        BlockPos pos = battery.getBlockPos();
        RegistryFriendlyByteBuf packetBuffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        battery.getBlock().writeExtraGuiData(packetBuffer, helper.getLevel(), player, pos,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        return new ContainerIngredientBattery(0, player.getInventory(), packetBuffer);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbEmptyBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS, new ItemStack(Items.STONE, 20));
        int storeId = battery.getStoreId();
        ItemStack item = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 100);

        helper.assertValueEqual(battery.absorb(item), BatteryAbsorbResult.ABSORBED, "result");
        helper.assertTrue(item.isEmpty(), "item consumed");
        assertCapacity(helper, battery, BASE + 100);
        helper.assertValueEqual(battery.getStoreId(), storeId, "same store");
        helper.assertValueEqual(count(GameTestsBattery.itemStore(battery), new ItemStack(Items.STONE)), 20L, "contents");

        GameTestsBattery.breakBlock(helper, POS, GameType.SURVIVAL);
        helper.assertValueEqual(GameTestsBattery.singleDrop(helper, POS).get(RegistryEntries.COMPONENT_CAPACITY), BASE + 100, "capacity of the dropped item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbMergesContents(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS, new ItemStack(Items.STONE, 20));
        int storeId = battery.getStoreId();
        ItemStack item = itemBattery(100, new ItemStack(Items.STONE, 7), new ItemStack(Items.DIRT, 3));
        int sourceId = item.get(RegistryEntries.COMPONENT_STORE_ID);

        helper.assertValueEqual(battery.absorb(item), BatteryAbsorbResult.ABSORBED, "result");
        IIngredientStore<ItemStack, Integer> store = GameTestsBattery.itemStore(battery);
        helper.assertValueEqual(count(store, new ItemStack(Items.STONE)), 27L, "merged stone");
        helper.assertValueEqual(count(store, new ItemStack(Items.DIRT)), 3L, "merged dirt");
        assertCapacity(helper, battery, BASE + 100);
        helper.assertValueEqual(battery.getStoreId(), storeId, "same store");
        helper.assertValueEqual(manager().getMeta(storeId).owner(), GameTestsBattery.owner(helper, POS), "still owned by the block");
        assertDeleted(helper, sourceId);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbStack(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS);
        ItemStack items = emptyItemBatteries(3);
        helper.assertValueEqual(battery.absorb(items), BatteryAbsorbResult.ABSORBED, "result");
        helper.assertTrue(items.isEmpty(), "items consumed");
        assertCapacity(helper, battery, 4 * BASE);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbUpToMaxCapacity(GameTestHelper helper) {
        long capacity = Integer.MAX_VALUE - 5000L;
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, POS, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), capacity));
        ItemStack items = emptyItemBatteries(3);
        helper.assertValueEqual(battery.absorb(items), BatteryAbsorbResult.MAX_CAPACITY, "result");
        helper.assertValueEqual(items.getCount(), 2, "remaining items");
        assertCapacity(helper, battery, capacity + BASE);

        helper.assertValueEqual(battery.absorb(items), BatteryAbsorbResult.MAX_CAPACITY, "result when full");
        helper.assertValueEqual(items.getCount(), 2, "remaining items when full");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbRefusesContentsAboveCapacity(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS, new ItemStack(Items.STONE, (int) BASE));
        // Contents can exceed the capacity after the capacity policy changed
        ItemStack item = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), IngredientComponent.ITEMSTACK, 10,
                store -> ((IngredientStore<ItemStack, Integer>) store).restore(new ItemStack(Items.DIRT), 30));
        int sourceId = item.get(RegistryEntries.COMPONENT_STORE_ID);

        helper.assertValueEqual(battery.absorb(item), BatteryAbsorbResult.DOES_NOT_FIT, "result");
        helper.assertValueEqual(item.getCount(), 1, "item kept");
        assertCapacity(helper, battery, BASE);
        helper.assertValueEqual(count(GameTestsBattery.itemStore(battery), new ItemStack(Items.DIRT)), 0L, "nothing merged");
        helper.assertTrue(manager().get(sourceId) != null, "store of the item kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbRefusesStoreInUse(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS, new ItemStack(Items.STONE, 20));
        BlockEntityIngredientBattery other = itemBatteryBlock(helper, POS_OTHER);
        // Like a battery that is copied with pick block in creative mode
        ItemStack copy = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        battery.saveToItem(copy, helper.getLevel().registryAccess());

        helper.assertValueEqual(battery.absorb(copy.copy()), BatteryAbsorbResult.IN_USE, "own store");
        helper.assertValueEqual(other.absorb(copy.copy()), BatteryAbsorbResult.IN_USE, "store of another battery");
        assertCapacity(helper, battery, BASE);
        assertCapacity(helper, other, BASE);
        helper.assertValueEqual(count(GameTestsBattery.itemStore(battery), new ItemStack(Items.STONE)), 20L, "contents kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbRefusesInvalidItems(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS);
        helper.assertValueEqual(battery.absorb(new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get())), BatteryAbsorbResult.INVALID, "fluid battery");
        helper.assertValueEqual(battery.absorb(new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())), BatteryAbsorbResult.INVALID, "creative battery");
        helper.assertValueEqual(battery.absorb(new ItemStack(Items.STONE)), BatteryAbsorbResult.INVALID, "other item");
        assertCapacity(helper, battery, BASE);

        BlockEntityIngredientBattery creative = GameTestsBattery.place(helper, POS_OTHER, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get()));
        helper.assertValueEqual(creative.absorb(emptyItemBatteries(1)), BatteryAbsorbResult.INVALID, "into a creative battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbRefusesOtherComponent(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS);
        ItemStack fluidBattery = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get(), IngredientComponent.FLUIDSTACK, 1000,
                store -> store.insert(new FluidStack(Fluids.WATER, 100), false));
        int fluidStoreId = fluidBattery.get(RegistryEntries.COMPONENT_STORE_ID);
        ItemStack item = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 100);
        item.set(RegistryEntries.COMPONENT_STORE_ID, fluidStoreId);

        helper.assertValueEqual(battery.absorb(item), BatteryAbsorbResult.INVALID, "result");
        helper.assertValueEqual(item.getCount(), 1, "item kept");
        assertCapacity(helper, battery, BASE);
        helper.assertTrue(manager().get(fluidStoreId, IngredientComponent.FLUIDSTACK) != null, "fluid store kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbKeepsUnknownEntries(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS, new ItemStack(Items.STONE, 20));
        ItemStack item = itemBattery(100, new ItemStack(Items.STONE, 3));
        int sourceId = item.get(RegistryEntries.COMPONENT_STORE_ID);
        PersistedStore<ItemStack, Integer> withUnknown = addUnknownEntry(helper, sourceId);

        helper.assertValueEqual(battery.absorb(item), BatteryAbsorbResult.ABSORBED, "result");
        StoreSavedData target = helper.getLevel().getServer().overworld().getDataStorage().get(StoreSavedData.FACTORY, StoreManager.getName(battery.getStoreId()));
        helper.assertValueEqual(target.getData().unknownEntries(), withUnknown.unknownEntries(), "unknown entries are kept");
        helper.assertTrue(target.getData().store() == battery.getStore(), "saves the store of the battery");
        helper.assertValueEqual(count(GameTestsBattery.itemStore(battery), new ItemStack(Items.STONE)), 23L, "known entries");
        assertDeleted(helper, sourceId);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testMergeIntoRequiresTarget(GameTestHelper helper) {
        int missingStoreId = manager().create(IngredientComponent.ITEMSTACK, 10);
        manager().delete(missingStoreId);
        int fluidStoreId = manager().create(IngredientComponent.FLUIDSTACK, 1000);
        int sourceId = itemBattery(100, new ItemStack(Items.STONE, 3)).get(RegistryEntries.COMPONENT_STORE_ID);

        for (int targetId : new int[]{missingStoreId, fluidStoreId}) {
            try {
                manager().mergeInto(targetId, IntList.of(sourceId), IngredientComponent.ITEMSTACK, 200);
                helper.fail("merged into store " + targetId);
            } catch (IllegalArgumentException e) {
                // Expected
            }
        }
        helper.assertValueEqual(count(manager().get(sourceId, IngredientComponent.ITEMSTACK), new ItemStack(Items.STONE)), 3L, "source kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbPendingBattery(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS, new ItemStack(Items.STONE, 1));
        ItemStack inputA = itemBattery(100, new ItemStack(Items.STONE, 2));
        ItemStack inputB = itemBattery(100, new ItemStack(Items.DIRT, 4));
        // Like the result of a crafter that does not post-process its results
        ItemStack pending = craft(helper, inputA, inputB);
        helper.assertTrue(pending.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS), "pending battery");

        helper.assertValueEqual(battery.absorb(pending), BatteryAbsorbResult.ABSORBED, "result");
        IIngredientStore<ItemStack, Integer> store = GameTestsBattery.itemStore(battery);
        helper.assertValueEqual(count(store, new ItemStack(Items.STONE)), 3L, "merged stone");
        helper.assertValueEqual(count(store, new ItemStack(Items.DIRT)), 4L, "merged dirt");
        assertCapacity(helper, battery, BASE + 200);
        assertDeleted(helper, inputA.get(RegistryEntries.COMPONENT_STORE_ID));
        assertDeleted(helper, inputB.get(RegistryEntries.COMPONENT_STORE_ID));
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbVisibleInNetwork(GameTestHelper helper) {
        BlockPos cable = POS;
        BlockPos pos = cable.east();
        GameTestsBatteryNetwork.cable(helper, cable);
        BlockEntityIngredientBattery battery = GameTestsBatteryNetwork.battery(helper, pos, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(GameTestsBatteryNetwork.hasPosition(helper, cable, IngredientComponent.ITEMSTACK, pos), "battery in the network"))
                .thenExecute(() -> helper.assertValueEqual(battery.absorb(itemBattery(100, new ItemStack(Items.STONE, 7))), BatteryAbsorbResult.ABSORBED, "result"))
                .thenWaitUntil(() -> helper.assertValueEqual(GameTestsBatteryNetwork.itemsInChannel(helper, cable, new ItemStack(Items.STONE)), 7L, "stone in the network"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testMaxCapacityFromRecipes(GameTestHelper helper) {
        OptionalLong max = OptionalLong.of(Integer.MAX_VALUE);
        helper.assertValueEqual(RecipeBatteryCombination.getMaxCapacity(helper.getLevel(), emptyItemBatteries(1)), max, "item battery");
        helper.assertValueEqual(RecipeBatteryCombination.getMaxCapacity(helper.getLevel(), new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get())), max, "fluid battery");
        helper.assertValueEqual(RecipeBatteryCombination.getMaxCapacity(helper.getLevel(), new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())), OptionalLong.empty(), "creative battery");
        helper.assertValueEqual(RecipeBatteryCombination.getMaxCapacity(helper.getLevel(), new ItemStack(Items.STONE)), OptionalLong.empty(), "other item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbSlotAbsorbs(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS);
        ContainerIngredientBattery container = openContainer(GameTestsBattery.player(helper, GameType.SURVIVAL), battery);

        container.getAbsorbSlot().set(itemBattery(100, new ItemStack(Items.STONE, 5)));
        container.broadcastChanges();
        helper.assertTrue(!container.getAbsorbSlot().hasItem(), "slot emptied");
        helper.assertTrue(container.getAbsorbResult() == null, "no result shown");
        helper.assertValueEqual(container.getCapacity(), BASE + 100, "capacity shown");
        helper.assertValueEqual(count(GameTestsBattery.itemStore(battery), new ItemStack(Items.STONE)), 5L, "merged stone");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbSlotShiftClick(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS);
        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().setItem(0, emptyItemBatteries(2));
        ContainerIngredientBattery container = openContainer(player, battery);

        container.quickMoveStack(player, playerSlotIndex(container, player, 0));
        helper.assertTrue(player.getInventory().getItem(0).isEmpty(), "items moved");
        helper.assertTrue(!container.getAbsorbSlot().hasItem(), "slot emptied");
        assertCapacity(helper, battery, 3 * BASE);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbSlotKeepsRefusedItems(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBatteryBlock(helper, POS, new ItemStack(Items.STONE, (int) BASE));
        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        player.getInventory().clearContent();
        ContainerIngredientBattery container = openContainer(player, battery);
        ItemStack item = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), IngredientComponent.ITEMSTACK, 10,
                store -> ((IngredientStore<ItemStack, Integer>) store).restore(new ItemStack(Items.DIRT), 30));

        container.getAbsorbSlot().set(item.copy());
        container.broadcastChanges();
        helper.assertTrue(container.getAbsorbSlot().hasItem(), "item kept in the slot");
        helper.assertValueEqual(container.getAbsorbResult(), BatteryAbsorbResult.DOES_NOT_FIT, "result shown");

        container.removed(player);
        helper.assertTrue(ItemStack.matches(player.getInventory().getItem(0), item), "item returned to the player");
        helper.assertTrue(!container.getAbsorbSlot().hasItem(), "slot emptied when closed");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbSlotAcceptsSameType(GameTestHelper helper) {
        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        ContainerIngredientBattery container = openClientContainer(helper, itemBatteryBlock(helper, POS), player);
        helper.assertTrue(container.getBlock() == RegistryEntries.BLOCK_ITEM_BATTERY.get(), "block of the client menu");
        helper.assertTrue(container.getAbsorbSlot().isActive(), "slot active");
        helper.assertTrue(container.getAbsorbSlot().mayPlace(emptyItemBatteries(1)), "item battery");
        helper.assertFalse(container.getAbsorbSlot().mayPlace(new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get())), "fluid battery");
        helper.assertFalse(container.getAbsorbSlot().mayPlace(new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())), "creative battery");
        helper.assertFalse(container.getAbsorbSlot().mayPlace(new ItemStack(Items.STONE)), "other item");

        BlockEntityIngredientBattery creative = GameTestsBattery.place(helper, POS_OTHER, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get()));
        ContainerIngredientBattery creativeContainer = openClientContainer(helper, creative, player);
        helper.assertTrue(creativeContainer.getBlock() instanceof BlockIngredientBattery block && block.isCreative(), "creative block of the client menu");
        helper.assertFalse(creativeContainer.getAbsorbSlot().isActive(), "no slot for creative batteries");
        helper.assertFalse(creativeContainer.getAbsorbSlot().mayPlace(new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())), "creative battery");
        helper.succeed();
    }

}
