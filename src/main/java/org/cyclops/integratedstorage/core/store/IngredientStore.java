package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Iterators;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponentCategoryType;
import org.cyclops.commoncapabilities.api.ingredient.IngredientInstanceWrapper;
import org.cyclops.commoncapabilities.api.ingredient.storage.DefaultIngredientComponentStorageChangeEmitter;

import javax.annotation.Nullable;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The default {@link IIngredientStore}.
 *
 * Entries are kept in a map from prototype to entry, and in a list that defines their slots.
 * A secondary index groups entries by their key category,
 * which is the first non-quantifier category type of the component that can be compared by reference,
 * such as the item of an item stack or the fluid of a fluid stack.
 *
 * Lookups use the primary map when a match condition matches prototypes exactly,
 * the secondary index when it includes the key category, and a scan over all entries otherwise.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public class IngredientStore<T, M> implements IIngredientStore<T, M> {

    private final IngredientComponent<T, M> component;
    private final IIngredientMatcher<T, M> matcher;
    private long capacity;
    private final IStoreCapacityPolicy<T> capacityPolicy;
    private final M quantifierCondition;
    private final List<M> prototypeConditions;
    @Nullable
    private final IngredientComponentCategoryType<T, M, ?> keyCategory;
    private final Map<IngredientInstanceWrapper<T, M>, Entry<T, M>> entries = new HashMap<>();
    private final List<Entry<T, M>> slots = new ArrayList<>();
    private final Map<Object, Set<Entry<T, M>>> keyIndex = new IdentityHashMap<>();
    private final DefaultIngredientComponentStorageChangeEmitter<T, M> changeEmitter;
    @Nullable
    private Runnable modificationListener;
    private long modificationCount;
    private long used;
    // Changes in open transactions, in order, so that aborts can undo them exactly, including the slot order
    private final List<Change<T, M>> undoLog = new ArrayList<>();
    private final Journal journal = new Journal();
    private boolean transactionBatch;

    /**
     * @param component The ingredient component, which must have a primary quantifier.
     * @param capacity The capacity, in capacity units.
     * @param capacityPolicy The capacity policy.
     */
    public IngredientStore(IngredientComponent<T, M> component, long capacity, IStoreCapacityPolicy<T> capacityPolicy) {
        if (component.getPrimaryQuantifier() == null) {
            throw new IllegalArgumentException("Stores require a primary quantifier on the component type.");
        }
        if (capacity < 0) {
            throw new IllegalArgumentException("The capacity must be non-negative, got " + capacity);
        }
        this.component = component;
        this.matcher = component.getMatcher();
        this.capacity = capacity;
        this.capacityPolicy = capacityPolicy;
        this.quantifierCondition = component.getPrimaryQuantifier().getMatchCondition();
        this.prototypeConditions = component.getCategoryTypes().stream()
                .filter(categoryType -> !categoryType.isPrimaryQuantifier())
                .map(IngredientComponentCategoryType::getMatchCondition)
                .toList();
        this.keyCategory = component.getCategoryTypes().stream()
                .filter(categoryType -> categoryType.isReferenceEqual() && !categoryType.isPrimaryQuantifier())
                .findFirst()
                .orElse(null);
        this.changeEmitter = new DefaultIngredientComponentStorageChangeEmitter<>(component);
    }

    public IngredientStore(IngredientComponent<T, M> component, long capacity) {
        this(component, capacity, StoreCapacityPolicyQuantity.getInstance());
    }

    @Override
    public IngredientComponent<T, M> getComponent() {
        return component;
    }

    @Override
    public long getCapacity() {
        return capacity;
    }

    /**
     * @param capacity The new capacity, in capacity units. It may be lower than the used capacity.
     */
    public void setCapacity(long capacity) {
        if (capacity < 0) {
            throw new IllegalArgumentException("The capacity must be non-negative, got " + capacity);
        }
        this.capacity = capacity;
        onModified();
    }

    public IStoreCapacityPolicy<T> getCapacityPolicy() {
        return capacityPolicy;
    }

    @Override
    public long getUsed() {
        return used;
    }

    @Override
    public int getTypeCount() {
        return slots.size();
    }

    @Override
    public T insert(T instance, boolean simulate) {
        return insert(instance, simulate, null);
    }

    @Override
    public T insert(T instance, TransactionContext transaction) {
        return insert(instance, false, transaction);
    }

    protected T insert(T instance, boolean simulate, @Nullable TransactionContext transaction) {
        if (matcher.isEmpty(instance)) {
            return matcher.getEmptyInstance();
        }
        long quantity = matcher.getQuantity(instance);
        T prototype = matcher.withQuantity(instance, 1);
        IngredientInstanceWrapper<T, M> key = component.wrap(prototype);
        Entry<T, M> entry = entries.get(key);

        // Determine how much fits, taking into account the overhead of a new type
        long free = capacity - used - (entry == null ? capacityPolicy.getTypeOverhead() : 0);
        long unitCost = capacityPolicy.getUnitCost(prototype);
        long accepted = free <= 0 ? 0 : Math.min(quantity, free / unitCost);

        if (accepted > 0 && !simulate) {
            if (transaction != null) {
                beforeTransactionalChange(transaction);
            }
            boolean created = entry == null;
            if (created) {
                entry = createEntry(prototype);
            }
            entry.count += accepted;
            used += unitCost * accepted;
            changeEmitter.emitAddition(prototype, accepted);
            afterChange(transaction, new Change<>(entry, accepted, created));
        }
        return accepted == quantity ? matcher.getEmptyInstance() : matcher.withQuantity(instance, quantity - accepted);
    }

    /**
     * Add to this store without checking the capacity, such as when loading saved contents.
     * @param prototype A non-empty prototype, its quantity is ignored.
     * @param quantity A positive quantity.
     */
    public void restore(T prototype, long quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("The quantity to restore must be positive, got " + quantity);
        }
        if (matcher.isEmpty(prototype)) {
            throw new IllegalArgumentException("Can not restore an empty prototype");
        }
        T normalized = matcher.withQuantity(prototype, 1);
        IngredientInstanceWrapper<T, M> key = component.wrap(normalized);
        Entry<T, M> entry = entries.get(key);
        if (entry == null) {
            entry = createEntry(normalized);
        }
        entry.count = Math.addExact(entry.count, quantity);
        used += capacityPolicy.getUnitCost(normalized) * quantity;
        changeEmitter.emitAddition(normalized, quantity);
        onModified();
    }

    /**
     * @param listener A listener that is called after every non-simulated modification, or null.
     *                 Unlike change listeners, this does not allocate anything per modification.
     */
    public void setModificationListener(@Nullable Runnable listener) {
        this.modificationListener = listener;
    }

    @Override
    public T extract(T prototype, M matchCondition, long maxQuantity, boolean simulate) {
        return extract(prototype, matchCondition, maxQuantity, simulate, null);
    }

    @Override
    public T extract(T prototype, M matchCondition, long maxQuantity, TransactionContext transaction) {
        return extract(prototype, matchCondition, maxQuantity, false, transaction);
    }

    protected T extract(T prototype, M matchCondition, long maxQuantity, boolean simulate, @Nullable TransactionContext transaction) {
        if (maxQuantity <= 0) {
            return matcher.getEmptyInstance();
        }
        boolean exactQuantity = matcher.hasCondition(matchCondition, quantifierCondition);
        long quantity = Math.min(maxQuantity, matcher.getMaximumQuantity());
        if (exactQuantity && quantity < maxQuantity) {
            return matcher.getEmptyInstance();
        }
        Entry<T, M> entry = findFirst(prototype, matcher.withoutCondition(matchCondition, quantifierCondition), exactQuantity ? quantity : 1);
        if (entry == null) {
            return matcher.getEmptyInstance();
        }
        return take(entry, Math.min(quantity, entry.count), simulate, transaction);
    }

    @Override
    public T extract(long maxQuantity, boolean simulate) {
        return extract(maxQuantity, simulate, null);
    }

    @Override
    public T extract(long maxQuantity, TransactionContext transaction) {
        return extract(maxQuantity, false, transaction);
    }

    protected T extract(long maxQuantity, boolean simulate, @Nullable TransactionContext transaction) {
        if (maxQuantity <= 0 || slots.isEmpty()) {
            return matcher.getEmptyInstance();
        }
        Entry<T, M> entry = slots.get(0);
        return take(entry, Math.min(Math.min(maxQuantity, matcher.getMaximumQuantity()), entry.count), simulate, transaction);
    }

    @Override
    public Iterator<Map.Entry<T, Long>> iterate() {
        return Iterators.unmodifiableIterator(Iterators.transform(slots.iterator(), IngredientStore::toMapEntry));
    }

    @Override
    public Iterator<Map.Entry<T, Long>> iterate(T prototype, M matchCondition) {
        M condition = matcher.withoutCondition(matchCondition, quantifierCondition);
        Iterator<Entry<T, M>> matching;
        if (isExact(condition)) {
            Entry<T, M> entry = getEntry(prototype);
            matching = entry == null ? Collections.emptyIterator() : Iterators.singletonIterator(entry);
        } else {
            matching = Iterators.filter(getCandidates(prototype, condition).iterator(), entry -> matchesEntry(prototype, entry.getPrototype(), condition));
        }
        return Iterators.unmodifiableIterator(Iterators.transform(matching, IngredientStore::toMapEntry));
    }

    protected static <T, M> Map.Entry<T, Long> toMapEntry(Entry<T, M> entry) {
        return new AbstractMap.SimpleImmutableEntry<>(entry.getPrototype(), entry.count);
    }

    @Override
    public T getSlotPrototype(int slot) {
        return slots.get(slot).getPrototype();
    }

    @Override
    public long getSlotQuantity(int slot) {
        return slots.get(slot).count;
    }

    @Override
    public boolean contains(T prototype, M matchCondition) {
        long minCount = 1;
        if (matcher.hasCondition(matchCondition, quantifierCondition)) {
            minCount = Math.max(1, matcher.getQuantity(prototype));
        }
        return findFirst(prototype, matcher.withoutCondition(matchCondition, quantifierCondition), minCount) != null;
    }

    @Override
    public long getQuantity(T prototype, M matchCondition) {
        M condition = matcher.withoutCondition(matchCondition, quantifierCondition);
        if (isExact(condition)) {
            Entry<T, M> entry = getEntry(prototype);
            return entry == null ? 0 : entry.count;
        }
        long quantity = 0;
        for (Entry<T, M> entry : getCandidates(prototype, condition)) {
            if (matchesEntry(prototype, entry.getPrototype(), condition)) {
                quantity += entry.count;
            }
        }
        return quantity;
    }

    @Override
    public void clear() {
        if (slots.isEmpty()) {
            return;
        }
        Iterable<Entry<T, M>> removed = changeEmitter.hasChangeListeners() ? List.copyOf(slots) : null;
        entries.clear();
        slots.clear();
        keyIndex.clear();
        used = 0;
        onModified();
        if (removed != null) {
            changeEmitter.beginBatch();
            try {
                for (Entry<T, M> entry : removed) {
                    changeEmitter.emitDeletion(entry.getPrototype(), entry.count);
                }
            } finally {
                changeEmitter.endBatch();
            }
        }
    }

    @Override
    public void beginBatch() {
        changeEmitter.beginBatch();
    }

    @Override
    public void endBatch() {
        changeEmitter.endBatch();
    }

    @Override
    public void addChangeListener(IChangeListener<T, M> listener) {
        changeEmitter.addChangeListener(listener);
    }

    @Override
    public void removeChangeListener(IChangeListener<T, M> listener) {
        changeEmitter.removeChangeListener(listener);
    }

    /**
     * Check if a stored prototype matches the given prototype.
     * All matching of entries outside the primary map goes through this method.
     * @param prototype A prototype.
     * @param storedPrototype A stored prototype.
     * @param matchCondition A match condition without the primary quantifier.
     * @return If they match.
     */
    protected boolean matchesEntry(T prototype, T storedPrototype, M matchCondition) {
        return matcher.matches(prototype, storedPrototype, matchCondition);
    }

    // Composite conditions are checked per category, as matchers may check for any overlap in hasCondition
    protected boolean isExact(M matchCondition) {
        for (M prototypeCondition : prototypeConditions) {
            if (!matcher.hasCondition(matchCondition, prototypeCondition)) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    protected Entry<T, M> getEntry(T prototype) {
        if (matcher.isEmpty(prototype)) {
            return null;
        }
        return entries.get(component.wrap(matcher.withQuantity(prototype, 1)));
    }

    @Nullable
    protected Object getKey(T prototype) {
        return keyCategory == null ? null : keyCategory.getClassifier().apply(prototype);
    }

    protected Iterable<Entry<T, M>> getCandidates(T prototype, M matchCondition) {
        if (keyCategory != null && matcher.hasCondition(matchCondition, keyCategory.getMatchCondition())) {
            Set<Entry<T, M>> bucket = keyIndex.get(getKey(prototype));
            return bucket == null ? Set.of() : bucket;
        }
        return slots;
    }

    @Nullable
    protected Entry<T, M> findFirst(T prototype, M matchCondition, long minCount) {
        if (isExact(matchCondition)) {
            Entry<T, M> entry = getEntry(prototype);
            return entry != null && entry.count >= minCount ? entry : null;
        }
        for (Entry<T, M> entry : getCandidates(prototype, matchCondition)) {
            if (entry.count >= minCount && matchesEntry(prototype, entry.getPrototype(), matchCondition)) {
                return entry;
            }
        }
        return null;
    }

    protected T take(Entry<T, M> entry, long quantity, boolean simulate, @Nullable TransactionContext transaction) {
        T prototype = entry.getPrototype();
        if (!simulate) {
            if (transaction != null) {
                beforeTransactionalChange(transaction);
            }
            entry.count -= quantity;
            used -= capacityPolicy.getUnitCost(prototype) * quantity;
            boolean removed = entry.count == 0;
            if (removed) {
                removeEntry(entry);
            }
            changeEmitter.emitDeletion(prototype, quantity);
            afterChange(transaction, new Change<>(entry, -quantity, removed));
        }
        return withQuantityCopy(prototype, quantity);
    }

    protected void removeEntry(Entry<T, M> entry) {
        entries.remove(entry.key);
        removeSlot(entry);
        if (keyCategory != null) {
            Set<Entry<T, M>> bucket = keyIndex.get(entry.categoryKey);
            bucket.remove(entry);
            if (bucket.isEmpty()) {
                keyIndex.remove(entry.categoryKey);
            }
        }
        used -= capacityPolicy.getTypeOverhead();
    }

    /**
     * Undo {@link #removeEntry(Entry)}, which must have been the last change to the slots.
     */
    protected void restoreEntry(Entry<T, M> entry) {
        entries.put(entry.key, entry);
        int slot = entry.slot;
        if (slot == slots.size()) {
            slots.add(entry);
        } else {
            Entry<T, M> moved = slots.get(slot);
            slots.set(slot, entry);
            moved.slot = slots.size();
            slots.add(moved);
        }
        if (keyCategory != null) {
            keyIndex.computeIfAbsent(entry.categoryKey, k -> new LinkedHashSet<>()).add(entry);
        }
        used += capacityPolicy.getTypeOverhead();
    }

    protected void beforeTransactionalChange(TransactionContext transaction) {
        journal.updateSnapshots(transaction);
        if (!transactionBatch) {
            // Changes are coalesced until the outermost transaction closes, so aborted changes are not emitted
            transactionBatch = true;
            changeEmitter.beginBatch();
        }
    }

    protected void afterChange(@Nullable TransactionContext transaction, Change<T, M> change) {
        if (transaction != null) {
            undoLog.add(change);
        } else {
            onModified();
        }
    }

    protected void undo(Change<T, M> change) {
        Entry<T, M> entry = change.entry();
        T prototype = entry.getPrototype();
        long unitCost = capacityPolicy.getUnitCost(prototype);
        if (change.quantity() > 0) {
            entry.count -= change.quantity();
            used -= unitCost * change.quantity();
            if (change.entryChanged()) {
                removeEntry(entry);
            }
            changeEmitter.emitDeletion(prototype, change.quantity());
        } else {
            long quantity = -change.quantity();
            if (change.entryChanged()) {
                restoreEntry(entry);
            }
            entry.count += quantity;
            used += unitCost * quantity;
            changeEmitter.emitAddition(prototype, quantity);
        }
    }

    protected void endTransactionBatch() {
        if (transactionBatch) {
            transactionBatch = false;
            changeEmitter.endBatch();
        }
    }

    // Instances such as item stacks are mutable, so stored prototypes may never be handed out
    protected T withQuantityCopy(T prototype, long quantity) {
        T instance = matcher.withQuantity(prototype, quantity);
        return instance == prototype ? matcher.copy(instance) : instance;
    }

    protected Entry<T, M> createEntry(T prototype) {
        // Copied, so that callers can keep modifying the instance they inserted
        T stored = matcher.copy(prototype);
        IngredientInstanceWrapper<T, M> key = component.wrap(stored);
        Entry<T, M> entry = new Entry<>(key, getKey(stored), slots.size());
        entries.put(key, entry);
        slots.add(entry);
        if (keyCategory != null) {
            keyIndex.computeIfAbsent(entry.categoryKey, k -> new LinkedHashSet<>()).add(entry);
        }
        used += capacityPolicy.getTypeOverhead();
        return entry;
    }

    @Override
    public long getModificationCount() {
        return modificationCount;
    }

    protected void onModified() {
        modificationCount++;
        if (modificationListener != null) {
            modificationListener.run();
        }
    }

    protected void removeSlot(Entry<T, M> entry) {
        Entry<T, M> last = slots.remove(slots.size() - 1);
        if (last != entry) {
            last.slot = entry.slot;
            slots.set(entry.slot, last);
        }
    }

    /**
     * A change in a transaction.
     * @param entry The changed entry.
     * @param quantity The added quantity, which is negative for extractions.
     * @param entryChanged If the change created the entry, or removed it for extractions.
     */
    protected record Change<T, M>(Entry<T, M> entry, long quantity, boolean entryChanged) {
    }

    protected class Journal extends SnapshotJournal<Integer> {
        @Override
        protected Integer createSnapshot() {
            return undoLog.size();
        }

        @Override
        protected void revertToSnapshot(Integer snapshot) {
            while (undoLog.size() > snapshot) {
                undo(undoLog.removeLast());
            }
            if (undoLog.isEmpty()) {
                endTransactionBatch();
            }
        }

        @Override
        protected void onRootCommit(Integer originalState) {
            boolean changed = !undoLog.isEmpty();
            undoLog.clear();
            endTransactionBatch();
            if (changed) {
                onModified();
            }
        }
    }

    protected static class Entry<T, M> {
        private final IngredientInstanceWrapper<T, M> key;
        @Nullable
        private final Object categoryKey;
        private int slot;
        private long count;

        protected Entry(IngredientInstanceWrapper<T, M> key, @Nullable Object categoryKey, int slot) {
            this.key = key;
            this.categoryKey = categoryKey;
            this.slot = slot;
        }

        public T getPrototype() {
            return key.getInstance();
        }
    }

}
