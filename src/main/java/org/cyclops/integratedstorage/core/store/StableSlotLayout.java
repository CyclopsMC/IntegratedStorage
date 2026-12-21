package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Lists;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;

import javax.annotation.Nullable;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A view on the entries of a store in which each entry keeps its slot for as long as it is stored.
 *
 * When an entry is removed, its slot stays empty, so that callers that repeatedly extract from one slot never get another type.
 * A new entry takes the first slot that was already empty before the update in which the entry was found,
 * or else a new slot at the end. Empty slots at the end are dropped.
 *
 * The view follows the store lazily, by checking the store's modification count on each access.
 * Entries are recognized by their stored prototype instance, which a store keeps for as long as the entry exists.
 *
 * TODO: When updating to NeoForge's transaction-based transfer API (MC 1.21.9+), remove this class, its test and
 *  {@link org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery#getSlotLayout()},
 *  as ResourceHandlerBattery checks the resource on each extraction and needs no stable slots.
 *  Port GameTestsBatteryCapabilities#testItemHandlerExtractLoopOnOneSlot to ResourceHandlerBattery instead of removing it.
 *
 * @param <T> The instance type.
 * @author rubensworks
 */
public class StableSlotLayout<T> {

    private final IIngredientStore<T, ?> store;
    // The store slot of each layout slot, or -1 if the layout slot is empty
    private final IntList storeSlots = new IntArrayList();
    private final List<T> prototypes = Lists.newArrayList();
    private final Map<T, Integer> layoutSlots = new IdentityHashMap<>();
    private Object[] storeOrder = new Object[0];
    private long modificationCount = -1;

    public StableSlotLayout(IIngredientStore<T, ?> store) {
        this.store = store;
    }

    /**
     * @return The number of slots, including empty ones.
     */
    public int size() {
        update();
        return storeSlots.size();
    }

    /**
     * @param slot A slot.
     * @return The stored prototype in the slot, which must not be modified, or null if the slot is empty or out of bounds.
     */
    @Nullable
    public T getPrototype(int slot) {
        update();
        return slot >= 0 && slot < prototypes.size() ? prototypes.get(slot) : null;
    }

    /**
     * @param slot A slot.
     * @return The count of the entry in the slot, or 0 if the slot is empty or out of bounds.
     */
    public long getQuantity(int slot) {
        update();
        if (slot < 0 || slot >= storeSlots.size()) {
            return 0;
        }
        int storeSlot = storeSlots.getInt(slot);
        return storeSlot < 0 ? 0 : store.getSlotQuantity(storeSlot);
    }

    protected void update() {
        long currentModificationCount = store.getModificationCount();
        if (currentModificationCount == modificationCount) {
            return;
        }
        modificationCount = currentModificationCount;
        int typeCount = store.getTypeCount();
        if (typeCount == storeOrder.length && isSameStoreOrder(typeCount)) {
            return;
        }

        // Only slots that were empty before this update can be taken, so a slot never changes type between two accesses
        BitSet reusable = new BitSet();
        for (int slot = 0; slot < prototypes.size(); slot++) {
            if (prototypes.get(slot) == null) {
                reusable.set(slot);
            }
        }

        BitSet seen = new BitSet();
        IntList added = new IntArrayList();
        Object[] newStoreOrder = new Object[typeCount];
        for (int storeSlot = 0; storeSlot < typeCount; storeSlot++) {
            T prototype = store.getSlotPrototype(storeSlot);
            newStoreOrder[storeSlot] = prototype;
            Integer slot = layoutSlots.get(prototype);
            if (slot == null) {
                added.add(storeSlot);
            } else {
                storeSlots.set(slot.intValue(), storeSlot);
                seen.set(slot);
            }
        }
        storeOrder = newStoreOrder;

        for (int slot = 0; slot < prototypes.size(); slot++) {
            T prototype = prototypes.get(slot);
            if (prototype != null && !seen.get(slot)) {
                layoutSlots.remove(prototype);
                prototypes.set(slot, null);
                storeSlots.set(slot, -1);
            }
        }

        for (int i = 0; i < added.size(); i++) {
            int storeSlot = added.getInt(i);
            T prototype = store.getSlotPrototype(storeSlot);
            int slot = reusable.nextSetBit(0);
            if (slot >= 0) {
                reusable.clear(slot);
                prototypes.set(slot, prototype);
                storeSlots.set(slot, storeSlot);
            } else {
                slot = prototypes.size();
                prototypes.add(prototype);
                storeSlots.add(storeSlot);
            }
            layoutSlots.put(prototype, slot);
        }

        while (!prototypes.isEmpty() && prototypes.get(prototypes.size() - 1) == null) {
            prototypes.remove(prototypes.size() - 1);
            storeSlots.removeInt(storeSlots.size() - 1);
        }
    }

    protected boolean isSameStoreOrder(int typeCount) {
        for (int storeSlot = 0; storeSlot < typeCount; storeSlot++) {
            if (store.getSlotPrototype(storeSlot) != storeOrder[storeSlot]) {
                return false;
            }
        }
        return true;
    }

}
