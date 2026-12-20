package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.ImmutableMultiset;
import com.google.common.collect.Lists;
import com.google.common.collect.Multiset;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.Change;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.IChangeListener;
import org.cyclops.cyclopscore.ingredient.collection.IIngredientCollection;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.cyclops.integratedstorage.core.store.TestIngredientStore.contents;
import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * Tests for the change emission of {@link IngredientStore}.
 * @author rubensworks
 */
public class TestIngredientStoreChanges {

    private IngredientStore<TestStack, Integer> store;
    private RecordingListener listener;

    @BeforeEach
    public void beforeEach() {
        store = new IngredientStore<>(COMPONENT, 100);
        listener = new RecordingListener();
        store.addChangeListener(listener);
    }

    private static Event addition(TestStack... instances) {
        return new Event(Change.ADDITION, ImmutableMultiset.copyOf(instances));
    }

    private static Event deletion(TestStack... instances) {
        return new Event(Change.DELETION, ImmutableMultiset.copyOf(instances));
    }

    @Test
    public void testInsertEmitsAddition() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(listener.events, is(List.of(addition(stack(STONE, 10)))));
    }

    @Test
    public void testInsertEmitsActuallyInsertedQuantity() {
        StoreOperations.insert(store, stack(STONE, 90), false);
        listener.events.clear();
        StoreOperations.insert(store, stack(DIRT, 25), false);
        assertThat(listener.events, is(List.of(addition(stack(DIRT, 10)))));
    }

    @Test
    public void testExtractEmitsDeletion() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        listener.events.clear();
        StoreOperations.extract(store, stack(STONE, 1), TYPE, 4, false);
        StoreOperations.extract(store, 20, false);
        assertThat(listener.events, is(List.of(deletion(stack(STONE, 4)), deletion(stack(STONE, 6)))));
    }

    @Test
    public void testSimulatedOperationsEmitNothing() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        listener.events.clear();
        StoreOperations.insert(store, stack(STONE, 10), true);
        StoreOperations.extract(store, stack(STONE, 1), TYPE, 4, true);
        StoreOperations.extract(store, 4, true);
        assertThat(listener.events, is(List.of()));
    }

    @Test
    public void testFailedOperationsEmitNothing() {
        StoreOperations.insert(store, stack(STONE, 100), false);
        listener.events.clear();
        StoreOperations.insert(store, stack(DIRT, 10), false);
        StoreOperations.extract(store, stack(DIRT, 1), TYPE, 4, false);
        StoreOperations.extract(store, stack(STONE, 1), EXACT, 101, false);
        StoreOperations.extract(store, 0, false);
        StoreOperations.insert(store, COMPONENT.getMatcher().getEmptyInstance(), false);
        assertThat(listener.events, is(List.of()));
    }

    @Test
    public void testClearEmitsOneDeletion() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 5), false);
        listener.events.clear();
        store.clear();
        assertThat(listener.events, is(List.of(deletion(stack(STONE, 10), stack(DIRT, 5)))));

        // Clearing an empty store emits nothing
        listener.events.clear();
        store.clear();
        assertThat(listener.events, is(List.of()));
    }

    @Test
    public void testClearSeesClearedStore() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        long[] usedDuringEvent = { -1 };
        store.addChangeListener((change, instances) -> usedDuringEvent[0] = store.getUsed());
        store.clear();
        assertThat(usedDuringEvent[0], is(0L));
    }

    @Test
    public void testBatchCoalesces() {
        StoreOperations.insert(store, stack(SAND, 10), false);
        listener.events.clear();

        store.beginBatch();
        StoreOperations.insert(store, stack(STONE, 5), false);
        StoreOperations.extract(store, stack(STONE, 1), TYPE, 2, false);
        StoreOperations.insert(store, stack(STONE, 3), false);
        StoreOperations.insert(store, stack(DIRT, 4), false);
        StoreOperations.extract(store, stack(DIRT, 1), TYPE, 4, false);
        StoreOperations.extract(store, stack(SAND, 1), TYPE, 7, false);
        assertThat(listener.events, is(List.of()));
        store.endBatch();

        assertThat(listener.events, is(List.of(deletion(stack(SAND, 7)), addition(stack(STONE, 6)))));
    }

    @Test
    public void testNestedBatches() {
        store.beginBatch();
        StoreOperations.insert(store, stack(STONE, 5), false);
        store.beginBatch();
        StoreOperations.insert(store, stack(STONE, 3), false);
        store.endBatch();
        assertThat(listener.events, is(List.of()));
        store.endBatch();
        assertThat(listener.events, is(List.of(addition(stack(STONE, 8)))));
    }

    @Test
    public void testClearInBatch() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        listener.events.clear();
        store.beginBatch();
        store.clear();
        StoreOperations.insert(store, stack(STONE, 4), false);
        store.endBatch();
        assertThat(listener.events, is(List.of(deletion(stack(STONE, 6)))));
    }

    @Test
    public void testRemovedListenerReceivesNothing() {
        store.removeChangeListener(listener);
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.extract(store, 4, false);
        store.clear();
        assertThat(listener.events, is(List.of()));
    }

    @Test
    public void testAddedListenerDoesNotReceiveExistingContents() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        RecordingListener lateListener = new RecordingListener();
        store.addChangeListener(lateListener);
        StoreOperations.insert(store, stack(DIRT, 1), false);
        assertThat(lateListener.events, is(List.of(addition(stack(DIRT, 1)))));
    }

    @Test
    public void testQuantitiesBeyondInstanceMaximumAreSplit() {
        store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        store.addChangeListener(listener);
        store.clear();
        assertThat(listener.events, is(List.of(deletion(stack(STONE, Integer.MAX_VALUE), stack(STONE, Integer.MAX_VALUE)))));
    }

    @Test
    public void testEventsReproduceContents() {
        Random random = new Random(7);
        Map<TestStack, Long> replayed = new LinkedHashMap<>();
        store.addChangeListener((change, instances) -> {
            for (TestStack instance : instances) {
                long delta = change == Change.ADDITION ? instance.count() : -instance.count();
                replayed.merge(instance.withCount(1), delta, (a, b) -> a + b == 0 ? null : a + b);
            }
        });
        TestIngredients.TestType[] types = { STONE, DIRT, SAND };
        for (int i = 0; i < 5000; i++) {
            TestStack instance = stack(types[random.nextInt(types.length)], random.nextBoolean() ? "" : "a", 1 + random.nextInt(30));
            int operation = random.nextInt(100);
            boolean batch = random.nextInt(10) == 0;
            if (batch) {
                store.beginBatch();
            }
            if (operation < 50) {
                StoreOperations.insert(store, instance, false);
            } else if (operation < 98) {
                StoreOperations.extract(store, instance, random.nextBoolean() ? TYPE : TYPE | DATA, random.nextInt(30), false);
            } else {
                store.clear();
            }
            if (batch) {
                store.endBatch();
            }
            Map<TestStack, Long> expected = new LinkedHashMap<>();
            for (TestStack entry : contents(store)) {
                expected.put(entry.withCount(1), entry.count());
            }
            assertThat("Operation " + i, replayed, is(expected));
        }
    }

    /**
     * A change, with its instances in any order.
     */
    public static record Event(Change change, Multiset<TestStack> instances) {}

    public static class RecordingListener implements IChangeListener<TestStack, Integer> {

        public final List<Event> events = Lists.newArrayList();

        @Override
        public void onChange(Change change, IIngredientCollection<TestStack, Integer> instances) {
            events.add(new Event(change, ImmutableMultiset.copyOf(instances)));
        }
    }

}
