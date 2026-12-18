package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.ImmutableMultiset;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.Change;
import org.cyclops.integratedstorage.core.store.TestIngredientStoreChanges.Event;
import org.cyclops.integratedstorage.core.store.TestIngredientStoreChanges.RecordingListener;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.Before;
import org.junit.Test;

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

    @Before
    public void beforeEach() {
        prototypes = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        store = new CreativeIngredientStore<>(prototypes);
        listener = new RecordingListener();
        store.addChangeListener(listener);
    }

    @Test
    public void testInsertIsAcceptedAndRemembersPrototype() {
        assertThat(store.insert(stack(STONE, 500), false), is(EMPTY_STACK));
        assertThat(store.getTypeCount(), is(1));
        assertThat(contents(prototypes), is(List.of(stack(STONE, 1))));
        assertThat(contents(store), is(List.of(stack(STONE, MAX))));
        assertThat(store.getSlotQuantity(0), is(MAX));
        assertThat(store.getCapacity(), is(Long.MAX_VALUE));
        assertThat(store.getUsed(), is(Long.MAX_VALUE));
    }

    @Test
    public void testInsertKnownPrototypeChangesNothing() {
        store.insert(stack(STONE, 5), false);
        store.insert(stack(STONE, 7), false);
        assertThat(contents(prototypes), is(List.of(stack(STONE, 1))));
        assertThat(listener.events, is(List.of(new Event(Change.ADDITION, ImmutableMultiset.of(stack(STONE, MAX))))));
    }

    @Test
    public void testModificationCountFollowsPrototypes() {
        store.insert(stack(STONE, 5), false);
        assertThat(store.getModificationCount(), is(1L));
        store.insert(stack(STONE, 7), false);
        store.extract(stack(STONE, 1), ANY, 5, false);
        assertThat(store.getModificationCount(), is(1L));
        store.insert(stack(DIRT, 1), false);
        assertThat(store.getModificationCount(), is(2L));
    }

    @Test
    public void testSimulatedInsertIsAcceptedButNotRemembered() {
        assertThat(store.insert(stack(STONE, 5), true), is(EMPTY_STACK));
        assertThat(store.getTypeCount(), is(0));
        assertThat(listener.events, is(List.of()));
    }

    @Test
    public void testExtractIsInfinite() {
        store.insert(stack(STONE, 1), false);
        assertThat(store.extract(stack(STONE, 1), EXACT & ~QUANTITY, 1000, false), is(stack(STONE, 1000)));
        assertThat(store.extract(stack(STONE, 1), EXACT & ~QUANTITY, Long.MAX_VALUE, false), is(stack(STONE, MAX)));
        assertThat(store.extract(1000, false), is(stack(STONE, 1000)));
        assertThat(contents(prototypes), is(List.of(stack(STONE, 1))));
        assertThat(listener.events.size(), is(1));
    }

    @Test
    public void testExtractExactQuantity() {
        store.insert(stack(STONE, 1), false);
        assertThat(store.extract(stack(STONE, 1), EXACT, 1000, false), is(stack(STONE, 1000)));
        assertThat(store.extract(stack(STONE, 1), EXACT, MAX + 1, false), is(EMPTY_STACK));
    }

    @Test
    public void testExtractUnknownIsEmpty() {
        store.insert(stack(STONE, "a", 1), false);
        assertThat(store.extract(stack(DIRT, 1), EXACT & ~QUANTITY, 10, false), is(EMPTY_STACK));
        assertThat(store.extract(stack(STONE, "b", 1), EXACT & ~QUANTITY, 10, false), is(EMPTY_STACK));
        assertThat(store.extract(stack(STONE, "b", 1), TYPE, 10, false), is(stack(STONE, "a", 10)));
        assertThat(store.extract(0, false), is(EMPTY_STACK));
        assertThat(new CreativeIngredientStore<>(new IngredientStore<>(COMPONENT, 10)).extract(10, false), is(EMPTY_STACK));
    }

    @Test
    public void testContainsAndQuantity() {
        store.insert(stack(STONE, 1), false);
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
        store.insert(stack(STONE, 1), false);
        store.insert(stack(DIRT, 1), false);
        listener.events.clear();
        store.clear();
        assertThat(store.getTypeCount(), is(0));
        assertThat(listener.events, is(List.of(new Event(Change.DELETION, ImmutableMultiset.of(stack(STONE, MAX), stack(DIRT, MAX))))));
    }

    @Test
    public void testRemove() {
        store.insert(stack(STONE, "a", 1), false);
        store.insert(stack(STONE, "b", 1), false);
        listener.events.clear();
        assertThat(store.remove(stack(STONE, "a", 64)), is(true));
        assertThat(contents(prototypes), is(List.of(stack(STONE, "b", 1))));
        assertThat(store.extract(stack(STONE, "a", 1), EXACT & ~QUANTITY, 10, false), is(EMPTY_STACK));
        assertThat(listener.events, is(List.of(new Event(Change.DELETION, ImmutableMultiset.of(stack(STONE, "a", MAX))))));
    }

    @Test
    public void testRemoveUnknownChangesNothing() {
        store.insert(stack(STONE, "a", 1), false);
        listener.events.clear();
        assertThat(store.remove(stack(STONE, "b", 1)), is(false));
        assertThat(store.getTypeCount(), is(1));
        assertThat(listener.events, is(List.of()));
    }

}
