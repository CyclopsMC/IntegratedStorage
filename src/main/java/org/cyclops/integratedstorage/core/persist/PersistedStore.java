package org.cyclops.integratedstorage.core.persist;

import net.minecraft.nbt.CompoundTag;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import java.util.List;

/**
 * A store, together with its saved entries that could not be loaded, such as entries of removed mods.
 * Those entries are kept as-is, so that they are written back unchanged.
 * @param store The store.
 * @param unknownEntries The saved entries that could not be loaded.
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public record PersistedStore<T, M>(IngredientStore<T, M> store, List<CompoundTag> unknownEntries) {

    public PersistedStore {
        unknownEntries = List.copyOf(unknownEntries);
    }

    /**
     * @return A deep copy, with the same slot order.
     */
    public PersistedStore<T, M> copy() {
        IngredientStore<T, M> copy = new IngredientStore<>(store.getComponent(), store.getCapacity(), store.getCapacityPolicy());
        for (int slot = 0; slot < store.getTypeCount(); slot++) {
            copy.restore(store.getSlotPrototype(slot), store.getSlotQuantity(slot));
        }
        return new PersistedStore<>(copy, unknownEntries.stream().map(CompoundTag::copy).toList());
    }

}
