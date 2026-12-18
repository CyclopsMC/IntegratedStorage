package org.cyclops.integratedstorage.item;

import com.google.common.collect.MapMaker;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Collections;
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

    // Weak and identity based, so that items that are no longer used are not kept until the next tick, or after the server stopped
    private static final Set<ItemStack> CHANGED = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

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
        List<ItemStack> changed = new ArrayList<>(CHANGED);
        CHANGED.removeAll(changed);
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
