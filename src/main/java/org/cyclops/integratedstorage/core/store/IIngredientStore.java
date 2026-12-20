package org.cyclops.integratedstorage.core.store;

import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorageChangeEmitter;

import java.util.Iterator;
import java.util.Map;

/**
 * A storage of ingredient instances of a single component type.
 *
 * Instances are stored per prototype, which is an instance with its quantity ignored, together with a long count.
 * Each entry occupies one slot, from 0 to the type count minus one, which also defines the iteration order.
 * A new entry takes the next slot. When an entry is removed, the entry in the last slot takes over its slot.
 * The total capacity is expressed in capacity units, as defined by the store's capacity policy.
 *
 * Match conditions follow the component's {@link org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher}.
 * The quantity of a given prototype is always ignored when looking up entries.
 * If a match condition includes the primary quantifier of the component,
 * it means that the requested quantity must be available in a single entry.
 *
 * Every successful non-simulated mutation emits its changes to the change listeners.
 *
 * Stores are not thread-safe.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public interface IIngredientStore<T, M> extends IIngredientComponentStorageChangeEmitter<T, M> {

    public IngredientComponent<T, M> getComponent();

    /**
     * @return The total capacity, in capacity units.
     */
    public long getCapacity();

    /**
     * @return The used capacity, in capacity units. This may exceed the capacity if the capacity policy has changed.
     */
    public long getUsed();

    /**
     * @return The number of distinct prototypes.
     */
    public int getTypeCount();

    /**
     * @return A counter that changes on every non-simulated modification, and on commits of transactions with modifications,
     *         so that callers can poll for changes.
     */
    public long getModificationCount();

    /**
     * Insert the given instance.
     * @param instance An instance. The store keeps its own copy, so the caller may still modify the instance afterwards.
     * @param simulate If the insertion should be simulated.
     * @return The remaining part of the instance that could not be inserted, or the empty instance.
     */
    public T insert(T instance, boolean simulate);

    /**
     * Insert the given instance in a transaction, which reverts the insertion if it is aborted.
     * The store must not be modified outside of transactions while it has changes in an open transaction.
     * @param instance An instance. The store keeps its own copy, so the caller may still modify the instance afterwards.
     * @param transaction The transaction.
     * @return The remaining part of the instance that could not be inserted, or the empty instance.
     */
    public T insert(T instance, TransactionContext transaction);

    /**
     * Extract from an entry that matches the given prototype.
     * If multiple entries match, which one is used is unspecified,
     * but it is deterministic for the same sequence of operations.
     * @param prototype A prototype, its quantity is ignored.
     * @param matchCondition The condition under which entries must match the prototype.
     *                       If it includes the primary quantifier, exactly maxQuantity is extracted or nothing.
     * @param maxQuantity The maximum quantity to extract,
     *                    capped to {@link org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher#getMaximumQuantity()}.
     * @param simulate If the extraction should be simulated.
     * @return The extracted instance, or the empty instance. The store keeps no reference to it, so the caller may modify it.
     */
    public T extract(T prototype, M matchCondition, long maxQuantity, boolean simulate);

    /**
     * Like {@link #extract(Object, Object, long, boolean)}, in a transaction, which reverts the extraction if it is aborted.
     * @param prototype A prototype, its quantity is ignored.
     * @param matchCondition The condition under which entries must match the prototype.
     * @param maxQuantity The maximum quantity to extract.
     * @param transaction The transaction.
     * @return The extracted instance, or the empty instance.
     */
    public T extract(T prototype, M matchCondition, long maxQuantity, TransactionContext transaction);

    /**
     * Extract from the entry in the first slot.
     * @param maxQuantity The maximum quantity to extract,
     *                    capped to {@link org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher#getMaximumQuantity()}.
     * @param simulate If the extraction should be simulated.
     * @return The extracted instance, or the empty instance. The store keeps no reference to it, so the caller may modify it.
     */
    public T extract(long maxQuantity, boolean simulate);

    /**
     * Like {@link #extract(long, boolean)}, in a transaction, which reverts the extraction if it is aborted.
     * @param maxQuantity The maximum quantity to extract.
     * @param transaction The transaction.
     * @return The extracted instance, or the empty instance.
     */
    public T extract(long maxQuantity, TransactionContext transaction);

    /**
     * Iterate over all entries in slot order.
     *
     * The keys are the stored prototypes, which must not be modified.
     * The store must not be modified during iteration.
     *
     * @return An iterator over prototypes and their counts.
     */
    public Iterator<Map.Entry<T, Long>> iterate();

    /**
     * Iterate over the entries that match the given prototype, in an unspecified order.
     * This uses the same lookups as {@link #extract(Object, Object, long, boolean)}.
     *
     * The keys are the stored prototypes, which must not be modified.
     * The store must not be modified during iteration.
     *
     * @param prototype A prototype, its quantity is ignored.
     * @param matchCondition The condition under which entries must match the prototype.
     *                       The primary quantifier is ignored.
     * @return An iterator over matching prototypes and their counts.
     */
    public Iterator<Map.Entry<T, Long>> iterate(T prototype, M matchCondition);

    /**
     * @param slot A slot, from 0 to the type count minus one.
     * @return The prototype in the given slot, which must not be modified.
     * @throws IndexOutOfBoundsException If the slot is out of bounds.
     */
    public T getSlotPrototype(int slot);

    /**
     * @param slot A slot, from 0 to the type count minus one.
     * @return The count of the entry in the given slot.
     * @throws IndexOutOfBoundsException If the slot is out of bounds.
     */
    public long getSlotQuantity(int slot);

    /**
     * @param prototype A prototype.
     * @param matchCondition The condition under which entries must match the prototype.
     *                       If it includes the primary quantifier, a single entry must hold at least the prototype's quantity.
     * @return If an entry matches.
     */
    public boolean contains(T prototype, M matchCondition);

    /**
     * @param prototype A prototype, its quantity is ignored.
     * @param matchCondition The condition under which entries must match the prototype.
     *                       The primary quantifier is ignored.
     * @return The summed count of all entries that match.
     */
    public long getQuantity(T prototype, M matchCondition);

    /**
     * Remove all entries.
     */
    public void clear();

    /**
     * Start coalescing emitted changes until the matching {@link #endBatch()}.
     * Batches may be nested. Callers should end batches in a finally block.
     */
    public void beginBatch();

    /**
     * End a batch started by {@link #beginBatch()}, and emit the coalesced changes if this is the outermost batch.
     */
    public void endBatch();

}
