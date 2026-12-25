package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Lists;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.Before;
import org.junit.Test;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.not;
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

    @Before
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
        assertThat(store.extract(stack(STONE, 1), ANY, 10, false), is(EMPTY_STACK));
        assertThat(store.extract(10, false), is(EMPTY_STACK));
    }

    @Test
    public void testModificationCount() {
        store.insert(stack(STONE, 10), true);
        store.extract(stack(STONE, 1), ANY, 5, false);
        assertThat(store.getModificationCount(), is(0L));
        store.insert(stack(STONE, 10), false);
        assertThat(store.getModificationCount(), is(1L));
        store.extract(stack(STONE, 1), ANY, 5, true);
        assertThat(store.getModificationCount(), is(1L));
        store.extract(stack(STONE, 1), ANY, 5, false);
        assertThat(store.getModificationCount(), is(2L));
        store.extract(5, false);
        assertThat(store.getModificationCount(), is(3L));
    }

    @Test
    public void testSlotsVersion() {
        long version = store.getSlotsVersion();
        store.insert(stack(STONE, 10), true);
        assertThat(store.getSlotsVersion(), is(version));
        store.insert(stack(STONE, 10), false);
        long afterAddition = store.getSlotsVersion();
        assertThat(afterAddition, not(version));
        store.insert(stack(STONE, 10), false);
        store.extract(stack(STONE, 1), ANY, 5, false);
        assertThat(store.getSlotsVersion(), is(afterAddition));
        store.extract(stack(STONE, 1), ANY, 15, false);
        long afterRemoval = store.getSlotsVersion();
        assertThat(afterRemoval, not(afterAddition));
        store.insert(stack(STONE, 10), false);
        long beforeClear = store.getSlotsVersion();
        store.clear();
        assertThat(store.getSlotsVersion(), not(beforeClear));
    }

    @Test
    public void testSlotsVersionDiffersBetweenStores() {
        IngredientStore<TestStack, Integer> other = new IngredientStore<>(COMPONENT, 100);
        assertThat(other.getSlotsVersion(), not(store.getSlotsVersion()));
    }

    @Test
    public void testInvalidCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new IngredientStore<>(COMPONENT, -1));
    }

    @Test
    public void testSetCapacity() {
        int[] modifications = {0};
        store.setModificationListener(() -> modifications[0]++);
        store.insert(stack(STONE, 80), false);
        store.setCapacity(200);
        assertThat(store.getCapacity(), is(200L));
        assertThat(modifications[0], is(2));
        assertThat(store.insert(stack(STONE, 150), false), is(stack(STONE, 30)));
        assertThat(store.getUsed(), is(200L));
    }

    @Test
    public void testSetCapacityBelowUsed() {
        store.insert(stack(STONE, 80), false);
        store.setCapacity(50);
        assertThat(store.getCapacity(), is(50L));
        assertThat(contents(store), is(List.of(stack(STONE, 80))));
        assertThat(store.insert(stack(STONE, 1), false), is(stack(STONE, 1)));
        assertThat(store.extract(stack(STONE, 1), ANY, 40, false), is(stack(STONE, 40)));
        assertThat(store.getUsed(), is(40L));
    }

    @Test
    public void testSetCapacityInvalid() {
        assertThrows(IllegalArgumentException.class, () -> store.setCapacity(-1));
        assertThat(store.getCapacity(), is(100L));
    }

    @Test
    public void testInsertNew() {
        assertThat(store.insert(stack(STONE, 10), false), is(EMPTY_STACK));
        assertThat(store.getUsed(), is(10L));
        assertThat(store.getTypeCount(), is(1));
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
    }

    @Test
    public void testInsertEmpty() {
        assertThat(store.insert(EMPTY_STACK, false), is(EMPTY_STACK));
        assertThat(store.insert(stack(STONE, 0), false), is(EMPTY_STACK));
        assertThat(store.getTypeCount(), is(0));
    }

    @Test
    public void testInsertMergesSamePrototype() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(STONE, 5), false);
        assertThat(store.getTypeCount(), is(1));
        assertThat(store.getUsed(), is(15L));
        assertThat(contents(store), is(List.of(stack(STONE, 15))));
    }

    @Test
    public void testInsertDifferentDataSeparate() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(STONE, "a", 5), false);
        store.insert(stack(STONE, "b", 3), false);
        store.insert(stack(STONE, "a", 1), false);
        assertThat(store.getTypeCount(), is(3));
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(STONE, "a", 6), stack(STONE, "b", 3))));
    }

    @Test
    public void testInsertDifferentTypesSeparate() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 5), false);
        assertThat(store.getTypeCount(), is(2));
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 5))));
    }

    @Test
    public void testInsertCapacityBoundary() {
        assertThat(store.insert(stack(STONE, 70), false), is(EMPTY_STACK));
        assertThat(store.insert(stack(DIRT, 30), false), is(EMPTY_STACK));
        assertThat(store.getUsed(), is(100L));
        assertThat(store.insert(stack(STONE, 1), false), is(stack(STONE, 1)));
        assertThat(store.insert(stack(SAND, 1), false), is(stack(SAND, 1)));
        assertThat(store.getTypeCount(), is(2));
        assertThat(store.getUsed(), is(100L));
    }

    @Test
    public void testInsertAboveCapacityReturnsRemainder() {
        store.insert(stack(STONE, 90), false);
        assertThat(store.insert(stack(STONE, "a", 25), false), is(stack(STONE, "a", 15)));
        assertThat(store.getUsed(), is(100L));
        assertThat(contents(store), is(List.of(stack(STONE, 90), stack(STONE, "a", 10))));
    }

    @Test
    public void testInsertZeroCapacity() {
        store = new IngredientStore<>(COMPONENT, 0);
        assertThat(store.insert(stack(STONE, 1), false), is(stack(STONE, 1)));
        assertThat(store.getTypeCount(), is(0));
    }

    @Test
    public void testInsertSimulateLeavesNoTrace() {
        store.insert(stack(STONE, 90), false);
        assertThat(store.insert(stack(DIRT, 25), true), is(stack(DIRT, 15)));
        assertThat(store.insert(stack(STONE, 5), true), is(EMPTY_STACK));
        assertThat(store.getUsed(), is(90L));
        assertThat(store.getTypeCount(), is(1));
        assertThat(contents(store), is(List.of(stack(STONE, 90))));
    }

    @Test
    public void testCountsBeyondInstanceMaximum() {
        store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        store.insert(stack(STONE, Integer.MAX_VALUE), false);
        store.insert(stack(STONE, Integer.MAX_VALUE), false);
        store.insert(stack(STONE, 10), false);
        long total = 2L * Integer.MAX_VALUE + 10;
        assertThat(store.getQuantity(stack(STONE, 1), TYPE), is(total));
        assertThat(store.getUsed(), is(total));
        assertThat(contents(store), is(List.of(stack(STONE, total))));

        // Extraction is capped to the maximum instance quantity
        assertThat(store.extract(stack(STONE, 1), TYPE, Long.MAX_VALUE, false), is(stack(STONE, Integer.MAX_VALUE)));
        assertThat(store.extract(Long.MAX_VALUE, false), is(stack(STONE, Integer.MAX_VALUE)));
        assertThat(store.getQuantity(stack(STONE, 1), TYPE), is(10L));
    }

    @Test
    public void testExtractExactQuantity() {
        store.insert(stack(STONE, 10), false);
        assertThat(store.extract(stack(STONE, 1), EXACT, 4, false), is(stack(STONE, 4)));
        assertThat(store.extract(stack(STONE, 1), EXACT, 7, false), is(EMPTY_STACK));
        assertThat(store.getQuantity(stack(STONE, 1), EXACT), is(6L));
        assertThat(store.extract(stack(STONE, 1), EXACT, 6, false), is(stack(STONE, 6)));
        assertThat(store.getTypeCount(), is(0));
        assertThat(store.getUsed(), is(0L));
    }

    @Test
    public void testExtractExactQuantityAboveInstanceMaximum() {
        store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        store.insert(stack(STONE, Integer.MAX_VALUE), false);
        store.insert(stack(STONE, Integer.MAX_VALUE), false);
        assertThat(store.extract(stack(STONE, 1), EXACT, Integer.MAX_VALUE + 1L, false), is(EMPTY_STACK));
        assertThat(store.getQuantity(stack(STONE, 1), EXACT), is(2L * Integer.MAX_VALUE));
    }

    @Test
    public void testExtractExactQuantityRequiresSingleEntry() {
        store.insert(stack(STONE, "a", 5), false);
        store.insert(stack(STONE, "b", 5), false);
        assertThat(store.extract(stack(STONE, 1), TYPE | QUANTITY, 6, false), is(EMPTY_STACK));
        assertThat(store.extract(stack(STONE, 1), TYPE | QUANTITY, 5, false), is(stack(STONE, "a", 5)));
    }

    @Test
    public void testExtractPartial() {
        store.insert(stack(STONE, 10), false);
        assertThat(store.extract(stack(STONE, 1), TYPE | DATA, 4, false), is(stack(STONE, 4)));
        assertThat(store.extract(stack(STONE, 1), TYPE | DATA, 20, false), is(stack(STONE, 6)));
        assertThat(store.getTypeCount(), is(0));
        assertThat(store.extract(stack(STONE, 1), TYPE | DATA, 20, false), is(EMPTY_STACK));
    }

    @Test
    public void testExtractIgnoresPrototypeQuantity() {
        store.insert(stack(STONE, 10), false);
        assertThat(store.extract(stack(STONE, 3), EXACT, 5, false), is(stack(STONE, 5)));
        assertThat(store.extract(stack(STONE, 300), TYPE | DATA, 2, false), is(stack(STONE, 2)));
    }

    @Test
    public void testExtractNonMatching() {
        store.insert(stack(STONE, 10), false);
        assertThat(store.extract(stack(DIRT, 1), TYPE, 5, false), is(EMPTY_STACK));
        assertThat(store.extract(stack(STONE, "a", 1), TYPE | DATA, 5, false), is(EMPTY_STACK));
        assertThat(store.extract(EMPTY_STACK, TYPE, 5, false), is(EMPTY_STACK));
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
    }

    @Test
    public void testExtractNonPositiveQuantity() {
        store.insert(stack(STONE, 10), false);
        assertThat(store.extract(stack(STONE, 1), TYPE, 0, false), is(EMPTY_STACK));
        assertThat(store.extract(stack(STONE, 1), TYPE, -1, false), is(EMPTY_STACK));
        assertThat(store.extract(0, false), is(EMPTY_STACK));
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
    }

    @Test
    public void testExtractSimulateLeavesNoTrace() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 10), false);
        assertThat(store.extract(stack(STONE, 1), TYPE, 10, true), is(stack(STONE, 10)));
        assertThat(store.extract(5, true), is(stack(STONE, 5)));
        assertThat(store.getUsed(), is(20L));
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 10))));
    }

    @Test
    public void testExtractAnyTakesFirstEntry() {
        store.insert(stack(DIRT, 3), false);
        store.insert(stack(STONE, 10), false);
        assertThat(store.extract(5, false), is(stack(DIRT, 3)));
        assertThat(store.extract(5, false), is(stack(STONE, 5)));
        assertThat(store.extract(stack(SAND, 1), ANY, 1, false), is(stack(STONE, 1)));
        assertThat(store.getUsed(), is(4L));
    }

    @Test
    public void testExtractPartialMatchTakesOneMatchingEntry() {
        store.insert(stack(DIRT, 3), false);
        store.insert(stack(STONE, "b", 4), false);
        store.insert(stack(STONE, "a", 5), false);
        TestStack first = store.extract(stack(STONE, "z", 1), TYPE, 10, false);
        TestStack second = store.extract(stack(STONE, "z", 1), TYPE, 10, false);
        assertThat(Set.of(first, second), is(Set.of(stack(STONE, "b", 4), stack(STONE, "a", 5))));
        assertThat(store.extract(stack(STONE, "z", 1), TYPE, 10, false), is(EMPTY_STACK));
        assertThat(store.extract(stack(SAND, "a", 1), DATA, 10, false), is(EMPTY_STACK));
    }

    @Test
    public void testContains() {
        store.insert(stack(STONE, "a", 5), false);
        store.insert(stack(DIRT, 3), false);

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
        store.insert(stack(STONE, 10), false);
        store.insert(stack(STONE, "a", 5), false);
        store.insert(stack(DIRT, "a", 3), false);

        assertThat(store.getQuantity(stack(STONE, 1), TYPE | DATA), is(10L));
        assertThat(store.getQuantity(stack(STONE, 99), EXACT), is(10L));
        assertThat(store.getQuantity(stack(STONE, 1), TYPE), is(15L));
        assertThat(store.getQuantity(stack(STONE, "a", 1), DATA), is(8L));
        assertThat(store.getQuantity(stack(STONE, 1), ANY), is(18L));
        assertThat(store.getQuantity(stack(SAND, 1), TYPE), is(0L));
    }

    @Test
    public void testClear() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 5), false);
        store.clear();
        assertThat(store.getUsed(), is(0L));
        assertThat(store.getTypeCount(), is(0));
        assertThat(contents(store), is(List.of()));
        assertThat(store.getQuantity(stack(STONE, 1), TYPE), is(0L));

        store.insert(stack(DIRT, 5), false);
        assertThat(contents(store), is(List.of(stack(DIRT, 5))));
        assertThat(store.getQuantity(stack(DIRT, 1), TYPE), is(5L));
    }

    @Test
    public void testSlotOrder() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 10), false);
        store.insert(stack(SAND, 10), false);
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 10), stack(SAND, 10))));

        // Merging and partial extraction keep the slot
        store.insert(stack(STONE, 5), false);
        store.extract(stack(DIRT, 1), TYPE, 4, false);
        assertThat(contents(store), is(List.of(stack(STONE, 15), stack(DIRT, 6), stack(SAND, 10))));

        // Full extraction moves the last entry into the freed slot, and re-insertion appends
        store.extract(stack(STONE, 1), TYPE, 15, false);
        assertThat(contents(store), is(List.of(stack(SAND, 10), stack(DIRT, 6))));
        store.insert(stack(STONE, 1), false);
        assertThat(contents(store), is(List.of(stack(SAND, 10), stack(DIRT, 6), stack(STONE, 1))));

        // Simulated operations do not affect the order
        store.extract(stack(SAND, 1), TYPE, 10, true);
        store.insert(stack(SAND, "a", 1), true);
        assertThat(contents(store), is(List.of(stack(SAND, 10), stack(DIRT, 6), stack(STONE, 1))));
    }

    @Test
    public void testRemovingLastSlotMovesNothing() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 10), false);
        store.extract(stack(DIRT, 1), TYPE, 10, false);
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
        store.extract(stack(STONE, 1), TYPE, 10, false);
        assertThat(contents(store), is(List.of()));
        store.insert(stack(SAND, 1), false);
        assertThat(contents(store), is(List.of(stack(SAND, 1))));
    }

    @Test
    public void testSlotAccessors() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(STONE, "a", 5), false);
        assertThat(store.getSlotPrototype(0), is(stack(STONE, 1)));
        assertThat(store.getSlotQuantity(0), is(10L));
        assertThat(store.getSlotPrototype(1), is(stack(STONE, "a", 1)));
        assertThat(store.getSlotQuantity(1), is(5L));

        store.extract(stack(STONE, 1), TYPE | DATA, 10, false);
        assertThat(store.getSlotPrototype(0), is(stack(STONE, "a", 1)));
        assertThat(store.getSlotQuantity(0), is(5L));
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotPrototype(1));
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotQuantity(1));
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotPrototype(-1));
    }

    @Test
    public void testSlotsAfterClear() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 10), false);
        store.clear();
        assertThrows(IndexOutOfBoundsException.class, () -> store.getSlotPrototype(0));
        store.insert(stack(SAND, 3), false);
        assertThat(store.getSlotPrototype(0), is(stack(SAND, 1)));
        assertThat(store.getSlotQuantity(0), is(3L));
    }

    @Test
    public void testRestoreIgnoresCapacity() {
        store.insert(stack(STONE, 90), false);
        store.restore(stack(DIRT, "a", 7), 50);
        store.restore(stack(STONE, 3), 20);
        assertThat(contents(store), is(List.of(stack(STONE, 110), stack(DIRT, "a", 50))));
        assertThat(store.getUsed(), is(160L));
        assertThat(store.getQuantity(stack(DIRT, 1), TYPE), is(50L));
        assertThat(store.insert(stack(STONE, 1), false), is(stack(STONE, 1)));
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

        store.insert(stack(STONE, 10), true);
        store.extract(stack(STONE, 1), TYPE, 5, true);
        store.extract(stack(DIRT, 1), TYPE, 5, false);
        store.insert(stack(EMPTY, 1), false);
        assertThat(calls[0], is(0));

        store.insert(stack(STONE, 10), false);
        store.extract(stack(STONE, 1), TYPE, 5, false);
        store.extract(1, false);
        store.restore(stack(DIRT, 1), 5);
        store.clear();
        assertThat(calls[0], is(5));

        store.clear();
        store.insert(stack(STONE, 200), false);
        store.insert(stack(STONE, 1), false);
        assertThat(calls[0], is(6));

        store.setModificationListener(null);
        store.extract(1, false);
        assertThat(calls[0], is(6));
    }

    @Test
    public void testIterateIsReadOnly() {
        store.insert(stack(STONE, 10), false);
        Iterator<Map.Entry<TestStack, Long>> it = store.iterate();
        Map.Entry<TestStack, Long> entry = it.next();
        assertThrows(UnsupportedOperationException.class, it::remove);
        assertThrows(UnsupportedOperationException.class, () -> entry.setValue(1L));
        assertThat(contents(store), is(List.of(stack(STONE, 10))));
    }

    @Test
    public void testIteratePrototypesHaveQuantityOne() {
        store.insert(stack(STONE, 10), false);
        assertThat(store.iterate().next().getKey(), is(stack(STONE, 1)));
    }

}
