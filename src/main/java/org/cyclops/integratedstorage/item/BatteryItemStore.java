package org.cyclops.integratedstorage.item;

import net.minecraft.world.item.ItemStack;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.battery.StagedChanges;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreMeta;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.CreativeIngredientStore;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import com.google.common.collect.Lists;
import com.google.common.collect.MapMaker;
import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The store of a battery item, as seen through its capabilities.
 *
 * The item's store is resolved on every call, so that this follows the item when its store changes.
 * Items without a store get one on their first insert.
 * Items whose store can not be used, see {@link #resolve()}, have no contents and accept nothing.
 *
 * With staged changes, changes are kept in the item as {@link StagedChanges} instead of being applied to its store,
 * and reads include them. See {@link ItemBlockIngredientBattery#applyStagedChanges(ItemStack)}.
 *
 * Items are not network positions, so changes are not emitted.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public class BatteryItemStore<T, M> implements IIngredientStore<T, M> {

    // Per stack, since capabilities are looked up again for each access, and building a view copies the store
    private static final Map<ItemStack, StagedView<?, ?>> STAGED_VIEWS = new MapMaker().weakKeys().makeMap();

    private final ItemStack itemStack;
    private final ItemBlockIngredientBattery item;
    private final IBatteryType<T, M> batteryType;
    private final boolean staged;
    private final IIngredientMatcher<T, M> matcher;

    private IngredientStore<T, M> emptyStore;
    private IngredientStore<T, M> unusableStore;
    private CreativeIngredientStore<T, M> creativeStore;

    /**
     * @param itemStack A battery item.
     * @param item The item of the battery.
     * @param batteryType The battery type of the item.
     * @param staged If changes are staged in the item.
     */
    public BatteryItemStore(ItemStack itemStack, ItemBlockIngredientBattery item, IBatteryType<T, M> batteryType, boolean staged) {
        this.itemStack = itemStack;
        this.item = item;
        this.batteryType = batteryType;
        this.staged = staged;
        this.matcher = batteryType.getIngredientComponent().getMatcher();
    }

    public ItemStack getItemStack() {
        return itemStack;
    }

    /**
     * The store of an item can only be used by the item if the item is a single item without pending stores,
     * and if its store is held by an item, which excludes the stores of placed batteries, such as for copies from creative pick-block.
     * @return The store of the item, {@link #getEmptyStore()} if the item has no store yet, or null if the item can not use its store.
     */
    @Nullable
    public IIngredientStore<T, M> resolve() {
        return itemStack.getCount() == 1 ? resolveIgnoringCount() : null;
    }

    /**
     * Stacks of several items, like stacks of buckets, have capabilities that hold nothing and accept nothing,
     * so that they are still recognized as containers, such as by slots of machines.
     * @return {@link #resolve()} as if the item was a single item.
     */
    @Nullable
    public IIngredientStore<T, M> resolveIgnoringCount() {
        StoreManager manager = StoreManager.getInstanceOrNull();
        if (manager == null || itemStack.getItem() != item || itemStack.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS)) {
            return null;
        }
        Integer id = itemStack.get(RegistryEntries.COMPONENT_STORE_ID);
        StoreMeta meta = id == null ? null : manager.getMeta(id);
        if (meta == null) {
            // Creative batteries do not learn types from inserts, so they need a store
            return item.isCreative() ? null : getEmptyStore();
        }
        if (!(meta.owner() instanceof StoreOwner.Item) || !meta.component().equals(getComponent().getName())) {
            return null;
        }
        IIngredientStore<T, M> store = manager.get(id, getComponent());
        if (store == null || !item.isCreative()) {
            return store;
        }
        if (creativeStore == null || creativeStore.getPrototypes() != store) {
            creativeStore = new CreativeIngredientStore<>(store);
        }
        return creativeStore;
    }

    /**
     * @return An empty store with the capacity of the item, which stands in for the store of an item without one, and must not be modified.
     */
    public IngredientStore<T, M> getEmptyStore() {
        if (emptyStore == null) {
            emptyStore = new IngredientStore<>(getComponent(), item.getCapacity(itemStack), batteryType.getCapacityPolicy());
        }
        return emptyStore;
    }

    protected IngredientStore<T, M> getUnusableStore() {
        if (unusableStore == null) {
            unusableStore = new IngredientStore<>(getComponent(), 0, batteryType.getCapacityPolicy());
        }
        return unusableStore;
    }

    /**
     * @return The contents of the item, including staged changes.
     */
    protected IIngredientStore<T, M> view() {
        IIngredientStore<T, M> store = resolve();
        if (store == null) {
            return getUnusableStore();
        }
        return getStagedChanges() == null ? store : getStagedView(store);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    protected StagedChanges<T> getStagedChanges() {
        StagedChanges<?> changes = itemStack.get(RegistryEntries.COMPONENT_STAGED_CHANGES);
        return changes != null && changes.getType() == batteryType ? (StagedChanges<T>) changes : null;
    }

    @SuppressWarnings("unchecked")
    protected IngredientStore<T, M> getStagedView(IIngredientStore<T, M> base) {
        StagedChanges<T> changes = getStagedChanges();
        StagedView<T, M> cached = (StagedView<T, M>) STAGED_VIEWS.get(itemStack);
        if (cached == null || cached.base != base || cached.baseModificationCount != base.getModificationCount() || cached.changes != changes) {
            IngredientStore<T, M> view = new IngredientStore<>(getComponent(), base.getCapacity(), batteryType.getCapacityPolicy());
            for (int slot = 0; slot < base.getTypeCount(); slot++) {
                view.restore(base.getSlotPrototype(slot), base.getSlotQuantity(slot));
            }
            if (changes != null) {
                changes.applyTo(view);
            }
            cached = new StagedView<>(view, base, base.getModificationCount(), changes);
            STAGED_VIEWS.put(itemStack, cached);
        }
        return cached.view;
    }

    /**
     * Stage a change that was already applied to the staged view.
     */
    protected void stage(T prototype, long change) {
        StagedChanges<T> changes = getStagedChanges();
        StagedChanges<T> updated = (changes == null ? StagedChanges.create(batteryType) : changes).with(prototype, change);
        if (updated.isEmpty()) {
            itemStack.remove(RegistryEntries.COMPONENT_STAGED_CHANGES);
        } else {
            itemStack.set(RegistryEntries.COMPONENT_STAGED_CHANGES, updated);
        }
        // The view already contains the change
        StagedView<?, ?> cached = STAGED_VIEWS.get(itemStack);
        if (cached != null) {
            cached.changes = getStagedChanges();
        }
        BatteryItemChanges.markChanged(itemStack);
    }

    /**
     * Create a store for an item that has none.
     * @return The new store.
     */
    protected IIngredientStore<T, M> createStore() {
        StoreManager manager = StoreManager.getInstance();
        int id = manager.create(getComponent(), item.getCapacity(itemStack));
        manager.releaseToItem(id);
        itemStack.set(RegistryEntries.COMPONENT_STORE_ID, id);
        return manager.get(id, getComponent());
    }

    @Override
    public IngredientComponent<T, M> getComponent() {
        return batteryType.getIngredientComponent();
    }

    @Override
    public long getCapacity() {
        return view().getCapacity();
    }

    @Override
    public long getUsed() {
        return view().getUsed();
    }

    @Override
    public int getTypeCount() {
        return view().getTypeCount();
    }

    @Override
    public long getModificationCount() {
        return view().getModificationCount();
    }

    @Override
    public long getSlotsVersion() {
        return view().getSlotsVersion();
    }

    @Override
    public T insert(T instance, boolean simulate) {
        IIngredientStore<T, M> store = resolve();
        if (store == null) {
            return instance;
        }
        if (staged) {
            IngredientStore<T, M> view = getStagedView(store);
            T remaining = view.insert(instance, simulate);
            long inserted = matcher.getQuantity(instance) - matcher.getQuantity(remaining);
            if (!simulate && inserted > 0) {
                stage(instance, inserted);
            }
            return remaining;
        }
        if (store == getEmptyStore()) {
            T remaining = store.insert(instance, true);
            if (simulate || matcher.getQuantity(remaining) == matcher.getQuantity(instance)) {
                return remaining;
            }
            store = createStore();
        }
        T remaining = store.insert(instance, simulate);
        if (!simulate && !item.isCreative()) {
            BatteryItemChanges.markChanged(itemStack);
        }
        return remaining;
    }

    @Override
    public T extract(T prototype, M matchCondition, long maxQuantity, boolean simulate) {
        IIngredientStore<T, M> store = resolve();
        if (store == null) {
            return matcher.getEmptyInstance();
        }
        if (staged) {
            T extracted = getStagedView(store).extract(prototype, matchCondition, maxQuantity, simulate);
            if (!simulate && !matcher.isEmpty(extracted)) {
                stage(extracted, -matcher.getQuantity(extracted));
            }
            return extracted;
        }
        T extracted = store.extract(prototype, matchCondition, maxQuantity, simulate);
        if (!simulate && !matcher.isEmpty(extracted) && !item.isCreative()) {
            BatteryItemChanges.markChanged(itemStack);
        }
        return extracted;
    }

    @Override
    public T extract(long maxQuantity, boolean simulate) {
        IIngredientStore<T, M> store = resolve();
        if (store == null) {
            return matcher.getEmptyInstance();
        }
        if (staged) {
            T extracted = getStagedView(store).extract(maxQuantity, simulate);
            if (!simulate && !matcher.isEmpty(extracted)) {
                stage(extracted, -matcher.getQuantity(extracted));
            }
            return extracted;
        }
        T extracted = store.extract(maxQuantity, simulate);
        if (!simulate && !matcher.isEmpty(extracted) && !item.isCreative()) {
            BatteryItemChanges.markChanged(itemStack);
        }
        return extracted;
    }

    @Override
    public Iterator<Map.Entry<T, Long>> iterate() {
        return view().iterate();
    }

    @Override
    public Iterator<Map.Entry<T, Long>> iterate(T prototype, M matchCondition) {
        return view().iterate(prototype, matchCondition);
    }

    @Override
    public T getSlotPrototype(int slot) {
        return view().getSlotPrototype(slot);
    }

    @Override
    public long getSlotQuantity(int slot) {
        return view().getSlotQuantity(slot);
    }

    @Override
    public boolean contains(T prototype, M matchCondition) {
        return view().contains(prototype, matchCondition);
    }

    @Override
    public long getQuantity(T prototype, M matchCondition) {
        return view().getQuantity(prototype, matchCondition);
    }

    @Override
    public void clear() {
        IIngredientStore<T, M> store = resolve();
        if (store == null) {
            return;
        }
        if (staged) {
            IngredientStore<T, M> view = getStagedView(store);
            List<Map.Entry<T, Long>> entries = Lists.newArrayList(view.iterate());
            view.clear();
            for (Map.Entry<T, Long> entry : entries) {
                stage(entry.getKey(), -entry.getValue());
            }
        } else if (store != getEmptyStore()) {
            store.clear();
            BatteryItemChanges.markChanged(itemStack);
        }
    }

    @Override
    public void beginBatch() {
    }

    @Override
    public void endBatch() {
    }

    @Override
    public void addChangeListener(IIngredientComponentStorageChangeEmitter.IChangeListener<T, M> listener) {
    }

    @Override
    public void removeChangeListener(IIngredientComponentStorageChangeEmitter.IChangeListener<T, M> listener) {
    }

    /**
     * The contents of a stack with its staged changes applied, and what they were built from.
     * This must not refer to the stack, which is a weak key.
     */
    private static final class StagedView<T, M> {
        private final IngredientStore<T, M> view;
        private final IIngredientStore<T, M> base;
        private final long baseModificationCount;
        @Nullable
        private StagedChanges<?> changes;

        private StagedView(IngredientStore<T, M> view, IIngredientStore<T, M> base, long baseModificationCount, @Nullable StagedChanges<?> changes) {
            this.view = view;
            this.base = base;
            this.baseModificationCount = baseModificationCount;
            this.changes = changes;
        }
    }

}
