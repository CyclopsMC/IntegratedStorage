package org.cyclops.integratedstorage.gametest;

import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypeRegistry;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.persist.PersistedStore;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.persist.StoreSavedData;
import org.cyclops.integratedstorage.core.persist.StoreSerializer;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.TEMPLATE_EMPTY;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.manager;

/**
 * Tests combining batteries by crafting.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryCombination {

    private static final BlockPos POS_A = new BlockPos(2, 1, 2);
    private static final BlockPos POS_B = new BlockPos(6, 1, 6);

    static ItemStack batteryItem(ItemLike battery) {
        return new ItemStack(battery);
    }

    static ItemStack batteryItem(ItemLike battery, long capacity) {
        ItemStack itemStack = new ItemStack(battery);
        itemStack.set(RegistryEntries.COMPONENT_CAPACITY, capacity);
        return itemStack;
    }

    /**
     * @return An item like the drop of a broken battery with the given contents.
     */
    static <T, M> ItemStack batteryItem(ItemLike battery, IngredientComponent<T, M> component, long capacity, Consumer<IIngredientStore<T, M>> filler) {
        int storeId = manager().create(component, capacity);
        manager().releaseToItem(storeId);
        IIngredientStore<T, M> store = manager().get(storeId, component);
        filler.accept(store);
        ItemStack itemStack = batteryItem(battery, capacity);
        itemStack.set(RegistryEntries.COMPONENT_STORE_ID, storeId);
        itemStack.set(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.of(BatteryTypeRegistry.getInstance().getBatteryType(store.getComponent()), store));
        return itemStack;
    }

    static ItemStack itemBattery(long capacity, ItemStack... contents) {
        return batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), IngredientComponent.ITEMSTACK, capacity, store -> {
            for (ItemStack content : contents) {
                store.insert(content, false);
            }
        });
    }

    static CraftingInput grid(ItemStack... items) {
        List<ItemStack> list = new ArrayList<>(Arrays.asList(items));
        while (list.size() < 9) {
            list.add(ItemStack.EMPTY);
        }
        return CraftingInput.of(3, 3, list);
    }

    /**
     * @return The result of crafting the given items, or the empty item if no recipe matches.
     */
    static ItemStack craft(GameTestHelper helper, ItemStack... items) {
        CraftingInput input = grid(items);
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    static long count(IIngredientStore<ItemStack, Integer> store, ItemStack prototype) {
        return store.getQuantity(prototype, ItemMatch.ITEM);
    }

    static void assertDeleted(GameTestHelper helper, int storeId) {
        helper.assertTrue(manager().getMeta(storeId) == null && manager().get(storeId) == null, "store " + storeId + " deleted");
    }

    /**
     * Replace an unused item store by a saved store with an extra entry of a removed mod.
     * @return The saved store, with one unknown entry.
     */
    @SuppressWarnings("unchecked")
    static PersistedStore<ItemStack, Integer> addUnknownEntry(GameTestHelper helper, int storeId) {
        StoreSerializer<ItemStack, Integer> serializer = new StoreSerializer<>(IngredientComponent.ITEMSTACK);
        CompoundTag tag = serializer.serialize(helper.getLevel().registryAccess(), new PersistedStore<>(
                (IngredientStore<ItemStack, Integer>) manager().get(storeId, IngredientComponent.ITEMSTACK), List.of()));
        CompoundTag missingItem = new CompoundTag();
        missingItem.putString("id", "missingmod:thing");
        missingItem.putInt("count", 1);
        tag.getList(StoreSerializer.KEY_PALETTE, CompoundTag.TAG_COMPOUND).add(missingItem);
        long[] counts = tag.getLongArray(StoreSerializer.KEY_COUNTS);
        counts = Arrays.copyOf(counts, counts.length + 1);
        counts[counts.length - 1] = 5;
        tag.putLongArray(StoreSerializer.KEY_COUNTS, counts);
        PersistedStore<ItemStack, Integer> withUnknown = serializer.deserialize(helper.getLevel().registryAccess(), tag, GeneralConfig.getCapacityPolicy(IngredientComponent.ITEMSTACK));
        helper.assertValueEqual(withUnknown.unknownEntries().size(), 1, "unknown entry");
        helper.assertTrue(manager().unloadIfUnused(storeId), "unloaded");
        helper.getLevel().getServer().overworld().getDataStorage().set(StoreManager.getName(storeId), new StoreSavedData(withUnknown));
        return withUnknown;
    }

    static IIngredientStore<ItemStack, Integer> itemStore(GameTestHelper helper, ItemStack itemStack) {
        Integer storeId = itemStack.get(RegistryEntries.COMPONENT_STORE_ID);
        helper.assertTrue(storeId != null, "item has a store");
        IIngredientStore<ItemStack, Integer> store = manager().get(storeId, IngredientComponent.ITEMSTACK);
        helper.assertTrue(store != null, "store exists");
        return store;
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineEmptySumsCapacity(GameTestHelper helper) {
        ItemStack output = craft(helper, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get()), batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 100));
        helper.assertTrue(output.is(RegistryEntries.BLOCK_ITEM_BATTERY.get().asItem()), "item battery");
        helper.assertValueEqual(output.getCount(), 1, "count");
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_CAPACITY), GeneralConfig.itemBatteryCapacity + 100L, "summed capacity");
        helper.assertFalse(output.has(RegistryEntries.COMPONENT_STORE_ID), "no store");
        helper.assertFalse(output.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS), "no pending stores");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineMergesContentsOnCraft(GameTestHelper helper) {
        ItemStack inputA = itemBattery(100, new ItemStack(Items.STONE, 7));
        ItemStack inputB = itemBattery(50, new ItemStack(Items.STONE, 5), new ItemStack(Items.DIRT, 3));
        int storeA = inputA.get(RegistryEntries.COMPONENT_STORE_ID);
        int storeB = inputB.get(RegistryEntries.COMPONENT_STORE_ID);

        ItemStack output = craft(helper, inputA, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 10), inputB);
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_CAPACITY), 160L, "summed capacity");
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_PENDING_STORE_IDS), List.of(storeA, storeB), "pending stores");
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), GameTestsContentSummary.summary(15, 3, BatteryTypes.ITEM,
                GameTestsContentSummary.item(new ItemStack(Items.STONE), 12), GameTestsContentSummary.item(new ItemStack(Items.DIRT), 3)), "estimated summary");
        helper.assertTrue(manager().get(storeA) != null && manager().get(storeB) != null, "determining the output keeps the input stores");

        // Like the crafter block
        output.onCraftedBySystem(helper.getLevel());
        helper.assertFalse(output.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS), "no pending stores after crafting");
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, output);
        helper.assertValueEqual(count(store, new ItemStack(Items.STONE)), 12L, "merged stone");
        helper.assertValueEqual(count(store, new ItemStack(Items.DIRT)), 3L, "merged dirt");
        helper.assertValueEqual(store.getCapacity(), 160L, "capacity of the merged store");
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), ContentSummary.of(BatteryTypeRegistry.getInstance().getBatteryType(store.getComponent()), store), "content summary");
        helper.assertValueEqual(manager().getMeta(output.get(RegistryEntries.COMPONENT_STORE_ID)).owner(), StoreOwner.ITEM, "merged store is held by the item");
        assertDeleted(helper, storeA);
        assertDeleted(helper, storeB);

        // Crafting results can be post-processed more than once
        int storeId = output.get(RegistryEntries.COMPONENT_STORE_ID);
        output.onCraftedBySystem(helper.getLevel());
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_STORE_ID), storeId, "same store after post-processing again");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineInCraftingTable(GameTestHelper helper) {
        BlockEntityIngredientBattery batteryA = GameTestsBattery.place(helper, POS_A, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.itemStore(batteryA).insert(new ItemStack(Items.STONE, 20), false);
        BlockEntityIngredientBattery batteryB = GameTestsBattery.place(helper, POS_B, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.itemStore(batteryB).insert(new ItemStack(Items.DIRT, 30), false);
        GameTestsBattery.breakBlock(helper, POS_A, GameType.SURVIVAL);
        GameTestsBattery.breakBlock(helper, POS_B, GameType.SURVIVAL);
        ItemStack inputA = GameTestsBattery.singleDrop(helper, POS_A);
        ItemStack inputB = GameTestsBattery.singleDrop(helper, POS_B);
        int storeA = inputA.get(RegistryEntries.COMPONENT_STORE_ID);
        int storeB = inputB.get(RegistryEntries.COMPONENT_STORE_ID);

        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        player.getInventory().clearContent();
        CraftingMenu menu = new CraftingMenu(0, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(POS_A)));
        menu.getSlot(1).set(inputA);
        menu.getSlot(5).set(inputB);
        helper.assertValueEqual(menu.getSlot(0).getItem().get(RegistryEntries.COMPONENT_PENDING_STORE_IDS), List.of(storeA, storeB), "pending stores in the result slot");

        // Shift-clicking the result post-processes it twice
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(menu.getSlot(1).getItem().isEmpty() && menu.getSlot(5).getItem().isEmpty(), "inputs consumed");
        List<ItemStack> crafted = player.getInventory().items.stream().filter(itemStack -> !itemStack.isEmpty()).toList();
        helper.assertValueEqual(crafted.size(), 1, "one crafted battery");
        ItemStack output = crafted.getFirst();
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_CAPACITY), 2L * GeneralConfig.itemBatteryCapacity, "summed capacity");
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, output);
        helper.assertValueEqual(count(store, new ItemStack(Items.STONE)), 20L, "merged stone");
        helper.assertValueEqual(count(store, new ItemStack(Items.DIRT)), 30L, "merged dirt");
        assertDeleted(helper, storeA);
        assertDeleted(helper, storeB);

        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, POS_A, output);
        helper.assertValueEqual(placed.getCapacity(), 2L * GeneralConfig.itemBatteryCapacity, "capacity of the placed battery");
        helper.assertValueEqual(count(GameTestsBattery.itemStore(placed), new ItemStack(Items.DIRT)), 30L, "contents of the placed battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineFluidBatteries(GameTestHelper helper) {
        ItemStack inputA = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get(), IngredientComponent.FLUIDSTACK, 2000,
                store -> store.insert(new FluidStack(Fluids.WATER, 1000), false));
        ItemStack inputB = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get(), IngredientComponent.FLUIDSTACK, 3000, store -> {
            store.insert(new FluidStack(Fluids.WATER, 500), false);
            store.insert(new FluidStack(Fluids.LAVA, 300), false);
        });
        ItemStack output = craft(helper, inputA, inputB);
        helper.assertTrue(output.is(RegistryEntries.BLOCK_FLUID_BATTERY.get().asItem()), "fluid battery");
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_CAPACITY), 5000L, "summed capacity");
        output.onCraftedBySystem(helper.getLevel());
        IIngredientStore<FluidStack, Integer> store = manager().get(output.get(RegistryEntries.COMPONENT_STORE_ID), IngredientComponent.FLUIDSTACK);
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID), 1500L, "merged water");
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.LAVA, 1), FluidMatch.FLUID), 300L, "merged lava");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineInvalidInputs(GameTestHelper helper) {
        ItemStack item = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.assertTrue(craft(helper, item).isEmpty(), "a single battery");
        helper.assertTrue(craft(helper, item, batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get())).isEmpty(), "different battery types");
        helper.assertTrue(craft(helper, item, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())).isEmpty(), "a creative battery");
        helper.assertTrue(craft(helper, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get()), batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())).isEmpty(), "creative batteries");
        helper.assertTrue(craft(helper, item, new ItemStack(Items.STONE)).isEmpty(), "another item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineMaxCapacity(GameTestHelper helper) {
        ItemStack item = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), Integer.MAX_VALUE - 10L);
        helper.assertValueEqual(craft(helper, item, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 10)).get(RegistryEntries.COMPONENT_CAPACITY),
                (long) Integer.MAX_VALUE, "maximum capacity");
        helper.assertTrue(craft(helper, item, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 11)).isEmpty(), "above the maximum capacity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineRefusesStoreHeldByBlock(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, POS_A, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.itemStore(battery).insert(new ItemStack(Items.STONE, 20), false);

        // Like a battery that is copied with pick block in creative mode
        ItemStack copy = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        battery.saveToItem(copy, helper.getLevel().registryAccess());
        helper.assertTrue(craft(helper, copy, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get())).isEmpty(), "store held by a block");
        helper.assertValueEqual(count(GameTestsBattery.itemStore(battery), new ItemStack(Items.STONE)), 20L, "contents of the placed battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineRefusesDuplicateStores(GameTestHelper helper) {
        ItemStack item = itemBattery(100, new ItemStack(Items.STONE, 7));
        helper.assertTrue(craft(helper, item, item.copy()).isEmpty(), "same store twice");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineRefusesOtherComponentStore(GameTestHelper helper) {
        ItemStack fluidBattery = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get(), IngredientComponent.FLUIDSTACK, 1000,
                store -> store.insert(new FluidStack(Fluids.WATER, 100), false));
        ItemStack item = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 100);
        item.set(RegistryEntries.COMPONENT_STORE_ID, fluidBattery.get(RegistryEntries.COMPONENT_STORE_ID));
        helper.assertTrue(craft(helper, item, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get())).isEmpty(), "item battery with a fluid store");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineRefusesContentsAboveCapacity(GameTestHelper helper) {
        // Contents can exceed the capacity after the capacity policy changed
        ItemStack item = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), IngredientComponent.ITEMSTACK, 10,
                store -> ((IngredientStore<ItemStack, Integer>) store).restore(new ItemStack(Items.STONE), 30));
        helper.assertTrue(craft(helper, item, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 19)).isEmpty(), "contents do not fit");
        helper.assertFalse(craft(helper, item, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), 20)).isEmpty(), "contents fit");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCanMergeCountsSharedTypesOnce(GameTestHelper helper) {
        int overhead = GeneralConfig.itemBatteryTypeOverhead;
        GeneralConfig.itemBatteryTypeOverhead = 100;
        try {
            ItemStack inputA = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), IngredientComponent.ITEMSTACK, 10,
                    store -> ((IngredientStore<ItemStack, Integer>) store).restore(new ItemStack(Items.STONE), 30));
            ItemStack inputB = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get(), IngredientComponent.ITEMSTACK, 200,
                    store -> store.insert(new ItemStack(Items.STONE, 10), false));
            IntList storeIds = IntList.of(inputA.get(RegistryEntries.COMPONENT_STORE_ID), inputB.get(RegistryEntries.COMPONENT_STORE_ID));
            // The separate stores use 2 * 100 + 40, the merged store uses 100 + 40
            helper.assertTrue(manager().canMerge(storeIds, IngredientComponent.ITEMSTACK, 140), "merged contents fit");
            helper.assertFalse(manager().canMerge(storeIds, IngredientComponent.ITEMSTACK, 139), "merged contents do not fit");
        } finally {
            GeneralConfig.itemBatteryTypeOverhead = overhead;
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombineKeepsSharedSettings(GameTestHelper helper) {
        ItemStack inputA = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        inputA.set(RegistryEntries.COMPONENT_PRIORITY, 3);
        inputA.set(RegistryEntries.COMPONENT_CHANNEL, 1);
        ItemStack inputB = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        inputB.set(RegistryEntries.COMPONENT_PRIORITY, 3);
        inputB.set(RegistryEntries.COMPONENT_CHANNEL, 2);
        ItemStack output = craft(helper, inputA, inputB);
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_PRIORITY), 3, "shared priority");
        helper.assertFalse(output.has(RegistryEntries.COMPONENT_CHANNEL), "different channels are not kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombinePendingBatteries(GameTestHelper helper) {
        ItemStack inputA = itemBattery(100, new ItemStack(Items.STONE, 1));
        ItemStack inputB = itemBattery(100, new ItemStack(Items.STONE, 2));
        ItemStack inputC = itemBattery(100, new ItemStack(Items.STONE, 4));
        // Like the result of a crafter that does not post-process its results
        ItemStack pending = craft(helper, inputA, inputB);
        ItemStack output = craft(helper, pending, inputC);
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_PENDING_STORE_IDS), List.of(
                inputA.get(RegistryEntries.COMPONENT_STORE_ID), inputB.get(RegistryEntries.COMPONENT_STORE_ID), inputC.get(RegistryEntries.COMPONENT_STORE_ID)), "pending stores");
        helper.assertValueEqual(output.get(RegistryEntries.COMPONENT_CAPACITY), 300L, "summed capacity");
        output.onCraftedBySystem(helper.getLevel());
        helper.assertValueEqual(count(itemStore(helper, output), new ItemStack(Items.STONE)), 7L, "merged stone");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlacePendingBattery(GameTestHelper helper) {
        ItemStack inputA = itemBattery(100, new ItemStack(Items.STONE, 7));
        ItemStack inputB = itemBattery(100, new ItemStack(Items.DIRT, 3));
        ItemStack output = craft(helper, inputA, inputB);
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, POS_A, output);
        IIngredientStore<ItemStack, Integer> store = GameTestsBattery.itemStore(battery);
        helper.assertValueEqual(battery.getCapacity(), 200L, "capacity");
        helper.assertValueEqual(count(store, new ItemStack(Items.STONE)), 7L, "merged stone");
        helper.assertValueEqual(count(store, new ItemStack(Items.DIRT)), 3L, "merged dirt");
        helper.assertValueEqual(manager().getMeta(battery.getStoreId()).owner(), GameTestsBattery.owner(helper, POS_A), "owned by the block");
        assertDeleted(helper, inputA.get(RegistryEntries.COMPONENT_STORE_ID));
        assertDeleted(helper, inputB.get(RegistryEntries.COMPONENT_STORE_ID));
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    @SuppressWarnings("unchecked")
    public void testPendingBatteryCanNotBeStored(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, POS_A, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        ItemStack pending = craft(helper, itemBattery(100, new ItemStack(Items.STONE, 1)), batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        helper.assertTrue(pending.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS), "pending battery");
        IIngredientComponentStorage<ItemStack, Integer> storage = (IIngredientComponentStorage<ItemStack, Integer>) battery.getIngredientStorage();
        helper.assertValueEqual(storage.insert(pending, false).getCount(), 1, "pending battery is refused");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testMergeSkipsUnmergeableStores(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, POS_A, batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.itemStore(battery).insert(new ItemStack(Items.DIRT, 5), false);
        int blockStore = battery.getStoreId();
        int fluidStore = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get(), IngredientComponent.FLUIDSTACK, 1000,
                store -> store.insert(new FluidStack(Fluids.WATER, 100), false)).get(RegistryEntries.COMPONENT_STORE_ID);
        int missingStore = manager().create(IngredientComponent.ITEMSTACK, 10);
        manager().delete(missingStore);
        int itemStore = itemBattery(100, new ItemStack(Items.STONE, 7)).get(RegistryEntries.COMPONENT_STORE_ID);

        int mergedId = manager().merge(IntList.of(blockStore, fluidStore, missingStore, itemStore, itemStore), IngredientComponent.ITEMSTACK, 100);
        IIngredientStore<ItemStack, Integer> merged = manager().get(mergedId, IngredientComponent.ITEMSTACK);
        helper.assertValueEqual(count(merged, new ItemStack(Items.STONE)), 7L, "stone merged once");
        helper.assertValueEqual(count(merged, new ItemStack(Items.DIRT)), 0L, "store of the block is not merged");
        helper.assertValueEqual(merged.getTypeCount(), 1, "type count");
        helper.assertValueEqual(count(GameTestsBattery.itemStore(battery), new ItemStack(Items.DIRT)), 5L, "store of the block is kept");
        helper.assertTrue(manager().get(fluidStore, IngredientComponent.FLUIDSTACK) != null, "store of another component is kept");
        assertDeleted(helper, itemStore);

        helper.assertValueEqual(manager().merge(IntList.of(missingStore), IngredientComponent.ITEMSTACK, 100), StoreManager.NO_STORE, "nothing to merge");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    @SuppressWarnings("unchecked")
    public void testMergeKeepsUnknownEntries(GameTestHelper helper) {
        int storeId = manager().create(IngredientComponent.ITEMSTACK, 100);
        manager().releaseToItem(storeId);
        manager().get(storeId, IngredientComponent.ITEMSTACK).insert(new ItemStack(Items.STONE, 3), false);
        PersistedStore<ItemStack, Integer> withUnknown = addUnknownEntry(helper, storeId);

        int mergedId = manager().merge(IntList.of(storeId), IngredientComponent.ITEMSTACK, 100);
        StoreSavedData merged = helper.getLevel().getServer().overworld().getDataStorage().get(StoreSavedData.FACTORY, StoreManager.getName(mergedId));
        helper.assertValueEqual(merged.getData().unknownEntries(), withUnknown.unknownEntries(), "unknown entries are kept");
        helper.assertValueEqual(count((IIngredientStore<ItemStack, Integer>) merged.getData().store(), new ItemStack(Items.STONE)), 3L, "known entries");
        assertDeleted(helper, storeId);
        helper.succeed();
    }

}
