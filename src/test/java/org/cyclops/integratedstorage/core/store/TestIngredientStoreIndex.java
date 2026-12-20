package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.cyclops.integratedstorage.core.store.TestIngredientStore.contents;
import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the lookup strategies of {@link IngredientStore}.
 * @author rubensworks
 */
public class TestIngredientStoreIndex {

    private static final int TYPES = 50;
    private static final int VARIANTS = 200;
    private static final int[] ALL_CONDITIONS = { ANY, TYPE, DATA, QUANTITY, TYPE | DATA, TYPE | QUANTITY, DATA | QUANTITY, EXACT };

    private CountingStore store;

    private static TestType type(int i) {
        return TestType.of("type" + i);
    }

    private static Set<TestStack> matching(IIngredientStore<TestStack, Integer> store, TestStack prototype, int condition) {
        Set<TestStack> matching = Sets.newHashSet();
        Iterator<Map.Entry<TestStack, Long>> it = store.iterate(prototype, condition);
        while (it.hasNext()) {
            Map.Entry<TestStack, Long> entry = it.next();
            matching.add(entry.getKey().withCount(entry.getValue()));
        }
        return matching;
    }

    @BeforeEach
    public void beforeEach() {
        store = new CountingStore(Long.MAX_VALUE);
        for (int variant = 0; variant < VARIANTS; variant++) {
            for (int i = 0; i < TYPES; i++) {
                StoreOperations.insert(store, stack(type(i), "v" + variant, 10), false);
            }
        }
        assertThat(store.getTypeCount(), is(TYPES * VARIANTS));
        store.visits = 0;
    }

    @Test
    public void testExactMatchUsesPrimaryMap() {
        assertThat(StoreOperations.extract(store, stack(type(7), "v150", 1), TYPE | DATA, 3, false), is(stack(type(7), "v150", 3)));
        assertThat(store.getQuantity(stack(type(7), "v150", 1), EXACT), is(7L));
        assertThat(store.contains(stack(type(7), "v150", 7), EXACT), is(true));
        assertThat(store.visits, is(0));
    }

    @Test
    public void testPartialMatchUsesIndex() {
        // The first variant of the type is the first match
        assertThat(StoreOperations.extract(store, stack(type(7), 1), TYPE, 3, false), is(stack(type(7), "v0", 3)));
        assertThat(store.visits, is(1));

        // Only the variants of the type are visited, not all entries
        store.visits = 0;
        assertThat(store.getQuantity(stack(type(7), 1), TYPE), is(VARIANTS * 10L - 3));
        assertThat(store.visits, is(VARIANTS));

        store.visits = 0;
        assertThat(StoreOperations.extract(store, stack(type(7), 1), TYPE | QUANTITY, 10, false), is(stack(type(7), "v1", 10)));
        assertThat(store.visits, is(1));
    }

    @Test
    public void testIterateUsesIndexes() {
        assertThat(matching(store, stack(type(7), "v150", 1), EXACT), is(Set.of(stack(type(7), "v150", 10))));
        assertThat(store.visits, is(0));

        assertThat(matching(store, stack(type(7), 1), TYPE | QUANTITY).size(), is(VARIANTS));
        assertThat(store.visits, is(VARIANTS));

        store.visits = 0;
        assertThat(matching(store, stack(type(7), "v150", 1), DATA).size(), is(TYPES));
        assertThat(store.visits, is(TYPES * VARIANTS));

        assertThat(matching(store, stack(type(7), "missing", 1), TYPE | DATA), is(Set.of()));
    }

    @Test
    public void testPartialMatchIndexAfterRemovals() {
        for (int variant = 0; variant < VARIANTS - 1; variant++) {
            StoreOperations.extract(store, stack(type(7), "v" + variant, 1), TYPE | DATA, 10, false);
        }
        store.visits = 0;
        assertThat(store.getQuantity(stack(type(7), 1), TYPE), is(10L));
        assertThat(store.visits, is(1));

        store.visits = 0;
        assertThat(StoreOperations.extract(store, stack(type(7), 1), TYPE, 10, false), is(stack(type(7), "v" + (VARIANTS - 1), 10)));
        assertThat(store.visits, is(1));

        store.visits = 0;
        assertThat(StoreOperations.extract(store, stack(type(7), 1), TYPE, 10, false), is(COMPONENT.getMatcher().getEmptyInstance()));
        assertThat(store.visits, is(0));
    }

    @Test
    public void testPartialMatchIndexAfterClear() {
        store.clear();
        StoreOperations.insert(store, stack(type(7), "v3", 10), false);
        store.visits = 0;
        assertThat(store.getQuantity(stack(type(7), 1), TYPE), is(10L));
        assertThat(store.visits, is(1));
    }

    @Test
    public void testAnyMatchTakesFirstEntry() {
        assertThat(StoreOperations.extract(store, stack(type(3), 1), ANY, 3, false), is(stack(type(0), "v0", 3)));
        assertThat(store.visits, is(1));
    }

    @Test
    public void testDataOnlyMatchScans() {
        assertThat(StoreOperations.extract(store, stack(type(3), "v199", 1), DATA, 3, false), is(stack(type(0), "v199", 3)));
        assertTrue(store.visits <= TYPES * VARIANTS);
        assertThat(store.getQuantity(stack(type(3), "v199", 1), DATA), is(TYPES * 10L - 3));
    }

    @Test
    public void testAllConditionsAgainstNaiveModel() {
        Random random = new Random(42);
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 500);
        NaiveStore model = new NaiveStore(500);
        TestType[] types = { STONE, DIRT, SAND };
        String[] data = { "", "a", "b" };

        for (int i = 0; i < 20000; i++) {
            TestStack prototype = stack(types[random.nextInt(types.length)], data[random.nextInt(data.length)], 1 + random.nextInt(40));
            int condition = ALL_CONDITIONS[random.nextInt(ALL_CONDITIONS.length)];
            boolean simulate = random.nextInt(4) == 0;
            int operation = random.nextInt(100);
            String context = "Operation " + i + " " + operation + " on " + prototype + " with " + condition;
            if (operation < 45) {
                assertThat(context, StoreOperations.insert(store, prototype, simulate), is(model.insert(prototype, simulate)));
            } else if (operation < 85) {
                long quantity = random.nextInt(50);
                TestStack extracted = StoreOperations.extract(store, prototype, condition, quantity, simulate);
                assertThat(context, extracted, is(model.extract(prototype, condition, quantity, simulate, extracted)));
            } else if (operation < 95) {
                assertThat(context, store.getQuantity(prototype, condition), is(model.getQuantity(prototype, condition)));
                assertThat(context, store.contains(prototype, condition), is(model.contains(prototype, condition)));
                assertThat(context, matching(store, prototype, condition), is(model.matching(prototype, condition)));
            } else if (operation < 99) {
                long quantity = random.nextInt(50);
                assertThat(context, StoreOperations.extract(store, quantity, simulate), is(model.extract(stack(STONE, 1), ANY, quantity, simulate, COMPONENT.getMatcher().getEmptyInstance())));
            } else {
                store.clear();
                model.entries.clear();
            }
            assertThat(context, contents(store), is(model.entries));
            assertThat(context, store.getUsed(), is(model.getUsed()));
            assertThat(context, store.getTypeCount(), is(model.entries.size()));
            for (int slot = 0; slot < model.entries.size(); slot++) {
                assertThat(context, store.getSlotPrototype(slot), is(model.entries.get(slot).withCount(1)));
                assertThat(context, store.getSlotQuantity(slot), is(model.entries.get(slot).count()));
            }
        }
    }

    /**
     * A store that counts how many entries are matched outside the primary map.
     */
    public static class CountingStore extends IngredientStore<TestStack, Integer> {

        public int visits;

        public CountingStore(long capacity) {
            super(COMPONENT, capacity);
        }

        @Override
        protected boolean matchesEntry(TestStack prototype, TestStack storedPrototype, Integer matchCondition) {
            visits++;
            return super.matchesEntry(prototype, storedPrototype, matchCondition);
        }
    }

    /**
     * A straightforward list-based implementation of the store semantics, where list indexes are slots.
     */
    public static class NaiveStore {

        private final long capacity;
        public final List<TestStack> entries = Lists.newArrayList();

        public NaiveStore(long capacity) {
            this.capacity = capacity;
        }

        public long getUsed() {
            return entries.stream().mapToLong(TestStack::count).sum();
        }

        public Set<TestStack> matching(TestStack prototype, int condition) {
            Set<TestStack> matching = Sets.newHashSet();
            for (TestStack entry : entries) {
                if (COMPONENT.getMatcher().matches(prototype, entry, condition & ~QUANTITY)) {
                    matching.add(entry);
                }
            }
            return matching;
        }

        private int indexOf(TestStack prototype) {
            for (int i = 0; i < entries.size(); i++) {
                if (COMPONENT.getMatcher().matches(prototype, entries.get(i), TYPE | DATA)) {
                    return i;
                }
            }
            return -1;
        }

        public TestStack insert(TestStack instance, boolean simulate) {
            long accepted = Math.min(instance.count(), capacity - getUsed());
            if (!simulate && accepted > 0) {
                int index = indexOf(instance);
                if (index < 0) {
                    entries.add(instance.withCount(accepted));
                } else {
                    entries.set(index, instance.withCount(entries.get(index).count() + accepted));
                }
            }
            return accepted == instance.count() ? COMPONENT.getMatcher().getEmptyInstance() : instance.withCount(instance.count() - accepted);
        }

        /**
         * Extract from the given preferred entry if it is a valid choice, and from the first valid entry otherwise.
         */
        public TestStack extract(TestStack prototype, int condition, long maxQuantity, boolean simulate, TestStack preferred) {
            boolean exact = (condition & QUANTITY) != 0;
            int chosen = -1;
            for (int i = 0; i < entries.size(); i++) {
                TestStack entry = entries.get(i);
                if (maxQuantity > 0 && COMPONENT.getMatcher().matches(prototype, entry, condition & ~QUANTITY)
                        && (!exact || entry.count() >= maxQuantity)) {
                    if (chosen < 0) {
                        chosen = i;
                    }
                    if (COMPONENT.getMatcher().matches(preferred, entry, TYPE | DATA)) {
                        chosen = i;
                        break;
                    }
                }
            }
            if (chosen < 0) {
                return COMPONENT.getMatcher().getEmptyInstance();
            }
            TestStack entry = entries.get(chosen);
            long quantity = Math.min(maxQuantity, entry.count());
            if (!simulate) {
                if (quantity == entry.count()) {
                    TestStack last = entries.remove(entries.size() - 1);
                    if (chosen < entries.size()) {
                        entries.set(chosen, last);
                    }
                } else {
                    entries.set(chosen, entry.withCount(entry.count() - quantity));
                }
            }
            return entry.withCount(quantity);
        }

        public long getQuantity(TestStack prototype, int condition) {
            return entries.stream()
                    .filter(entry -> COMPONENT.getMatcher().matches(prototype, entry, condition & ~QUANTITY))
                    .mapToLong(TestStack::count)
                    .sum();
        }

        public boolean contains(TestStack prototype, int condition) {
            long minCount = (condition & QUANTITY) != 0 ? prototype.count() : 1;
            return entries.stream().anyMatch(entry -> COMPONENT.getMatcher().matches(prototype, entry, condition & ~QUANTITY)
                    && entry.count() >= minCount);
        }
    }

}
