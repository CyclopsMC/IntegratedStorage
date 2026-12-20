package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.ImmutableMultiset;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.Change;
import org.cyclops.integratedstorage.core.store.TestIngredientStoreChanges.Event;
import org.cyclops.integratedstorage.core.store.TestIngredientStoreChanges.RecordingListener;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.cyclops.integratedstorage.core.store.TestIngredientStore.contents;
import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestCreativeIngredientStore {

    private static final long MAX = Integer.MAX_VALUE;
    private static final TestStack EMPTY_STACK = COMPONENT.getMatcher().getEmptyInstance();

    private IngredientStore<TestStack, Integer> prototypes;
    private CreativeIngredientStore<TestStack, Integer> store;
    private RecordingListener listener;

    @BeforeEach
    public void beforeEach() {
        prototypes = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        store = new CreativeIngredientStore<>(prototypes);
        listener = new RecordingListener();
        store.addChangeListener(listener);
    }

    @Test
    public void testAddRemembersPrototype() {
        assertThat(store.add(stack(STONE, 500)), is(true));
        assertThat(store.getTypeCount(), is(1));
        assertThat(contents(prototypes), is(List.of(stack(STONE, 1))));
        assertThat(contents(store), is(List.of(stack(STONE, MAX))));
        assertThat(store.getSlotQuantity(0), is(MAX));
        assertThat(store.getCapacity(), is(Long.MAX_VALUE));
        assertThat(store.getUsed(), is(Long.MAX_VALUE));
        assertThat(store.add(EMPTY_STACK), is(false));
    }

    @Test
    public void testAddKnownPrototypeChangesNothing() {
        assertThat(store.add(stack(STONE, 5)), is(true));
        assertThat(store.add(stack(STONE, 7)), is(false));
        assertThat(contents(prototypes), is(List.of(stack(STONE, 1))));
        assertThat(listener.events, is(List.of(new Event(Change.ADDITION, ImmutableMultiset.of(stack(STONE, MAX))))));
    }

    @Test
    public void testInsertKnownIsVoided() {
        store.add(stack(STONE, 1));
        listener.events.clear();
        assertThat(StoreOperations.insert(store, stack(STONE, 500), true), is(EMPTY_STACK));
        assertThat(StoreOperations.insert(store, stack(STONE, 500), false), is(EMPTY_STACK));
        assertThat(contents(prototypes), is(List.of(stack(STONE, 1))));
        assertThat(store.getModificationCount(), is(1L));
        assertThat(listener.events, is(List.of()));
    }

    @Test
    public void testInsertUnknownIsRefused() {
        store.add(stack(STONE, "a", 1));
        listener.events.clear();
        assertThat(StoreOperations.insert(store, stack(DIRT, 5), true), is(stack(DIRT, 5)));
        assertThat(StoreOperations.insert(store, stack(DIRT, 5), false), is(stack(DIRT, 5)));
        assertThat(StoreOperations.insert(store, stack(STONE, "b", 5), false), is(stack(STONE, "b", 5)));
        assertThat(StoreOperations.insert(store, EMPTY_STACK, false), is(EMPTY_STACK));
        assertThat(contents(prototypes), is(List.of(stack(STONE, "a", 1))));
        assertThat(listener.events, is(List.of()));
    }

    @Test
    public void testModificationCountFollowsPrototypes() {
        store.add(stack(STONE, 5));
        assertThat(store.getModificationCount(), is(1L));
        StoreOperations.insert(store, stack(STONE, 7), false);
        StoreOperations.extract(store, stack(STONE, 1), ANY, 5, false);
        assertThat(store.getModificationCount(), is(1L));
        store.add(stack(DIRT, 1));
        assertThat(store.getModificationCount(), is(2L));
        store.remove(stack(DIRT, 1));
        assertThat(store.getModificationCount(), is(3L));
    }

    @Test
    public void testExtractIsInfinite() {
        store.add(stack(STONE, 1));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), EXACT & ~QUANTITY, 1000, false), is(stack(STONE, 1000)));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), EXACT & ~QUANTITY, Long.MAX_VALUE, false), is(stack(STONE, MAX)));
        assertThat(StoreOperations.extract(store, 1000, false), is(stack(STONE, 1000)));
        assertThat(contents(prototypes), is(List.of(stack(STONE, 1))));
        assertThat(listener.events.size(), is(1));
    }

    @Test
    public void testExtractExactQuantity() {
        store.add(stack(STONE, 1));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), EXACT, 1000, false), is(stack(STONE, 1000)));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), EXACT, MAX + 1, false), is(EMPTY_STACK));
    }

    @Test
    public void testExtractUnknownIsEmpty() {
        store.add(stack(STONE, "a", 1));
        assertThat(StoreOperations.extract(store, stack(DIRT, 1), EXACT & ~QUANTITY, 10, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, stack(STONE, "b", 1), EXACT & ~QUANTITY, 10, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, stack(STONE, "b", 1), TYPE, 10, false), is(stack(STONE, "a", 10)));
        assertThat(StoreOperations.extract(store, 0, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(new CreativeIngredientStore<>(new IngredientStore<>(COMPONENT, 10)), 10, false), is(EMPTY_STACK));
    }

    @Test
    public void testContainsAndQuantity() {
        store.add(stack(STONE, 1));
        assertThat(store.contains(stack(STONE, 5000), EXACT), is(true));
        assertThat(store.contains(stack(STONE, MAX + 1), EXACT), is(false));
        assertThat(store.contains(stack(STONE, MAX + 1), TYPE), is(true));
        assertThat(store.contains(stack(DIRT, 1), EXACT), is(false));
        assertThat(store.getQuantity(stack(STONE, 1), EXACT), is(MAX));
        assertThat(store.getQuantity(stack(DIRT, 1), EXACT), is(0L));
    }

    @Test
    public void testSlotOutOfBounds() {
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotQuantity(0));
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotPrototype(0));
    }

    @Test
    public void testClear() {
        store.add(stack(STONE, 1));
        store.add(stack(DIRT, 1));
        listener.events.clear();
        store.clear();
        assertThat(store.getTypeCount(), is(0));
        assertThat(listener.events, is(List.of(new Event(Change.DELETION, ImmutableMultiset.of(stack(STONE, MAX), stack(DIRT, MAX))))));
    }

    @Test
    public void testRemove() {
        store.add(stack(STONE, "a", 1));
        store.add(stack(STONE, "b", 1));
        listener.events.clear();
        assertThat(store.remove(stack(STONE, "a", 64)), is(true));
        assertThat(contents(prototypes), is(List.of(stack(STONE, "b", 1))));
        assertThat(StoreOperations.extract(store, stack(STONE, "a", 1), EXACT & ~QUANTITY, 10, false), is(EMPTY_STACK));
        assertThat(listener.events, is(List.of(new Event(Change.DELETION, ImmutableMultiset.of(stack(STONE, "a", MAX))))));
    }

    @Test
    public void testRemoveUnknownChangesNothing() {
        store.add(stack(STONE, "a", 1));
        listener.events.clear();
        assertThat(store.remove(stack(STONE, "b", 1)), is(false));
        assertThat(store.getTypeCount(), is(1));
        assertThat(listener.events, is(List.of()));
    }

}
