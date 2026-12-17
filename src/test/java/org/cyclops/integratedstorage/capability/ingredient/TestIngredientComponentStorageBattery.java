package org.cyclops.integratedstorage.capability.ingredient;

import com.google.common.collect.Lists;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.Change;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter.IChangeListener;
import org.cyclops.cyclopscore.ingredient.collection.IIngredientCollection;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.Before;
import org.junit.Test;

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

    @Before
    public void beforeEach() {
        store = new IngredientStore<>(COMPONENT, 100);
        storage = new IngredientComponentStorageBattery<>(store, new BatteryType());
    }

    private static List<TestStack> list(Iterator<TestStack> iterator) {
        return Lists.newArrayList(iterator);
    }

    @Test
    public void testIteratorInSlotOrder() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 5), false);
        assertThat(list(storage.iterator()), is(List.of(stack(STONE, 10), stack(DIRT, 5))));
    }

    @Test
    public void testIteratorEnd() {
        store.insert(stack(STONE, 1), false);
        Iterator<TestStack> it = storage.iterator();
        it.next();
        assertThat(it.hasNext(), is(false));
        assertThrows(NoSuchElementException.class, it::next);
    }

    @Test
    public void testIteratorSplitsCountsAboveMaximumQuantity() {
        store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        storage = new IngredientComponentStorageBattery<>(store, new BatteryType());
        store.insert(stack(STONE, Integer.MAX_VALUE), false);
        store.insert(stack(STONE, Integer.MAX_VALUE), false);
        store.insert(stack(STONE, 5), false);
        store.insert(stack(DIRT, 1), false);
        assertThat(list(storage.iterator()), is(List.of(
                stack(STONE, Integer.MAX_VALUE), stack(STONE, Integer.MAX_VALUE), stack(STONE, 5), stack(DIRT, 1))));
    }

    @Test
    public void testIteratorFiltered() {
        store.insert(stack(STONE, "a", 3), false);
        store.insert(stack(DIRT, 2), false);
        store.insert(stack(STONE, "b", 4), false);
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
        store.insert(stack(STONE, Integer.MAX_VALUE), false);
        store.insert(stack(STONE, 5), false);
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
    public void testExtractUsesPrototypeQuantityAsMaximum() {
        store.insert(stack(STONE, 10), false);
        assertThat(storage.extract(stack(STONE, 4), TYPE, false), is(stack(STONE, 4)));
        assertThat(storage.extract(stack(STONE, 20), TYPE, false), is(stack(STONE, 6)));
        assertThat(store.getTypeCount(), is(0));
    }

    @Test
    public void testExtractExactQuantity() {
        store.insert(stack(STONE, 10), false);
        assertThat(storage.extract(stack(STONE, 20), TYPE | QUANTITY, false), is(NONE));
        assertThat(storage.extract(stack(STONE, 10), TYPE | QUANTITY, true), is(stack(STONE, 10)));
        assertThat(store.getUsed(), is(10L));
    }

    @Test
    public void testExtractAny() {
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 10), false);
        assertThat(storage.extract(4, false), is(stack(STONE, 4)));
        assertThat(store.getUsed(), is(16L));
    }

    @Test
    public void testChangeListenersAreRegisteredOnTheStore() {
        RecordingListener listener = new RecordingListener();
        storage.addChangeListener(listener);
        store.insert(stack(STONE, 10), false);
        assertThat(listener.changes, is(1));
        storage.removeChangeListener(listener);
        store.insert(stack(STONE, 10), false);
        assertThat(listener.changes, is(1));
    }

    private static class RecordingListener implements IChangeListener<TestStack, Integer> {
        private int changes;

        @Override
        public void onChange(Change change, IIngredientCollection<TestStack, Integer> instances) {
            changes++;
        }
    }

    private static class BatteryType implements IBatteryType<TestStack, Integer> {
        @Override
        public ResourceLocation getId() {
            return ResourceLocation.parse("integratedstorage:test");
        }

        @Override
        public IngredientComponent<TestStack, Integer> getIngredientComponent() {
            return COMPONENT;
        }

        @Override
        public long getBaseCapacity() {
            return 100;
        }

        @Override
        public IStoreCapacityPolicy<TestStack> getCapacityPolicy() {
            return IStoreCapacityPolicy.ofTypeOverhead(0);
        }

        @Override
        public Component formatQuantity(long quantity) {
            return Component.literal(String.valueOf(quantity));
        }

        @Override
        public boolean canStore(TestStack instance) {
            return !instance.data().equals(REFUSED);
        }
    }

}
