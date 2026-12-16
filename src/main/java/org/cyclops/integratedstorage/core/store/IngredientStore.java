package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Iterators;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponentCategoryType;
import org.cyclops.commoncapabilities.api.ingredient.IngredientInstanceWrapper;
import org.cyclops.commoncapabilities.api.ingredient.storage.DefaultIngredientComponentStorageChangeEmitter;

import javax.annotation.Nullable;
import java.util.AbstractMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The default {@link IIngredientStore}.
 *
 * Entries are kept in an insertion-ordered map from prototype to count.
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
    private final long capacity;
    private final IStoreCapacityPolicy<T> capacityPolicy;
    private final M quantifierCondition;
    private final List<M> prototypeConditions;
    @Nullable
    private final IngredientComponentCategoryType<T, M, ?> keyCategory;
    private final Map<IngredientInstanceWrapper<T, M>, Entry<T, M>> entries = new LinkedHashMap<>();
    private final Map<Object, Set<Entry<T, M>>> keyIndex = new IdentityHashMap<>();
    private final DefaultIngredientComponentStorageChangeEmitter<T, M> changeEmitter;
    private long used;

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
        this(component, capacity, StoreCapacityPolicyQuantity.get());
    }

    @Override
    public IngredientComponent<T, M> getComponent() {
        return component;
    }

    @Override
    public long getCapacity() {
        return capacity;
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
        return entries.size();
    }

    @Override
    public T insert(T instance, boolean simulate) {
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
            if (entry == null) {
                entry = new Entry<>(key, getKey(prototype));
                entries.put(key, entry);
                if (keyCategory != null) {
                    keyIndex.computeIfAbsent(entry.categoryKey, k -> new LinkedHashSet<>()).add(entry);
                }
                used += capacityPolicy.getTypeOverhead();
            }
            entry.count += accepted;
            used += unitCost * accepted;
            changeEmitter.emitAddition(prototype, accepted);
        }
        return accepted == quantity ? matcher.getEmptyInstance() : matcher.withQuantity(instance, quantity - accepted);
    }

    @Override
    public T extract(T prototype, M matchCondition, long maxQuantity, boolean simulate) {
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
        return take(entry, Math.min(quantity, entry.count), simulate);
    }

    @Override
    public T extract(long maxQuantity, boolean simulate) {
        if (maxQuantity <= 0 || entries.isEmpty()) {
            return matcher.getEmptyInstance();
        }
        Entry<T, M> entry = entries.values().iterator().next();
        return take(entry, Math.min(Math.min(maxQuantity, matcher.getMaximumQuantity()), entry.count), simulate);
    }

    @Override
    public Iterator<Map.Entry<T, Long>> iterate() {
        return Iterators.unmodifiableIterator(Iterators.transform(entries.values().iterator(),
                entry -> new AbstractMap.SimpleImmutableEntry<>(entry.getPrototype(), entry.count)));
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
        if (entries.isEmpty()) {
            return;
        }
        Iterable<Entry<T, M>> removed = changeEmitter.hasChangeListeners() ? entries.values().stream().toList() : null;
        entries.clear();
        keyIndex.clear();
        used = 0;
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
        return entries.values();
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

    protected T take(Entry<T, M> entry, long quantity, boolean simulate) {
        T prototype = entry.getPrototype();
        if (!simulate) {
            entry.count -= quantity;
            used -= capacityPolicy.getUnitCost(prototype) * quantity;
            if (entry.count == 0) {
                entries.remove(entry.key);
                if (keyCategory != null) {
                    Set<Entry<T, M>> bucket = keyIndex.get(entry.categoryKey);
                    bucket.remove(entry);
                    if (bucket.isEmpty()) {
                        keyIndex.remove(entry.categoryKey);
                    }
                }
                used -= capacityPolicy.getTypeOverhead();
            }
            changeEmitter.emitDeletion(prototype, quantity);
        }
        return matcher.withQuantity(prototype, quantity);
    }

    protected static class Entry<T, M> {
        private final IngredientInstanceWrapper<T, M> key;
        @Nullable
        private final Object categoryKey;
        private long count;

        protected Entry(IngredientInstanceWrapper<T, M> key, @Nullable Object categoryKey) {
            this.key = key;
            this.categoryKey = categoryKey;
        }

        public T getPrototype() {
            return key.getInstance();
        }
    }

}
