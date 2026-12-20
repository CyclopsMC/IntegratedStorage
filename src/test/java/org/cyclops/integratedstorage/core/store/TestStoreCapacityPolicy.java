package org.cyclops.integratedstorage.core.store;

import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.cyclops.integratedstorage.core.store.TestIngredientStore.contents;
import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.instanceOf;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestStoreCapacityPolicy {

    private static final TestStack EMPTY_STACK = COMPONENT.getMatcher().getEmptyInstance();

    @Test
    public void testQuantityPolicy() {
        IStoreCapacityPolicy<TestStack> policy = StoreCapacityPolicyQuantity.getInstance();
        assertThat(policy.getUnitCost(stack(STONE, 1)), is(1L));
        assertThat(policy.getTypeOverhead(), is(0L));
    }

    @Test
    public void testDefaultPolicyIsQuantity() {
        assertThat(new IngredientStore<>(COMPONENT, 10).getCapacityPolicy(), sameInstance(StoreCapacityPolicyQuantity.getInstance()));
    }

    @Test
    public void testOfTypeOverhead() {
        assertThat(IStoreCapacityPolicy.ofTypeOverhead(0), sameInstance(StoreCapacityPolicyQuantity.getInstance()));
        IStoreCapacityPolicy<TestStack> policy = IStoreCapacityPolicy.ofTypeOverhead(8);
        assertThat(policy, instanceOf(StoreCapacityPolicyTypeOverhead.class));
        assertThat(policy.getUnitCost(stack(STONE, 1)), is(1L));
        assertThat(policy.getTypeOverhead(), is(8L));
    }

    @Test
    public void testTypeOverheadNegative() {
        assertThrows(IllegalArgumentException.class, () -> new StoreCapacityPolicyTypeOverhead<>(-1));
    }

    @Test
    public void testStoreWithTypeOverhead() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 100, new StoreCapacityPolicyTypeOverhead<>(10));

        assertThat(StoreOperations.insert(store, stack(STONE, 50), false), is(EMPTY_STACK));
        assertThat(store.getUsed(), is(60L));

        // A new type pays the overhead
        assertThat(StoreOperations.insert(store, stack(DIRT, 50), false), is(stack(DIRT, 20)));
        assertThat(store.getUsed(), is(100L));

        // An existing type does not pay the overhead again
        StoreOperations.extract(store, stack(STONE, 1), TYPE, 5, false);
        assertThat(store.getUsed(), is(95L));
        assertThat(StoreOperations.insert(store, stack(STONE, 10), false), is(stack(STONE, 5)));
        assertThat(store.getUsed(), is(100L));

        // Removing a type frees its overhead
        StoreOperations.extract(store, stack(DIRT, 1), TYPE, 30, false);
        assertThat(store.getUsed(), is(60L));
        assertThat(contents(store), is(List.of(stack(STONE, 50))));
    }

    @Test
    public void testStoreWithTypeOverheadNoRoomForNewType() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 100, new StoreCapacityPolicyTypeOverhead<>(10));
        StoreOperations.insert(store, stack(STONE, 80), false);

        // Only the overhead fits, so nothing can be inserted
        assertThat(StoreOperations.insert(store, stack(DIRT, 1), false), is(stack(DIRT, 1)));
        assertThat(store.getTypeCount(), is(1));
        assertThat(StoreOperations.insert(store, stack(STONE, 10), false), is(EMPTY_STACK));

        // A type overhead above the free capacity
        store = new IngredientStore<>(COMPONENT, 5, new StoreCapacityPolicyTypeOverhead<>(10));
        assertThat(StoreOperations.insert(store, stack(DIRT, 1), false), is(stack(DIRT, 1)));
        assertThat(store.getUsed(), is(0L));
    }

    @Test
    public void testStoreWithTypeOverheadClear() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 100, new StoreCapacityPolicyTypeOverhead<>(10));
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 10), false);
        store.clear();
        assertThat(store.getUsed(), is(0L));
    }

    @Test
    public void testStoreWithUnitCost() {
        IStoreCapacityPolicy<TestStack> policy = new IStoreCapacityPolicy<>() {
            @Override
            public long getUnitCost(TestStack prototype) {
                return prototype.type() == STONE ? 3 : 1;
            }

            @Override
            public long getTypeOverhead() {
                return 0;
            }
        };
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 100, policy);

        assertThat(StoreOperations.insert(store, stack(STONE, 40), false), is(stack(STONE, 7)));
        assertThat(store.getUsed(), is(99L));
        assertThat(StoreOperations.insert(store, stack(DIRT, 5), false), is(stack(DIRT, 4)));
        assertThat(store.getUsed(), is(100L));

        StoreOperations.extract(store, stack(STONE, 1), TYPE, 3, false);
        assertThat(store.getUsed(), is(91L));
        assertThat(StoreOperations.extract(store, stack(STONE, 1), TYPE, 100, false), is(stack(STONE, 30)));
        assertThat(store.getUsed(), is(1L));
    }

}
