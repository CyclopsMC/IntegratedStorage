package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Lists;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestType;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestStableSlotLayout {

    private static final int EXACT_NO_QUANTITY = TYPE | DATA;
    private static final TestType GRAVEL = TestType.of("gravel");
    private static final TestType CLAY = TestType.of("clay");

    private IngredientStore<TestStack, Integer> store;
    private StableSlotLayout<TestStack> layout;

    @Before
    public void beforeEach() {
        store = new IngredientStore<>(COMPONENT, 1000);
        layout = new StableSlotLayout<>(store);
    }

    private void insert(TestType type, long count) {
        store.insert(stack(type, count), false);
    }

    private void extract(TestType type, long count) {
        store.extract(stack(type, 1), EXACT_NO_QUANTITY, count, false);
    }

    // Each slot as "type=count", or "-" for an empty slot
    private List<String> slots() {
        List<String> slots = Lists.newArrayList();
        for (int slot = 0; slot < layout.size(); slot++) {
            TestStack prototype = layout.getPrototype(slot);
            slots.add(prototype == null ? "-" : prototype.type() + "=" + layout.getQuantity(slot));
        }
        return slots;
    }

    @Test
    public void testEmpty() {
        assertThat(layout.size(), is(0));
        assertThat(layout.getPrototype(0), nullValue());
        assertThat(layout.getPrototype(-1), nullValue());
        assertThat(layout.getQuantity(0), is(0L));
    }

    @Test
    public void testInsertionOrder() {
        insert(STONE, 10);
        insert(DIRT, 20);
        insert(SAND, 30);
        assertThat(slots(), is(List.of("stone=10", "dirt=20", "sand=30")));
    }

    @Test
    public void testQuantitiesFollowTheStore() {
        insert(STONE, 10);
        insert(DIRT, 20);
        assertThat(slots(), is(List.of("stone=10", "dirt=20")));
        insert(STONE, 5);
        extract(DIRT, 15);
        assertThat(slots(), is(List.of("stone=15", "dirt=5")));
    }

    @Test
    public void testRemovedTypeLeavesAnEmptySlot() {
        insert(STONE, 10);
        insert(DIRT, 20);
        insert(SAND, 30);
        assertThat(layout.size(), is(3));
        extract(STONE, 10);
        assertThat(slots(), is(List.of("-", "dirt=20", "sand=30")));
    }

    @Test
    public void testOtherSlotsFollowTheStoreAfterRemoval() {
        insert(STONE, 10);
        insert(DIRT, 20);
        insert(SAND, 30);
        insert(GRAVEL, 40);
        assertThat(layout.size(), is(4));
        // The store moves gravel into the store slot of dirt
        extract(DIRT, 20);
        assertThat(slots(), is(List.of("stone=10", "-", "sand=30", "gravel=40")));
        extract(GRAVEL, 1);
        assertThat(slots(), is(List.of("stone=10", "-", "sand=30", "gravel=39")));
    }

    @Test
    public void testNewTypeTakesAnEarlierEmptySlot() {
        insert(STONE, 10);
        insert(DIRT, 20);
        insert(SAND, 30);
        assertThat(layout.size(), is(3));
        extract(STONE, 10);
        assertThat(layout.size(), is(3));
        insert(GRAVEL, 40);
        assertThat(slots(), is(List.of("gravel=40", "dirt=20", "sand=30")));
    }

    @Test
    public void testNewTypeDoesNotTakeASlotEmptiedInTheSameUpdate() {
        insert(STONE, 10);
        insert(DIRT, 20);
        insert(SAND, 30);
        assertThat(layout.size(), is(3));
        extract(STONE, 10);
        insert(GRAVEL, 40);
        assertThat(slots(), is(List.of("-", "dirt=20", "sand=30", "gravel=40")));
        insert(CLAY, 50);
        assertThat(slots(), is(List.of("clay=50", "dirt=20", "sand=30", "gravel=40")));
    }

    @Test
    public void testTrailingEmptySlotsAreDropped() {
        insert(STONE, 10);
        insert(DIRT, 20);
        insert(SAND, 30);
        assertThat(layout.size(), is(3));
        extract(DIRT, 20);
        assertThat(slots(), is(List.of("stone=10", "-", "sand=30")));
        extract(SAND, 30);
        assertThat(slots(), is(List.of("stone=10")));
        extract(STONE, 10);
        assertThat(layout.size(), is(0));
    }

    @Test
    public void testClear() {
        insert(STONE, 10);
        insert(DIRT, 20);
        assertThat(layout.size(), is(2));
        store.clear();
        assertThat(layout.size(), is(0));
        insert(SAND, 30);
        assertThat(slots(), is(List.of("sand=30")));
    }

    @Test
    public void testQuantityChangesDoNotRescanTheStore() {
        int[] reads = new int[1];
        store = new IngredientStore<>(COMPONENT, 1000) {
            @Override
            public TestStack getSlotPrototype(int slot) {
                reads[0]++;
                return super.getSlotPrototype(slot);
            }
        };
        layout = new StableSlotLayout<>(store);
        insert(STONE, 10);
        insert(DIRT, 20);
        assertThat(slots(), is(List.of("stone=10", "dirt=20")));
        reads[0] = 0;
        insert(STONE, 5);
        extract(DIRT, 15);
        assertThat(slots(), is(List.of("stone=15", "dirt=5")));
        assertThat(reads[0], is(0));
    }

    @Test
    public void testRepeatedExtractionFromOneSlotOnlyGivesItsType() {
        insert(STONE, 10);
        insert(DIRT, 100);
        insert(SAND, 100);
        // Like callers that keep extracting from a slot until they have what they asked for
        long extracted = 0;
        while (extracted < 64) {
            TestStack prototype = layout.getPrototype(0);
            if (prototype == null) {
                break;
            }
            TestStack stack = store.extract(prototype, EXACT_NO_QUANTITY, Math.min(64 - extracted, 16), false);
            if (stack.count() == 0) {
                break;
            }
            assertThat(stack.type(), is(STONE));
            extracted += stack.count();
        }
        assertThat(extracted, is(10L));
        assertThat(slots(), is(List.of("-", "dirt=100", "sand=100")));
    }

}
