package org.cyclops.integratedstorage.core.persist;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.slf4j.Logger;

import javax.annotation.Nullable;

/**
 * The saved registry of all stores of a world.
 * @author rubensworks
 */
public class StoreRegistry extends SavedData {

    public static final SavedDataType<StoreRegistry> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(StoreManager.FOLDER, "registry"),
            StoreRegistry::new,
            CompoundTag.CODEC.xmap(StoreRegistry::load, StoreRegistry::save));
    public static final String KEY_STORES = "Stores";
    public static final String KEY_ID = "Id";

    private static final Logger LOGGER = LogUtils.getLogger();

    private final Int2ObjectMap<StoreMeta> stores = new Int2ObjectOpenHashMap<>();

    @Nullable
    public StoreMeta get(int id) {
        return stores.get(id);
    }

    public void put(int id, StoreMeta meta) {
        stores.put(id, meta);
        setDirty();
    }

    public void remove(int id) {
        if (stores.remove(id) != null) {
            setDirty();
        }
    }

    public Int2ObjectMap<StoreMeta> getStores() {
        return Int2ObjectMaps.unmodifiable(stores);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Int2ObjectMap.Entry<StoreMeta> store : stores.int2ObjectEntrySet()) {
            CompoundTag entry = store.getValue().serialize();
            entry.putInt(KEY_ID, store.getIntKey());
            list.add(entry);
        }
        tag.put(KEY_STORES, list);
        return tag;
    }

    public static StoreRegistry load(CompoundTag tag) {
        StoreRegistry registry = new StoreRegistry();
        for (Tag entryTag : tag.getListOrEmpty(KEY_STORES)) {
            if (!(entryTag instanceof CompoundTag entry)) {
                LOGGER.warn("Skipping an invalid store registry entry: {}", entryTag);
                continue;
            }
            StoreMeta meta = StoreMeta.deserialize(entry);
            int id = entry.getIntOr(KEY_ID, -1);
            if (meta == null || id < 0) {
                LOGGER.warn("Skipping an invalid store registry entry: {}", entry);
                continue;
            }
            registry.stores.put(id, meta);
        }
        return registry;
    }

}
