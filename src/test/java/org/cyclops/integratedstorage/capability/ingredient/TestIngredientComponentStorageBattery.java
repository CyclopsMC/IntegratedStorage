package org.cyclops.integratedstorage.capability.ingredient;

import com.google.common.collect.Lists;
import net.minecraft.resources.Identifier;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.Change;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.IChangeListener;
import org.cyclops.cyclopscore.ingredient.collection.IIngredientCollection;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.battery.TestBatteryType;
import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.cyclops.integratedstorage.core.store.StoreOperations;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestIngredientComponentStorageBattery {

    private static final String REFUSED = "refused";
    private static final TestStack NONE = COMPONENT.getMatcher().getEmptyInstance();

    private IngredientStore<TestStack, Integer> store;
    private IngredientComponentStorageBattery<TestStack, Integer> storage;

    @BeforeEach
    public void beforeEach() {
        store = new IngredientStore<>(COMPONENT, 100);
        storage = new IngredientComponentStorageBattery<>(store, new BatteryType());
    }

    private static List<TestStack> list(Iterator<TestStack> iterator) {
        return Lists.newArrayList(iterator);
    }

    private static IngredientComponentStorageBattery.IInsertSettings voidOverflow(@Nullable LockedTypes<?> lockedTypes) {
        return new IngredientComponentStorageBattery.IInsertSettings() {
            @Nullable
            @Override
            public LockedTypes<?> getLockedTypes() {
                return lockedTypes;
            }

            @Override
            public boolean isVoidOverflow() {
                return true;
            }
        };
    }

    @Test
    public void testIteratorInSlotOrder() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 5), false);
        assertThat(list(storage.iterator()), is(List.of(stack(STONE, 10), stack(DIRT, 5))));
    }

    @Test
    public void testIteratorEnd() {
        StoreOperations.insert(store, stack(STONE, 1), false);
        Iterator<TestStack> it = storage.iterator();
        it.next();
        assertThat(it.hasNext(), is(false));
        assertThrows(NoSuchElementException.class, it::next);
    }

    @Test
    public void testIteratorSplitsCountsAboveMaximumQuantity() {
        store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        storage = new IngredientComponentStorageBattery<>(store, new BatteryType());
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        StoreOperations.insert(store, stack(STONE, 5), false);
        StoreOperations.insert(store, stack(DIRT, 1), false);
        assertThat(list(storage.iterator()), is(List.of(
                stack(STONE, Integer.MAX_VALUE), stack(STONE, Integer.MAX_VALUE), stack(STONE, 5), stack(DIRT, 1))));
    }

    @Test
    public void testIteratorFiltered() {
        StoreOperations.insert(store, stack(STONE, "a", 3), false);
        StoreOperations.insert(store, stack(DIRT, 2), false);
        StoreOperations.insert(store, stack(STONE, "b", 4), false);
        assertThat(list(storage.iterator(stack(STONE, 1), TYPE)), is(List.of(stack(STONE, "a", 3), stack(STONE, "b", 4))));
        assertThat(list(storage.iterator(stack(STONE, "b", 1), TYPE | DATA)), is(List.of(stack(STONE, "b", 4))));
        assertThat(list(storage.iterator(stack(SAND, 1), ANY)).size(), is(3));
        assertThat(list(storage.iterator(stack(STONE, 4), TYPE | QUANTITY)), is(List.of(stack(STONE, "b", 4))));
        assertThat(list(storage.iterator(stack(STONE, "a", 4), EXACT)), is(List.of()));
    }

    @Test
    public void testIteratorFilteredSplitsByQuantity() {
        store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        storage = new IngredientComponentStorageBattery<>(store, new BatteryType());
        StoreOperations.insert(store, stack(STONE, Integer.MAX_VALUE), false);
        StoreOperations.insert(store, stack(STONE, 5), false);
        assertThat(list(storage.iterator(stack(STONE, 5), EXACT)), is(List.of(stack(STONE, 5))));
        assertThat(list(storage.iterator(stack(STONE, 1), TYPE)), is(List.of(stack(STONE, Integer.MAX_VALUE), stack(STONE, 5))));
    }

    @Test
    public void testMaxQuantity() {
        assertThat(storage.getMaxQuantity(), is(100L));
    }

    @Test
    public void testInsert() {
        assertThat(storage.insert(stack(STONE, 30), true), is(NONE));
        assertThat(store.getTypeCount(), is(0));
        assertThat(storage.insert(stack(STONE, 130), false), is(stack(STONE, 30)));
        assertThat(store.getUsed(), is(100L));
    }

    @Test
    public void testInsertRefused() {
        RecordingListener listener = new RecordingListener();
        storage.addChangeListener(listener);
        TestStack refused = stack(STONE, REFUSED, 10);
        assertThat(storage.insert(refused, false), is(refused));
        assertThat(store.getTypeCount(), is(0));
        assertThat(listener.changes, is(0));
    }

    @Test
    public void testOverflowVoided() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(storage.isVoidOverflow(), is(false));
        assertThat(storage.isOverflowVoided(stack(STONE, 1)), is(false));

        BatteryType type = new BatteryType();
        storage = new IngredientComponentStorageBattery<>(store, type, voidOverflow(null));
        assertThat(storage.isVoidOverflow(), is(true));
        assertThat(storage.isOverflowVoided(stack(STONE, 1)), is(true));
        assertThat(storage.isOverflowVoided(stack(DIRT, 1)), is(false));
        assertThat(storage.isOverflowVoided(stack(STONE, REFUSED, 1)), is(false));

        storage = new IngredientComponentStorageBattery<>(store, type, voidOverflow(new LockedTypes<>(type, List.of(stack(DIRT, 1)))));
        assertThat(storage.isOverflowVoided(stack(STONE, 1)), is(true));
        assertThat(storage.isOverflowVoided(stack(DIRT, 1)), is(true));
        assertThat(storage.isOverflowVoided(stack(SAND, 1)), is(false));
    }

    @Test
    public void testExtractUsesPrototypeQuantityAsMaximum() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(storage.extract(stack(STONE, 4), TYPE, false), is(stack(STONE, 4)));
        assertThat(storage.extract(stack(STONE, 20), TYPE, false), is(stack(STONE, 6)));
        assertThat(store.getTypeCount(), is(0));
    }

    @Test
    public void testExtractExactQuantity() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(storage.extract(stack(STONE, 20), TYPE | QUANTITY, false), is(NONE));
        assertThat(storage.extract(stack(STONE, 10), TYPE | QUANTITY, true), is(stack(STONE, 10)));
        assertThat(store.getUsed(), is(10L));
    }

    @Test
    public void testExtractAny() {
        StoreOperations.insert(store, stack(STONE, 10), false);
        StoreOperations.insert(store, stack(DIRT, 10), false);
        assertThat(storage.extract(4, false), is(stack(STONE, 4)));
        assertThat(store.getUsed(), is(16L));
    }

    @Test
    public void testChangeListenersAreRegisteredOnTheStore() {
        RecordingListener listener = new RecordingListener();
        storage.addChangeListener(listener);
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(listener.changes, is(1));
        storage.removeChangeListener(listener);
        StoreOperations.insert(store, stack(STONE, 10), false);
        assertThat(listener.changes, is(1));
    }

    private static class RecordingListener implements IChangeListener<TestStack, Integer> {
        private int changes;

        @Override
        public void onChange(Change change, IIngredientCollection<TestStack, Integer> instances) {
            changes++;
        }
    }

    private static class BatteryType extends TestBatteryType {
        public BatteryType() {
            super(Identifier.parse("integratedstorage:test"), COMPONENT, 100);
        }

        @Override
        public boolean canStore(TestStack instance) {
            return !instance.data().equals(REFUSED);
        }
    }

}
