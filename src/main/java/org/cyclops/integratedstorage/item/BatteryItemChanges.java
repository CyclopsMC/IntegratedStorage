package org.cyclops.integratedstorage.item;

import it.unimi.dsi.fastutil.objects.Reference2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.cyclops.integratedstorage.RegistryEntries;

import java.util.Objects;

/**
 * Updates battery items whose contents changed through their capabilities, at the end of the server tick.
 *
 * Their content summary is recomputed at most once per tick, and empty stores are deleted,
 * but not within the call that emptied them, since a machine may insert right after extracting.
 *
 * @author rubensworks
 */
public final class BatteryItemChanges {

    // With the store that each item had when it changed, so that accesses that now refer to another item are skipped
    private static final Reference2IntMap<ItemAccess> CHANGED = new Reference2IntLinkedOpenHashMap<>();

    private BatteryItemChanges() {
    }

    /**
     * @param access The access to a battery item whose contents changed.
     * @param storeId The store of the item.
     */
    public static void markChanged(ItemAccess access, int storeId) {
        CHANGED.put(access, storeId);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (CHANGED.isEmpty()) {
            return;
        }
        Reference2IntMap<ItemAccess> changed = new Reference2IntLinkedOpenHashMap<>(CHANGED);
        CHANGED.clear();
        for (Reference2IntMap.Entry<ItemAccess> entry : changed.reference2IntEntrySet()) {
            ItemAccess access = entry.getKey();
            ItemResource resource = access.getResource();
            if (resource.getItem() instanceof ItemBlockIngredientBattery item
                    && Objects.equals(resource.get(RegistryEntries.COMPONENT_STORE_ID), entry.getIntValue())) {
                item.updateContents(access);
            }
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        CHANGED.clear();
    }

}
