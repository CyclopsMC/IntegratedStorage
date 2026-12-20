package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Iterators;
import com.google.common.collect.Lists;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.DefaultIngredientComponentStorageChangeEmitter;

import java.util.AbstractMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * A store that offers an infinite quantity of each of its prototypes, which are only changed by {@link #add} and {@link #remove}.
 *
 * Every prototype is present with the component's maximum quantity.
 * Inserted instances of its prototypes are accepted and voided, other instances are refused,
 * and extractions never reduce the contents.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public class CreativeIngredientStore<T, M> implements IIngredientStore<T, M> {

    private final IIngredientStore<T, M> prototypes;
    private final IIngredientMatcher<T, M> matcher;
    private final M quantifierCondition;
    private final M exactPrototypeCondition;
    private final long quantity;
    private final DefaultIngredientComponentStorageChangeEmitter<T, M> changeEmitter;

    /**
     * @param prototypes The backing store, which must have enough capacity for one unit of each prototype.
     */
    public CreativeIngredientStore(IIngredientStore<T, M> prototypes) {
        IngredientComponent<T, M> component = prototypes.getComponent();
        this.prototypes = prototypes;
        this.matcher = component.getMatcher();
        this.quantifierCondition = component.getPrimaryQuantifier().getMatchCondition();
        this.exactPrototypeCondition = matcher.withoutCondition(matcher.getExactMatchCondition(), quantifierCondition);
        this.quantity = matcher.getMaximumQuantity();
        this.changeEmitter = new DefaultIngredientComponentStorageChangeEmitter<>(component);
    }

    /**
     * @param prototypes The backing store.
     * @return A creative store backed by the given store.
     */
    public static CreativeIngredientStore<?, ?> wrap(IIngredientStore<?, ?> prototypes) {
        return new CreativeIngredientStore<>(prototypes);
    }

    public IIngredientStore<T, M> getPrototypes() {
        return prototypes;
    }

    @Override
    public IngredientComponent<T, M> getComponent() {
        return prototypes.getComponent();
    }

    @Override
    public long getCapacity() {
        return Long.MAX_VALUE;
    }

    @Override
    public long getUsed() {
        return Long.MAX_VALUE;
    }

    @Override
    public int getTypeCount() {
        return prototypes.getTypeCount();
    }

    @Override
    public long getModificationCount() {
        return prototypes.getModificationCount();
    }

    // Inserts and extracts never change the contents, so transactions have nothing to revert
    @Override
    public T insert(T instance, TransactionContext transaction) {
        if (matcher.isEmpty(instance) || prototypes.contains(instance, exactPrototypeCondition)) {
            return matcher.getEmptyInstance();
        }
        return matcher.copy(instance);
    }

    /**
     * Start offering a prototype.
     * @param prototype A prototype, of which the quantity is ignored.
     * @return If the prototype was not offered yet.
     */
    public boolean add(T prototype) {
        if (matcher.isEmpty(prototype) || prototypes.contains(prototype, exactPrototypeCondition)) {
            return false;
        }
        T unit = matcher.withQuantity(prototype, 1);
        try (Transaction transaction = Transaction.openRoot()) {
            if (!matcher.isEmpty(prototypes.insert(unit, transaction))) {
                return false;
            }
            transaction.commit();
        }
        changeEmitter.emitAddition(unit, quantity);
        return true;
    }

    /**
     * Stop offering a prototype.
     * @param prototype A prototype, of which the quantity is ignored.
     * @return If the prototype was offered.
     */
    public boolean remove(T prototype) {
        T removed;
        try (Transaction transaction = Transaction.openRoot()) {
            removed = prototypes.extract(prototype, exactPrototypeCondition, 1, transaction);
            transaction.commit();
        }
        if (matcher.isEmpty(removed)) {
            return false;
        }
        changeEmitter.emitDeletion(removed, quantity);
        return true;
    }

    @Override
    public T extract(T prototype, M matchCondition, long maxQuantity, TransactionContext transaction) {
        if (maxQuantity <= 0) {
            return matcher.getEmptyInstance();
        }
        long extracted = Math.min(maxQuantity, quantity);
        if (matcher.hasCondition(matchCondition, quantifierCondition) && extracted < maxQuantity) {
            return matcher.getEmptyInstance();
        }
        Iterator<Map.Entry<T, Long>> stored = prototypes.iterate(prototype, matcher.withoutCondition(matchCondition, quantifierCondition));
        return stored.hasNext() ? withQuantityCopy(stored.next().getKey(), extracted) : matcher.getEmptyInstance();
    }

    @Override
    public T extract(long maxQuantity, TransactionContext transaction) {
        if (maxQuantity <= 0 || prototypes.getTypeCount() == 0) {
            return matcher.getEmptyInstance();
        }
        return withQuantityCopy(prototypes.getSlotPrototype(0), Math.min(maxQuantity, quantity));
    }

    // Stored prototypes may never be handed out
    protected T withQuantityCopy(T prototype, long quantity) {
        T instance = matcher.withQuantity(prototype, quantity);
        return instance == prototype ? matcher.copy(instance) : instance;
    }

    @Override
    public Iterator<Map.Entry<T, Long>> iterate() {
        return Iterators.transform(prototypes.iterate(), entry -> new AbstractMap.SimpleImmutableEntry<>(entry.getKey(), quantity));
    }

    @Override
    public Iterator<Map.Entry<T, Long>> iterate(T prototype, M matchCondition) {
        return Iterators.transform(prototypes.iterate(prototype, matchCondition), entry -> new AbstractMap.SimpleImmutableEntry<>(entry.getKey(), quantity));
    }

    @Override
    public T getSlotPrototype(int slot) {
        return prototypes.getSlotPrototype(slot);
    }

    @Override
    public long getSlotQuantity(int slot) {
        prototypes.getSlotPrototype(slot);
        return quantity;
    }

    @Override
    public boolean contains(T prototype, M matchCondition) {
        if (matcher.hasCondition(matchCondition, quantifierCondition) && matcher.getQuantity(prototype) > quantity) {
            return false;
        }
        return prototypes.contains(prototype, matcher.withoutCondition(matchCondition, quantifierCondition));
    }

    @Override
    public long getQuantity(T prototype, M matchCondition) {
        return prototypes.contains(prototype, matcher.withoutCondition(matchCondition, quantifierCondition)) ? quantity : 0;
    }

    @Override
    public void clear() {
        List<T> removed = Lists.newArrayList(Iterators.transform(prototypes.iterate(), Map.Entry::getKey));
        prototypes.clear();
        changeEmitter.beginBatch();
        try {
            for (T prototype : removed) {
                changeEmitter.emitDeletion(prototype, quantity);
            }
        } finally {
            changeEmitter.endBatch();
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

}
