package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;
import org.cyclops.cyclopscore.gametest.GameTest;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.ArrayList;
import java.util.List;

/**
 * Transactions on the stores of batteries, through their capabilities.
 * @author rubensworks
 */
public class GameTestsBatteryTransactions {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    private static final BlockPos POS = new BlockPos(2, 1, 2);

    private record Event(IIngredientComponentStorageChangeEmitter.Change change, List<ItemStack> instances) {
    }

    private static BlockEntityIngredientBattery battery(GameTestHelper helper, ItemStack... contents) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        for (ItemStack content : contents) {
            GameTestsBattery.insert(GameTestsBattery.itemStore(battery), content, false);
        }
        return battery;
    }

    private static ResourceHandler<ItemResource> itemHandler(GameTestHelper helper) {
        return helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK, helper.absolutePos(POS), Direction.UP);
    }

    private static IIngredientComponentStorage<ItemStack, Integer> storage(GameTestHelper helper) {
        BlockPos absolutePos = helper.absolutePos(POS);
        return IngredientComponent.ITEMSTACK.getBlockStorage(helper.getLevel(), absolutePos, helper.getLevel().getBlockState(absolutePos),
                helper.getLevel().getBlockEntity(absolutePos), Direction.UP);
    }

    @SuppressWarnings("unchecked")
    private static List<Event> listen(IIngredientComponentStorage<ItemStack, Integer> storage) {
        List<Event> events = new ArrayList<>();
        ((IIngredientComponentStorageChangeEmitter<ItemStack, Integer>) storage).addChangeListener((change, instances) -> {
            List<ItemStack> copies = new ArrayList<>();
            instances.forEach(instance -> copies.add(instance.copy()));
            events.add(new Event(change, copies));
        });
        return events;
    }

    private static void assertSlots(GameTestHelper helper, IIngredientStore<ItemStack, Integer> store, List<ItemStack> expected, String message) {
        List<ItemStack> actual = new ArrayList<>();
        for (int slot = 0; slot < store.getTypeCount(); slot++) {
            actual.add(store.getSlotPrototype(slot).copyWithCount((int) store.getSlotQuantity(slot)));
        }
        helper.assertTrue(actual.size() == expected.size() && ItemStack.listMatches(actual, expected), message + ": expected " + expected + ", got " + actual);
    }

    private static void assertEvent(GameTestHelper helper, Event event, IIngredientComponentStorageChangeEmitter.Change change, Item item, int count, String message) {
        helper.assertTrue(event.change() == change && event.instances().size() == 1
                        && event.instances().getFirst().is(item) && event.instances().getFirst().getCount() == count,
                message + ": expected " + change + " of " + count + " " + item + ", got " + event);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbortRestoresQuantitiesAndSlotOrder(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, new ItemStack(Items.STONE, 10), new ItemStack(Items.DIRT, 20), new ItemStack(Items.SAND, 30));
        IIngredientStore<ItemStack, Integer> store = GameTestsBattery.itemStore(battery);
        long used = store.getUsed();
        ResourceHandler<ItemResource> handler = itemHandler(helper);
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper);
        try (Transaction transaction = Transaction.openRoot()) {
            // Removing the first type moves the last type into its slot
            helper.assertValueEqual(handler.extract(1, ItemResource.of(Items.STONE), 10, transaction), 10, "extracted all stone");
            helper.assertValueEqual(storage.extract(new ItemStack(Items.DIRT, 5), ItemMatch.ITEM | ItemMatch.STACKSIZE, transaction).getCount(), 5, "extracted dirt");
            helper.assertTrue(storage.insert(new ItemStack(Items.GRAVEL, 7), transaction).isEmpty(), "inserted gravel");
            helper.assertValueEqual(handler.insert(0, ItemResource.of(Items.STONE), 3, transaction), 3, "inserted stone again");
            assertSlots(helper, store, List.of(new ItemStack(Items.SAND, 30), new ItemStack(Items.DIRT, 15), new ItemStack(Items.GRAVEL, 7), new ItemStack(Items.STONE, 3)), "slots within the transaction");
        }
        assertSlots(helper, store, List.of(new ItemStack(Items.STONE, 10), new ItemStack(Items.DIRT, 20), new ItemStack(Items.SAND, 30)), "slots after aborting");
        helper.assertValueEqual(store.getUsed(), used, "used after aborting");
        helper.assertValueEqual(handler.size(), 4, "indexes after aborting");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNestedTransactions(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, new ItemStack(Items.STONE, 10), new ItemStack(Items.DIRT, 10));
        IIngredientStore<ItemStack, Integer> store = GameTestsBattery.itemStore(battery);
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper);
        try (Transaction transaction = Transaction.openRoot()) {
            helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 5), transaction).isEmpty(), "inserted stone");
            try (Transaction nested = Transaction.open(transaction)) {
                helper.assertValueEqual(storage.extract(new ItemStack(Items.DIRT, 10), ItemMatch.ITEM | ItemMatch.STACKSIZE, nested).getCount(), 10, "extracted all dirt");
                try (Transaction inner = Transaction.open(nested)) {
                    helper.assertTrue(storage.insert(new ItemStack(Items.GRAVEL, 3), inner).isEmpty(), "inserted gravel");
                    inner.commit();
                }
                assertSlots(helper, store, List.of(new ItemStack(Items.STONE, 15), new ItemStack(Items.GRAVEL, 3)), "slots in the nested transaction");
                // Aborted, together with the committed inner transaction
            }
            assertSlots(helper, store, List.of(new ItemStack(Items.STONE, 15), new ItemStack(Items.DIRT, 10)), "slots after aborting the nested transaction");
            try (Transaction nested = Transaction.open(transaction)) {
                helper.assertTrue(storage.insert(new ItemStack(Items.SAND, 4), nested).isEmpty(), "inserted sand");
                nested.commit();
            }
            transaction.commit();
        }
        assertSlots(helper, store, List.of(new ItemStack(Items.STONE, 15), new ItemStack(Items.DIRT, 10), new ItemStack(Items.SAND, 4)), "slots after committing");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testChangesAreEmittedOnCommit(GameTestHelper helper) {
        battery(helper, new ItemStack(Items.STONE, 10));
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper);
        List<Event> events = listen(storage);
        try (Transaction transaction = Transaction.openRoot()) {
            storage.insert(new ItemStack(Items.DIRT, 5), transaction);
            storage.extract(new ItemStack(Items.DIRT, 2), ItemMatch.ITEM | ItemMatch.STACKSIZE, transaction);
            helper.assertValueEqual(events.size(), 0, "no events within the transaction");
            transaction.commit();
        }
        helper.assertValueEqual(events.size(), 1, "one event after committing");
        assertEvent(helper, events.getFirst(), IIngredientComponentStorageChangeEmitter.Change.ADDITION, Items.DIRT, 3, "net addition");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testOpposedChangesEmitNothing(GameTestHelper helper) {
        battery(helper, new ItemStack(Items.STONE, 10));
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper);
        ResourceHandler<ItemResource> handler = itemHandler(helper);
        List<Event> events = listen(storage);
        try (Transaction transaction = Transaction.openRoot()) {
            helper.assertTrue(storage.insert(new ItemStack(Items.STONE, 7), transaction).isEmpty(), "inserted");
            helper.assertValueEqual(handler.extract(ItemResource.of(Items.STONE), 7, transaction), 7, "extracted");
            // Types that are added and removed again
            helper.assertTrue(storage.insert(new ItemStack(Items.DIRT, 4), transaction).isEmpty(), "inserted a new type");
            helper.assertValueEqual(handler.extract(ItemResource.of(Items.DIRT), 4, transaction), 4, "extracted the new type");
            transaction.commit();
        }
        helper.assertValueEqual(events.size(), 0, "no events");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbortedChangesEmitNothing(GameTestHelper helper) {
        battery(helper, new ItemStack(Items.STONE, 10));
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper);
        List<Event> events = listen(storage);
        try (Transaction transaction = Transaction.openRoot()) {
            storage.insert(new ItemStack(Items.DIRT, 5), transaction);
            storage.extract(new ItemStack(Items.STONE, 3), ItemMatch.ITEM | ItemMatch.STACKSIZE, transaction);
        }
        helper.assertValueEqual(events.size(), 0, "no events after aborting");

        // A nested abort only undoes its own changes
        try (Transaction transaction = Transaction.openRoot()) {
            storage.insert(new ItemStack(Items.DIRT, 5), transaction);
            try (Transaction nested = Transaction.open(transaction)) {
                storage.extract(new ItemStack(Items.STONE, 3), ItemMatch.ITEM | ItemMatch.STACKSIZE, nested);
            }
            transaction.commit();
        }
        helper.assertValueEqual(events.size(), 1, "one event after committing");
        assertEvent(helper, events.getFirst(), IIngredientComponentStorageChangeEmitter.Change.ADDITION, Items.DIRT, 5, "addition of the outer transaction");
        helper.succeed();
    }

}
