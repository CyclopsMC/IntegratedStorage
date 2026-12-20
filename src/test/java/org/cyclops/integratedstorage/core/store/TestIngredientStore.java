package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Lists;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestIngredientStore {

    private static final TestStack EMPTY_STACK = COMPONENT.getMatcher().getEmptyInstance();

    private IngredientStore<TestStack, Integer> store;

    public static List<TestStack> contents(IIngredientStore<TestStack, Integer> store) {
        List<TestStack> contents = Lists.newArrayList();
        Iterator<Map.Entry<TestStack, Long>> it = store.iterate();
        while (it.hasNext()) {
            Map.Entry<TestStack, Long> entry = it.next();
            contents.add(stack(entry.getKey().type(), entry.getKey().data(), entry.getValue()));
        }
        return contents;
    }

    @BeforeEach
    public void beforeEach() {
        store = new IngredientStore<>(COMPONENT, 100);
    }

    @Test
    public void testEmpty() {
        assertThat(store.getComponent(), is(COMPONENT));
        assertThat(store.getCapacity(), is(100L));
        assertThat(store.getUsed(), is(0L));
        assertThat(store.getTypeCount(), is(0));
        assertThat(contents(store), is(List.of()));
        assertThat(store.getQuantity(stack(STONE, 1), ANY), is(0L));
        assertThat(store.contains(stack(STONE, 1), ANY), is(false));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), ANY, 10, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, 10, false), is(EMPTY_STACK));
    }

    @Test
    public void testModificationCount() {
        StoreOperations.insert(store, stack(STONE, 10), true);
        StoreOperations.extract(store, stack(STONE, 1), ANY, 5, false);
        assertThat(store.getModificationCount(), is(0L));
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(store.getModificationCount(), is(1L));
        StoreOperations.extract(store, stack(STONE, 1), ANY, 5, true);
        assertThat(store.getModificationCount(), is(1L));
        StoreOperations.extract(store, stack(STONE, 1), ANY, 5, false);
        assertThat(store.getModificationCount(), is(2L));
        StoreOperations.extract(store, 5, false);
        assertThat(store.getModificationCount(), is(3L));
    }

    @Test
    public void testInvalidCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new IngredientStore<>(COMPONENT, -1));
    }

    @Test
    public void testSetCapacity() {
        int[] modifications = {0};
        store.setModificationListener(() -> modifications[0]++);
        StoreOperations.insert(store, stack(STONE, 80), false);
        store.setCapacity(200);
        assertThat(store.getCapacity(), is(200L));
        assertThat(modifications[0], is(2));
        assertThat(StoreOperations.insert(store, stack(STONE, 150), false), is(stack(STONE, 30)));
        assertThat(store.getUsed(), is(200L));
    }

    @Test
    public void testSetCapacityBelowUsed() {
        StoreOperations.insert(store, stack(STONE, 80), false);
        store.setCapacity(50);
        assertThat(store.getCapacity(), is(50L));
        assertThat(contents(store), is(List.of(stack(STONE, 80))));
        assertThat(StoreOperations.insert(store, stack(STONE, 1), false), is(stack(STONE, 1)));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), ANY, 40, false), is(stack(STONE, 40)));
        assertThat(store.getUsed(), is(40L));
    }

    @Test
    public void testSetCapacityInvalid() {
        assertThrows(IllegalArgumentException.class, () -> store.setCapacity(-1));
        assertThat(store.getCapacity(), is(100L));
    }

    @Test
    public void testInsertNew() {
        assertThat(StoreOperations.insert(store, stack(STONE, 10), false), is(EMPTY_STACK));
        assertThat(store.getUsed(), is(10L));
        assertThat(store.getTypeCount(), is(1));
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
    }

    @Test
    public void testInsertEmpty() {
        assertThat(StoreOperations.insert(store, EMPTY_STACK, false), is(EMPTY_STACK));
        assertThat(StoreOperations.insert(store, stack(STONE, 0), false), is(EMPTY_STACK));
        assertThat(store.getTypeCount(), is(0));
    }

    @Test
    public void testInsertMergesSamePrototype() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(STONE, 5), false);
        assertThat(store.getTypeCount(), is(1));
        assertThat(store.getUsed(), is(15L));
        assertThat(contents(store), is(List.of(stack(STONE, 15))));
    }

    @Test
    public void testInsertDifferentDataSeparate() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(STONE, "a", 5), false);
        StoreOperations.insert(store, stack(STONE, "b", 3), false);
        StoreOperations.insert(store, stack(STONE, "a", 1), false);
        assertThat(store.getTypeCount(), is(3));
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(STONE, "a", 6), stack(STONE, "b", 3))));
    }

    @Test
    public void testInsertDifferentTypesSeparate() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 5), false);
        assertThat(store.getTypeCount(), is(2));
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 5))));
    }

    @Test
    public void testInsertCapacityBoundary() {
        assertThat(StoreOperations.insert(store, stack(STONE, 70), false), is(EMPTY_STACK));
        assertThat(StoreOperations.insert(store, stack(DIRT, 30), false), is(EMPTY_STACK));
        assertThat(store.getUsed(), is(100L));
        assertThat(StoreOperations.insert(store, stack(STONE, 1), false), is(stack(STONE, 1)));
        assertThat(StoreOperations.insert(store, stack(SAND, 1), false), is(stack(SAND, 1)));
        assertThat(store.getTypeCount(), is(2));
        assertThat(store.getUsed(), is(100L));
    }

    @Test
    public void testInsertAboveCapacityReturnsRemainder() {
        StoreOperations.insert(store, stack(STONE, 90), false);
        assertThat(StoreOperations.insert(store, stack(STONE, "a", 25), false), is(stack(STONE, "a", 15)));
        assertThat(store.getUsed(), is(100L));
        assertThat(contents(store), is(List.of(stack(STONE, 90), stack(STONE, "a", 10))));
    }

    @Test
    public void testInsertZeroCapacity() {
        store = new IngredientStore<>(COMPONENT, 0);
        assertThat(StoreOperations.insert(store, stack(STONE, 1), false), is(stack(STONE, 1)));
        assertThat(store.getTypeCount(), is(0));
    }

    @Test
    public void testInsertSimulateLeavesNoTrace() {
        StoreOperations.insert(store, stack(STONE, 90), false);
        assertThat(StoreOperations.insert(store, stack(DIRT, 25), true), is(stack(DIRT, 15)));
        assertThat(StoreOperations.insert(store, stack(STONE, 5), true), is(EMPTY_STACK));
        assertThat(store.getUsed(), is(90L));
        assertThat(store.getTypeCount(), is(1));
        assertThat(contents(store), is(List.of(stack(STONE, 90))));
    }

    @Test
    public void testCountsBeyondInstanceMaximum() {
        store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        StoreOperations.insert(store, stack(STONE, 10), false);
        long total = 2L * Integer.MAX_VALUE + 10;
        assertThat(store.getQuantity(stack(STONE, 1), TYPE), is(total));
        assertThat(store.getUsed(), is(total));
        assertThat(contents(store), is(List.of(stack(STONE, total))));

        // Extraction is capped to the maximum instance quantity
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE, Long.MAX_VALUE, false), is(stack(STONE, Integer.MAX_VALUE)));
        assertThat(StoreOperations.extract(store, Long.MAX_VALUE, false), is(stack(STONE, Integer.MAX_VALUE)));
        assertThat(store.getQuantity(stack(STONE, 1), TYPE), is(10L));
    }

    @Test
    public void testExtractExactQuantity() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(StoreOperations.extract(store, stack(STONE, 1), EXACT, 4, false), is(stack(STONE, 4)));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), EXACT, 7, false), is(EMPTY_STACK));
        assertThat(store.getQuantity(stack(STONE, 1), EXACT), is(6L));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), EXACT, 6, false), is(stack(STONE, 6)));
        assertThat(store.getTypeCount(), is(0));
        assertThat(store.getUsed(), is(0L));
    }

    @Test
    public void testExtractExactQuantityAboveInstanceMaximum() {
        store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        assertThat(StoreOperations.extract(store, stack(STONE, 1), EXACT, Integer.MAX_VALUE + 1L, false), is(EMPTY_STACK));
        assertThat(store.getQuantity(stack(STONE, 1), EXACT), is(2L * Integer.MAX_VALUE));
    }

    @Test
    public void testExtractExactQuantityRequiresSingleEntry() {
        StoreOperations.insert(store, stack(STONE, "a", 5), false);
        StoreOperations.insert(store, stack(STONE, "b", 5), false);
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE | QUANTITY, 6, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE | QUANTITY, 5, false), is(stack(STONE, "a", 5)));
    }

    @Test
    public void testExtractPartial() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE | DATA, 4, false), is(stack(STONE, 4)));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE | DATA, 20, false), is(stack(STONE, 6)));
        assertThat(store.getTypeCount(), is(0));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE | DATA, 20, false), is(EMPTY_STACK));
    }

    @Test
    public void testExtractIgnoresPrototypeQuantity() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(StoreOperations.extract(store, stack(STONE, 3), EXACT, 5, false), is(stack(STONE, 5)));
        assertThat(StoreOperations.extract(store, stack(STONE, 300), TYPE | DATA, 2, false), is(stack(STONE, 2)));
    }

    @Test
    public void testExtractNonMatching() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(StoreOperations.extract(store, stack(DIRT, 1), TYPE, 5, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, stack(STONE, "a", 1), TYPE | DATA, 5, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, EMPTY_STACK, TYPE, 5, false), is(EMPTY_STACK));
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
    }

    @Test
    public void testExtractNonPositiveQuantity() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE, 0, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE, -1, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, 0, false), is(EMPTY_STACK));
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
    }

    @Test
    public void testExtractSimulateLeavesNoTrace() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 10), false);
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE, 10, true), is(stack(STONE, 10)));
        assertThat(StoreOperations.extract(store, 5, true), is(stack(STONE, 5)));
        assertThat(store.getUsed(), is(20L));
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 10))));
    }

    @Test
    public void testExtractAnyTakesFirstEntry() {
        StoreOperations.insert(store, stack(DIRT, 3), false);
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(StoreOperations.extract(store, 5, false), is(stack(DIRT, 3)));
        assertThat(StoreOperations.extract(store, 5, false), is(stack(STONE, 5)));
        assertThat(StoreOperations.extract(store, stack(SAND, 1), ANY, 1, false), is(stack(STONE, 1)));
        assertThat(store.getUsed(), is(4L));
    }

    @Test
    public void testExtractPartialMatchTakesOneMatchingEntry() {
        StoreOperations.insert(store, stack(DIRT, 3), false);
        StoreOperations.insert(store, stack(STONE, "b", 4), false);
        StoreOperations.insert(store, stack(STONE, "a", 5), false);
        TestStack first = StoreOperations.extract(store, stack(STONE, "z", 1), TYPE, 10, false);
        TestStack second = StoreOperations.extract(store, stack(STONE, "z", 1), TYPE, 10, false);
        assertThat(Set.of(first, second), is(Set.of(stack(STONE, "b", 4), stack(STONE, "a", 5))));
        assertThat(StoreOperations.extract(store, stack(STONE, "z", 1), TYPE, 10, false), is(EMPTY_STACK));
        assertThat(StoreOperations.extract(store, stack(SAND, "a", 1), DATA, 10, false), is(EMPTY_STACK));
    }

    @Test
    public void testContains() {
        StoreOperations.insert(store, stack(STONE, "a", 5), false);
        StoreOperations.insert(store, stack(DIRT, 3), false);

        assertThat(store.contains(stack(STONE, "a", 1), TYPE | DATA), is(true));
        assertThat(store.contains(stack(STONE, 1), TYPE | DATA), is(false));
        assertThat(store.contains(stack(STONE, 1), TYPE), is(true));
        assertThat(store.contains(stack(SAND, "a", 1), DATA), is(true));
        assertThat(store.contains(stack(SAND, 1), TYPE), is(false));
        assertThat(store.contains(stack(SAND, 1), ANY), is(true));

        assertThat(store.contains(stack(STONE, "a", 5), EXACT), is(true));
        assertThat(store.contains(stack(STONE, "a", 6), EXACT), is(false));
        assertThat(store.contains(stack(STONE, "a", 4), EXACT), is(true));
        assertThat(store.contains(stack(SAND, 5), QUANTITY), is(true));
        assertThat(store.contains(stack(SAND, 6), QUANTITY), is(false));
    }

    @Test
    public void testGetQuantity() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(STONE, "a", 5), false);
        StoreOperations.insert(store, stack(DIRT, "a", 3), false);

        assertThat(store.getQuantity(stack(STONE, 1), TYPE | DATA), is(10L));
        assertThat(store.getQuantity(stack(STONE, 99), EXACT), is(10L));
        assertThat(store.getQuantity(stack(STONE, 1), TYPE), is(15L));
        assertThat(store.getQuantity(stack(STONE, "a", 1), DATA), is(8L));
        assertThat(store.getQuantity(stack(STONE, 1), ANY), is(18L));
        assertThat(store.getQuantity(stack(SAND, 1), TYPE), is(0L));
    }

    @Test
    public void testClear() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 5), false);
        store.clear();
        assertThat(store.getUsed(), is(0L));
        assertThat(store.getTypeCount(), is(0));
        assertThat(contents(store), is(List.of()));
        assertThat(store.getQuantity(stack(STONE, 1), TYPE), is(0L));

        StoreOperations.insert(store, stack(DIRT, 5), false);
        assertThat(contents(store), is(List.of(stack(DIRT, 5))));
        assertThat(store.getQuantity(stack(DIRT, 1), TYPE), is(5L));
    }

    @Test
    public void testSlotOrder() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 10), false);
        StoreOperations.insert(store, stack(SAND, 10), false);
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 10), stack(SAND, 10))));

        // Merging and partial extraction keep the slot
        StoreOperations.insert(store, stack(STONE, 5), false);
        StoreOperations.extract(store, stack(DIRT, 1), TYPE, 4, false);
        assertThat(contents(store), is(List.of(stack(STONE, 15), stack(DIRT, 6), stack(SAND, 10))));

        // Full extraction moves the last entry into the freed slot, and re-insertion appends
        StoreOperations.extract(store, stack(STONE, 1), TYPE, 15, false);
        assertThat(contents(store), is(List.of(stack(SAND, 10), stack(DIRT, 6))));
        StoreOperations.insert(store, stack(STONE, 1), false);
        assertThat(contents(store), is(List.of(stack(SAND, 10), stack(DIRT, 6), stack(STONE, 1))));

        // Simulated operations do not affect the order
        StoreOperations.extract(store, stack(SAND, 1), TYPE, 10, true);
        StoreOperations.insert(store, stack(SAND, "a", 1), true);
        assertThat(contents(store), is(List.of(stack(SAND, 10), stack(DIRT, 6), stack(STONE, 1))));
    }

    @Test
    public void testRemovingLastSlotMovesNothing() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 10), false);
        StoreOperations.extract(store, stack(DIRT, 1), TYPE, 10, false);
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
        StoreOperations.extract(store, stack(STONE, 1), TYPE, 10, false);
        assertThat(contents(store), is(List.of()));
        StoreOperations.insert(store, stack(SAND, 1), false);
        assertThat(contents(store), is(List.of(stack(SAND, 1))));
    }

    @Test
    public void testSlotAccessors() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(STONE, "a", 5), false);
        assertThat(store.getSlotPrototype(0), is(stack(STONE, 1)));
        assertThat(store.getSlotQuantity(0), is(10L));
        assertThat(store.getSlotPrototype(1), is(stack(STONE, "a", 1)));
        assertThat(store.getSlotQuantity(1), is(5L));

        StoreOperations.extract(store, stack(STONE, 1), TYPE | DATA, 10, false);
        assertThat(store.getSlotPrototype(0), is(stack(STONE, "a", 1)));
        assertThat(store.getSlotQuantity(0), is(5L));
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotPrototype(1));
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotQuantity(1));
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotPrototype(-1));
    }

    @Test
    public void testSlotsAfterClear() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 10), false);
        store.clear();
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotPrototype(0));
        StoreOperations.insert(store, stack(SAND, 3), false);
        assertThat(store.getSlotPrototype(0), is(stack(SAND, 1)));
        assertThat(store.getSlotQuantity(0), is(3L));
    }

    @Test
    public void testRestoreIgnoresCapacity() {
        StoreOperations.insert(store, stack(STONE, 90), false);
        store.restore(stack(DIRT, "a", 7), 50);
        store.restore(stack(STONE, 3), 20);
        assertThat(contents(store), is(List.of(stack(STONE, 110), stack(DIRT, "a", 50))));
        assertThat(store.getUsed(), is(160L));
        assertThat(store.getQuantity(stack(DIRT, 1), TYPE), is(50L));
        assertThat(StoreOperations.insert(store, stack(STONE, 1), false), is(stack(STONE, 1)));
    }

    @Test
    public void testRestoreAppliesTypeOverhead() {
        IngredientStore<TestStack, Integer> overheadStore = new IngredientStore<>(COMPONENT, 10, IStoreCapacityPolicy.ofTypeOverhead(4));
        overheadStore.restore(stack(STONE, 1), 10);
        overheadStore.restore(stack(STONE, 1), 1);
        assertThat(overheadStore.getUsed(), is(15L));
    }

    @Test
    public void testRestoreRejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> store.restore(stack(STONE, 1), 0));
        assertThrows(IllegalArgumentException.class, () -> store.restore(stack(STONE, 1), -5));
        assertThrows(IllegalArgumentException.class, () -> store.restore(stack(EMPTY, 1), 5));
        assertThat(store.getTypeCount(), is(0));
    }

    @Test
    public void testModificationListener() {
        int[] calls = {0};
        store.setModificationListener(() -> calls[0]++);

        StoreOperations.insert(store, stack(STONE, 10), true);
        StoreOperations.extract(store, stack(STONE, 1), TYPE, 5, true);
        StoreOperations.extract(store, stack(DIRT, 1), TYPE, 5, false);
        StoreOperations.insert(store, stack(EMPTY, 1), false);
        assertThat(calls[0], is(0));

        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.extract(store, stack(STONE, 1), TYPE, 5, false);
        StoreOperations.extract(store, 1, false);
        store.restore(stack(DIRT, 1), 5);
        store.clear();
        assertThat(calls[0], is(5));

        store.clear();
        StoreOperations.insert(store, stack(STONE, 200), false);
        StoreOperations.insert(store, stack(STONE, 1), false);
        assertThat(calls[0], is(6));

        store.setModificationListener(null);
        StoreOperations.extract(store, 1, false);
        assertThat(calls[0], is(6));
    }

    @Test
    public void testIterateIsReadOnly() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        Iterator<Map.Entry<TestStack, Long>> it = store.iterate();
        Map.Entry<TestStack, Long> entry = it.next();
        assertThrows(UnsupportedOperationException.class, it::remove);
        assertThrows(UnsupportedOperationException.class, () -> entry.setValue(1L));
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
    }

    @Test
    public void testIteratePrototypesHaveQuantityOne() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(store.iterate().next().getKey(), is(stack(STONE, 1)));
    }

}
