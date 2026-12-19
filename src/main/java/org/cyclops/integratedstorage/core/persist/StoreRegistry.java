package org.cyclops.integratedstorage.core.persist;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

import javax.annotation.Nullable;

/**
 * The saved registry of all stores of a world.
 * @author rubensworks
 */
public class StoreRegistry extends SavedData {

    public static final String NAME = StoreManager.FOLDER + "/registry";
    public static final SavedData.Factory<StoreRegistry> FACTORY = new SavedData.Factory<>(StoreRegistry::new, StoreRegistry::load);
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

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Int2ObjectMap.Entry<StoreMeta> store : stores.int2ObjectEntrySet()) {
            CompoundTag entry = store.getValue().serialize();
            entry.putInt(KEY_ID, store.getIntKey());
            list.add(entry);
        }
        tag.put(KEY_STORES, list);
        return tag;
    }

    public static StoreRegistry load(CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        StoreRegistry registry = new StoreRegistry();
        for (Tag entryTag : tag.getList(KEY_STORES, Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) entryTag;
            StoreMeta meta = StoreMeta.deserialize(entry);
            if (meta == null || !entry.contains(KEY_ID, Tag.TAG_INT) || entry.getInt(KEY_ID) < 0) {
                LOGGER.warn("Skipping an invalid store registry entry: {}", entry);
                continue;
            }
            registry.stores.put(entry.getInt(KEY_ID), meta);
        }
        return registry;
    }

}
