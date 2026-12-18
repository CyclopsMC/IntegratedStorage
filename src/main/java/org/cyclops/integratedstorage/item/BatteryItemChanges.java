package org.cyclops.integratedstorage.item;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Updates battery items whose contents changed through their capabilities, at the end of the server tick.
 *
 * Their content summary is recomputed at most once per tick, and empty stores are deleted,
 * but not within the call that emptied them, since a machine may insert right after extracting.
 *
 * @author rubensworks
 */
public final class BatteryItemChanges {

    private static final Set<ItemStack> CHANGED = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private BatteryItemChanges() {
    }

    /**
     * @param itemStack A battery item whose contents changed.
     */
    public static void markChanged(ItemStack itemStack) {
        CHANGED.add(itemStack);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (CHANGED.isEmpty()) {
            return;
        }
        List<ItemStack> changed;
        synchronized (CHANGED) {
            changed = new ArrayList<>(CHANGED);
            CHANGED.clear();
        }
        for (ItemStack itemStack : changed) {
            if (itemStack.getItem() instanceof ItemBlockIngredientBattery item) {
                item.updateContents(itemStack, false);
            }
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        CHANGED.clear();
    }

}
