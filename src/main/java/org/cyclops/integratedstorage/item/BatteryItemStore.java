package org.cyclops.integratedstorage.item;

import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreMeta;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.CreativeIngredientStore;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.Map;

/**
 * The store of a battery item, as seen through its capabilities.
 *
 * The item is read from its access on every call, so that this follows the item when its store changes.
 * Items without a store get one on their first insert, which is set on the item through its access.
 * Items whose store can not be used, see {@link #resolve()}, have no contents and accept nothing.
 *
 * Changes to the store are made in transactions.
 * The content summary of the item is updated at the end of the tick, see {@link BatteryItemChanges}.
 *
 * Items are not network positions, so changes are not emitted.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public class BatteryItemStore<T, M> implements IIngredientStore<T, M> {

    private final ItemAccess access;
    private final ItemBlockIngredientBattery item;
    private final IBatteryType<T, M> batteryType;
    private final IIngredientMatcher<T, M> matcher;

    private IngredientStore<T, M> emptyStore;
    private IngredientStore<T, M> unusableStore;
    private CreativeIngredientStore<T, M> creativeStore;

    /**
     * @param access The access to a battery item.
     * @param item The item of the battery.
     * @param batteryType The battery type of the item.
     */
    public BatteryItemStore(ItemAccess access, ItemBlockIngredientBattery item, IBatteryType<T, M> batteryType) {
        this.access = access;
        this.item = item;
        this.batteryType = batteryType;
        this.matcher = batteryType.getIngredientComponent().getMatcher();
    }

    public ItemAccess getAccess() {
        return access;
    }

    /**
     * The store of an item can only be used by the item if the item is a single item without pending stores or staged changes,
     * and if its store is held by an item, which excludes the stores of placed batteries, such as for copies from creative pick-block.
     * @return The store of the item, {@link #getEmptyStore()} if the item has no store yet, or null if the item can not use its store.
     */
    @Nullable
    public IIngredientStore<T, M> resolve() {
        return access.getAmount() == 1 ? resolveIgnoringCount() : null;
    }

    /**
     * Stacks of several items, like stacks of buckets, have capabilities that hold nothing and accept nothing,
     * so that they are still recognized as containers, such as by slots of machines.
     * @return {@link #resolve()} as if the item was a single item.
     */
    @Nullable
    public IIngredientStore<T, M> resolveIgnoringCount() {
        StoreManager manager = StoreManager.getInstanceOrNull();
        ItemResource resource = access.getResource();
        if (manager == null || !resource.is(item) || resource.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS)
                || resource.has(RegistryEntries.COMPONENT_STAGED_CHANGES)) {
            return null;
        }
        Integer id = resource.get(RegistryEntries.COMPONENT_STORE_ID);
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
            emptyStore = new IngredientStore<>(getComponent(), item.getCapacity(access.getResource()), batteryType.getCapacityPolicy());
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
     * @return The contents of the item.
     */
    protected IIngredientStore<T, M> view() {
        IIngredientStore<T, M> store = resolve();
        return store == null ? getUnusableStore() : store;
    }

    protected void onChanged() {
        Integer id = access.getResource().get(RegistryEntries.COMPONENT_STORE_ID);
        if (id != null && !item.isCreative()) {
            BatteryItemChanges.markChanged(access, id);
        }
    }

    /**
     * Insert into a new store, which is only kept if the item can be changed to refer to it.
     */
    protected T insertIntoNewStore(T instance, TransactionContext transaction) {
        // So that inserts of which nothing fits do not create a store
        if (matcher.getQuantity(getEmptyStore().insert(instance, true)) == matcher.getQuantity(instance)) {
            return instance;
        }
        ItemResource resource = access.getResource();
        StoreManager manager = StoreManager.getInstance();
        try (Transaction subTransaction = Transaction.open(transaction)) {
            int id = manager.createForItem(getComponent(), item.getCapacity(resource), subTransaction);
            IIngredientStore<T, M> store = manager.get(id, getComponent());
            T remaining = store.insert(instance, subTransaction);
            ItemResource withStore = resource
                    .with(RegistryEntries.COMPONENT_STORE_ID, id)
                    .with(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.of(batteryType, store));
            if (access.exchange(withStore, 1, subTransaction) == 1) {
                subTransaction.commit();
                return remaining;
            }
        }
        return instance;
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
    public T insert(T instance, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T remaining = insert(instance, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return remaining;
        }
    }

    @Override
    public T insert(T instance, TransactionContext transaction) {
        IIngredientStore<T, M> store = resolve();
        if (store == null) {
            return instance;
        }
        if (store == getEmptyStore()) {
            return insertIntoNewStore(instance, transaction);
        }
        T remaining = store.insert(instance, transaction);
        if (matcher.getQuantity(remaining) != matcher.getQuantity(instance)) {
            onChanged();
        }
        return remaining;
    }

    @Override
    public T extract(T prototype, M matchCondition, long maxQuantity, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T extracted = extract(prototype, matchCondition, maxQuantity, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return extracted;
        }
    }

    @Override
    public T extract(T prototype, M matchCondition, long maxQuantity, TransactionContext transaction) {
        IIngredientStore<T, M> store = resolve();
        if (store == null || store == getEmptyStore()) {
            return matcher.getEmptyInstance();
        }
        T extracted = store.extract(prototype, matchCondition, maxQuantity, transaction);
        if (!matcher.isEmpty(extracted)) {
            onChanged();
        }
        return extracted;
    }

    @Override
    public T extract(long maxQuantity, boolean simulate) {
        try (Transaction transaction = Transaction.openRoot()) {
            T extracted = extract(maxQuantity, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return extracted;
        }
    }

    @Override
    public T extract(long maxQuantity, TransactionContext transaction) {
        IIngredientStore<T, M> store = resolve();
        if (store == null || store == getEmptyStore()) {
            return matcher.getEmptyInstance();
        }
        T extracted = store.extract(maxQuantity, transaction);
        if (!matcher.isEmpty(extracted)) {
            onChanged();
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
        if (store != null && store != getEmptyStore()) {
            store.clear();
            onChanged();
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

}
