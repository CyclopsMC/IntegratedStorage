package org.cyclops.integratedstorage.gametest;

import com.google.common.collect.Lists;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.Change;
import org.cyclops.integratedstorage.core.store.CreativeIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import java.util.List;

/**
 * Tests {@link IngredientStore} with the real item and fluid components.
 * @author rubensworks
 */
public class GameTestsIngredientStore {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";

    private static ItemStack named(Item item, String name, int count) {
        ItemStack stack = new ItemStack(item, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private static void assertStack(GameTestHelper helper, ItemStack actual, ItemStack expected) {
        helper.assertTrue(ItemStack.matches(actual, expected), "Expected " + expected + " but got " + actual);
    }

    private static void assertFluid(GameTestHelper helper, FluidStack actual, FluidStack expected) {
        helper.assertTrue(FluidStack.matches(actual, expected), "Expected " + expected + " but got " + actual);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreMergesSameItem(GameTestHelper helper) {
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, 4096);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 5), false);

        helper.assertValueEqual(store.getTypeCount(), 1, "type count");
        helper.assertValueEqual(store.getUsed(), 15L, "used");
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.EXACT), 15L, "quantity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreSeparatesDataComponents(GameTestHelper helper) {
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, 4096);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store, named(Items.STONE, "a", 5), false);
        GameTestsBattery.insert(store, named(Items.STONE, "b", 3), false);
        GameTestsBattery.insert(store, named(Items.STONE, "a", 2), false);

        helper.assertValueEqual(store.getTypeCount(), 3, "type count");
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM | ItemMatch.DATA), 10L, "plain quantity");
        helper.assertValueEqual(store.getQuantity(named(Items.STONE, "a", 1), ItemMatch.ITEM | ItemMatch.DATA), 7L, "named quantity");
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM), 20L, "item quantity");

        assertStack(helper, GameTestsBattery.extract(store, named(Items.STONE, "b", 1), ItemMatch.EXACT, 3, false), named(Items.STONE, "b", 3));
        ItemStack first = GameTestsBattery.extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM, 64, false);
        ItemStack second = GameTestsBattery.extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM, 64, false);
        ItemStack plain = new ItemStack(Items.STONE, 10);
        ItemStack named = named(Items.STONE, "a", 7);
        helper.assertTrue(ItemStack.matches(first, plain) && ItemStack.matches(second, named)
                || ItemStack.matches(first, named) && ItemStack.matches(second, plain), "Extracted " + first + " and " + second);
        helper.assertValueEqual(store.getTypeCount(), 0, "type count after extraction");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreSlots(GameTestHelper helper) {
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, 4096);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store, named(Items.STONE, "a", 100), false);
        GameTestsBattery.insert(store, new ItemStack(Items.DIRT, 3), false);
        assertStack(helper, store.getSlotPrototype(1), named(Items.STONE, "a", 1));
        helper.assertValueEqual(store.getSlotQuantity(1), 100L, "quantity above stack size");

        // Removing a type moves the last one into its slot
        GameTestsBattery.extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM | ItemMatch.DATA, 10, false);
        helper.assertValueEqual(store.getTypeCount(), 2, "type count");
        assertStack(helper, store.getSlotPrototype(0), new ItemStack(Items.DIRT));
        assertStack(helper, store.getSlotPrototype(1), named(Items.STONE, "a", 1));

        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 1), false);
        assertStack(helper, store.getSlotPrototype(2), new ItemStack(Items.STONE));
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreCapacityAndLargeCounts(GameTestHelper helper) {
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, 4096);
        for (int i = 0; i < 70; i++) {
            GameTestsBattery.insert(store, new ItemStack(Items.COBBLESTONE, 64), false);
        }
        helper.assertValueEqual(store.getUsed(), 4096L, "used");

        // Counts are not limited to the max stack size
        assertStack(helper, GameTestsBattery.extract(store, new ItemStack(Items.COBBLESTONE), ItemMatch.ITEM, 1000, true), new ItemStack(Items.COBBLESTONE, 1000));
        assertStack(helper, GameTestsBattery.insert(store, new ItemStack(Items.DIRT, 1), false), new ItemStack(Items.DIRT, 1));
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreIndexesByItem(GameTestHelper helper) {
        int[] visits = { 0 };
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, Long.MAX_VALUE) {
            @Override
            protected boolean matchesEntry(ItemStack prototype, ItemStack storedPrototype, Integer matchCondition) {
                visits[0]++;
                return super.matchesEntry(prototype, storedPrototype, matchCondition);
            }
        };
        List<Item> items = Lists.newArrayList();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item != Items.AIR && items.size() < 50) {
                items.add(item);
            }
        }
        for (int variant = 0; variant < 20; variant++) {
            for (Item item : items) {
                GameTestsBattery.insert(store, named(item, "v" + variant, 1), false);
            }
        }
        helper.assertValueEqual(store.getTypeCount(), 1000, "type count");

        Item item = items.get(30);
        helper.assertValueEqual(store.getQuantity(new ItemStack(item), ItemMatch.ITEM), 20L, "item quantity");
        helper.assertValueEqual(visits[0], 20, "visits for quantity");

        visits[0] = 0;
        assertStack(helper, GameTestsBattery.extract(store, new ItemStack(item), ItemMatch.ITEM, 1, false), named(item, "v0", 1));
        helper.assertValueEqual(visits[0], 1, "visits for extraction");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreChangeEvents(GameTestHelper helper) {
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, 4096);
        List<String> events = Lists.newArrayList();
        store.addChangeListener((change, instances) -> {
            for (ItemStack instance : instances) {
                events.add(change + " " + instance.getCount() + " " + BuiltInRegistries.ITEM.getKey(instance.getItem()));
            }
        });

        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM, 4, false);
        store.beginBatch();
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 3), false);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 3), false);
        store.endBatch();

        helper.assertValueEqual(events, List.of(
                Change.ADDITION + " 10 minecraft:stone",
                Change.DELETION + " 4 minecraft:stone",
                Change.ADDITION + " 6 minecraft:stone"
        ), "events");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidStore(GameTestHelper helper) {
        IngredientStore<FluidStack, Integer> store = new IngredientStore<>(IngredientComponent.FLUIDSTACK, 16000);
        GameTestsBattery.insert(store, new FluidStack(Fluids.WATER, 1000), false);
        GameTestsBattery.insert(store, new FluidStack(Fluids.WATER, 500), false);
        FluidStack namedWater = new FluidStack(Fluids.WATER, 2000);
        namedWater.set(DataComponents.CUSTOM_NAME, Component.literal("a"));
        GameTestsBattery.insert(store, namedWater, false);
        FluidStack remainder = GameTestsBattery.insert(store, new FluidStack(Fluids.LAVA, 13000), false);

        helper.assertValueEqual(store.getTypeCount(), 3, "type count");
        helper.assertValueEqual(store.getUsed(), 16000L, "used");
        assertFluid(helper, remainder, new FluidStack(Fluids.LAVA, 500));
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID), 3500L, "water quantity");
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID | FluidMatch.DATA), 1500L, "plain water quantity");

        assertFluid(helper, GameTestsBattery.extract(store, new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID | FluidMatch.DATA, 700, false), new FluidStack(Fluids.WATER, 700));
        assertFluid(helper, GameTestsBattery.extract(store, new FluidStack(Fluids.WATER, 1), FluidMatch.EXACT, 1000, false), FluidStack.EMPTY);
        assertFluid(helper, GameTestsBattery.extract(store, new FluidStack(Fluids.LAVA, 1), FluidMatch.FLUID, 20000, false), new FluidStack(Fluids.LAVA, 12500));
        helper.assertValueEqual(store.getUsed(), 2800L, "used after extraction");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreDoesNotRetainInsertedStacks(GameTestHelper helper) {
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, 4096);
        ItemStack inserted = new ItemStack(Items.STONE, 1);
        GameTestsBattery.insert(store, inserted, false);
        inserted.set(DataComponents.CUSTOM_NAME, Component.literal("a"));
        inserted.shrink(1);

        assertStack(helper, store.getSlotPrototype(0), new ItemStack(Items.STONE));
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.EXACT), 1L, "quantity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreExtractsCopies(GameTestHelper helper) {
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, 4096);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 3), false);

        // Hoppers take single items and modify them afterwards
        GameTestsBattery.extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM, 1, true).shrink(1);
        GameTestsBattery.extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM, 1, false).shrink(1);
        GameTestsBattery.extract(store, 1, false).grow(10);

        assertStack(helper, store.getSlotPrototype(0), new ItemStack(Items.STONE));
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.EXACT), 1L, "quantity");
        assertStack(helper, GameTestsBattery.extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM | ItemMatch.DATA, 64, false), new ItemStack(Items.STONE));
        helper.assertValueEqual(store.getTypeCount(), 0, "type count");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidStoreDoesNotShareStacks(GameTestHelper helper) {
        IngredientStore<FluidStack, Integer> store = new IngredientStore<>(IngredientComponent.FLUIDSTACK, 16000);
        FluidStack inserted = new FluidStack(Fluids.WATER, 1);
        GameTestsBattery.insert(store, inserted, false);
        inserted.shrink(1);
        GameTestsBattery.insert(store, new FluidStack(Fluids.WATER, 1), false);
        GameTestsBattery.extract(store, new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID, 1, false).shrink(1);

        assertFluid(helper, store.getSlotPrototype(0), new FluidStack(Fluids.WATER, 1));
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID), 1L, "quantity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeItemStoreExtractsCopies(GameTestHelper helper) {
        CreativeIngredientStore<ItemStack, Integer> store = new CreativeIngredientStore<>(new IngredientStore<>(IngredientComponent.ITEMSTACK, Long.MAX_VALUE));
        ItemStack added = new ItemStack(Items.STONE, 1);
        store.add(added);
        added.shrink(1);
        GameTestsBattery.extract(store, 1, false).shrink(1);
        GameTestsBattery.extract(store, new ItemStack(Items.STONE), ItemMatch.ITEM, 1, false).shrink(1);

        assertStack(helper, store.getSlotPrototype(0), new ItemStack(Items.STONE));
        assertStack(helper, GameTestsBattery.extract(store, 1, false), new ItemStack(Items.STONE));
        helper.succeed();
    }

}
