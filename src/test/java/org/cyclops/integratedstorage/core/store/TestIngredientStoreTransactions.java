package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.ImmutableMultiset;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.Change;
import org.cyclops.integratedstorage.core.store.TestIngredientStoreChanges.Event;
import org.cyclops.integratedstorage.core.store.TestIngredientStoreChanges.RecordingListener;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.cyclops.integratedstorage.core.store.TestIngredientStore.contents;
import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * Tests for the transactional operations of {@link IngredientStore}.
 * @author rubensworks
 */
public class TestIngredientStoreTransactions {

    private static final TestType GRAVEL = TestType.of("gravel");
    private static final TestStack NONE = COMPONENT.getMatcher().getEmptyInstance();

    private IngredientStore<TestStack, Integer> store;
    private RecordingListener listener;
    private int modifications;

    @BeforeEach
    public void beforeEach() {
        store = new IngredientStore<>(COMPONENT, 100, new StoreCapacityPolicyTypeOverhead<>(3));
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 5), false);
        store.insert(stack(SAND, 7), false);
        listener = new RecordingListener();
        store.addChangeListener(listener);
        modifications = 0;
        store.setModificationListener(() -> modifications++);
    }

    private static Event addition(TestStack instance) {
        return new Event(Change.ADDITION, ImmutableMultiset.of(instance));
    }

    private static Event deletion(TestStack instance) {
        return new Event(Change.DELETION, ImmutableMultiset.of(instance));
    }

    private void assertUnchanged(long modificationCount) {
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 5), stack(SAND, 7))));
        assertThat(store.getUsed(), is(22L + 3 * 3));
        assertThat(store.getTypeCount(), is(3));
        assertThat(store.getModificationCount(), is(modificationCount));
        assertThat(store.getQuantity(stack(DIRT, 1), TYPE), is(5L));
        assertThat(store.getQuantity(stack(GRAVEL, 1), TYPE), is(0L));
        assertThat(listener.events, is(List.of()));
        assertThat(modifications, is(0));
    }

    @Test
    public void testCommit() {
        try (Transaction tx = Transaction.openRoot()) {
            assertThat(store.insert(stack(GRAVEL, 4), tx), is(NONE));
            assertThat(store.extract(stack(STONE, 1), TYPE, 3, tx), is(stack(STONE, 3)));
            assertThat(contents(store), is(List.of(stack(STONE, 7), stack(DIRT, 5), stack(SAND, 7), stack(GRAVEL, 4))));
            assertThat(listener.events, is(List.of()));
            tx.commit();
        }
        assertThat(contents(store), is(List.of(stack(STONE, 7), stack(DIRT, 5), stack(SAND, 7), stack(GRAVEL, 4))));
        assertThat(listener.events, is(List.of(
                deletion(stack(STONE, 3)),
                addition(stack(GRAVEL, 4)))));
        assertThat(modifications, is(1));
    }

    @Test
    public void testAbortRestoresContentsAndSlotOrder() {
        long modificationCount = store.getModificationCount();
        try (Transaction tx = Transaction.openRoot()) {
            // Removing the first slot moves the last slot into it
            assertThat(store.extract(stack(STONE, 1), TYPE, 10, tx), is(stack(STONE, 10)));
            store.insert(stack(GRAVEL, 2), tx);
            store.extract(stack(SAND, 1), TYPE, 7, tx);
            store.insert(stack(STONE, 1), tx);
            store.extract(2, tx);
        }
        assertUnchanged(modificationCount);
    }

    @Test
    public void testAbortedNestedTransaction() {
        try (Transaction tx = Transaction.openRoot()) {
            store.insert(stack(GRAVEL, 2), tx);
            try (Transaction nested = Transaction.open(tx)) {
                store.extract(stack(STONE, 1), TYPE, 10, nested);
                store.insert(stack(DIRT, 3), nested);
            }
            assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 5), stack(SAND, 7), stack(GRAVEL, 2))));
            tx.commit();
        }
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 5), stack(SAND, 7), stack(GRAVEL, 2))));
        assertThat(listener.events, is(List.of(addition(stack(GRAVEL, 2)))));
        assertThat(modifications, is(1));
    }

    @Test
    public void testCommittedNestedTransactionInAbortedRoot() {
        long modificationCount = store.getModificationCount();
        try (Transaction tx = Transaction.openRoot()) {
            try (Transaction nested = Transaction.open(tx)) {
                store.extract(stack(DIRT, 1), TYPE, 5, nested);
                store.insert(stack(GRAVEL, 2), nested);
                nested.commit();
            }
            assertThat(contents(store), is(List.of(stack(STONE, 10), stack(SAND, 7), stack(GRAVEL, 2))));
        }
        assertUnchanged(modificationCount);
    }

    @Test
    public void testSimulationDoesNotJoinTransaction() {
        long modificationCount = store.getModificationCount();
        try (Transaction tx = Transaction.openRoot()) {
            assertThat(store.insert(stack(GRAVEL, 2), true), is(NONE));
            tx.commit();
        }
        assertUnchanged(modificationCount);
    }

    @Test
    public void testCapacityIsCheckedWithinTransaction() {
        try (Transaction tx = Transaction.openRoot()) {
            // 100 - 31 used leaves room for 66 units after the type overhead
            assertThat(store.insert(stack(GRAVEL, 70), tx), is(stack(GRAVEL, 4)));
            assertThat(store.insert(stack(STONE, 1), tx), is(stack(STONE, 1)));
        }
        assertThat(store.insert(stack(STONE, 1), false), is(NONE));
    }

    @Test
    public void testRandomAbortsRestoreState() {
        Random random = new Random(42);
        List<TestType> types = List.of(STONE, DIRT, SAND, GRAVEL);
        for (int round = 0; round < 200; round++) {
            List<TestStack> before = contents(store);
            long used = store.getUsed();
            boolean commit = random.nextBoolean();
            try (Transaction tx = Transaction.openRoot()) {
                for (int op = 0; op < 10; op++) {
                    TestType type = types.get(random.nextInt(types.size()));
                    try (Transaction nested = Transaction.open(tx)) {
                        if (random.nextBoolean()) {
                            store.insert(stack(type, 1 + random.nextInt(8)), nested);
                        } else {
                            store.extract(stack(type, 1), TYPE, 1 + random.nextInt(8), nested);
                        }
                        if (random.nextInt(3) > 0) {
                            nested.commit();
                        }
                    }
                }
                if (commit) {
                    tx.commit();
                }
            }
            if (!commit) {
                assertThat("round " + round, contents(store), is(before));
                assertThat("round " + round, store.getUsed(), is(used));
            }
            long expectedUsed = 3L * store.getTypeCount() + contents(store).stream().mapToLong(TestStack::count).sum();
            assertThat("round " + round, store.getUsed(), is(expectedUsed));
        }
    }

}
