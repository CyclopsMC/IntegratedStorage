package org.cyclops.integratedstorage.core.persist;

import com.mojang.logging.LogUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The saved registry of all stores of a world, with their component, capacity and owner.
 * @author rubensworks
 */
public class StoreRegistry extends SavedData {

    public static final String NAME = "integratedstorage_registry";
    public static final SavedData.Factory<StoreRegistry> FACTORY = new SavedData.Factory<>(StoreRegistry::new, StoreRegistry::load);
    public static final String KEY_STORES = "Stores";
    public static final String KEY_ID = "Id";

    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<UUID, StoreMeta> stores = new HashMap<>();

    @Nullable
    public StoreMeta get(UUID id) {
        return stores.get(id);
    }

    public void put(UUID id, StoreMeta meta) {
        stores.put(id, meta);
        setDirty();
    }

    public void remove(UUID id) {
        if (stores.remove(id) != null) {
            setDirty();
        }
    }

    public Map<UUID, StoreMeta> getStores() {
        return Collections.unmodifiableMap(stores);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        stores.forEach((id, meta) -> {
            CompoundTag entry = meta.serialize();
            entry.putUUID(KEY_ID, id);
            list.add(entry);
        });
        tag.put(KEY_STORES, list);
        return tag;
    }

    public static StoreRegistry load(CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        StoreRegistry registry = new StoreRegistry();
        for (Tag entryTag : tag.getList(KEY_STORES, Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) entryTag;
            StoreMeta meta = StoreMeta.deserialize(entry);
            if (meta == null || !entry.hasUUID(KEY_ID)) {
                LOGGER.warn("Skipping an invalid store registry entry: {}", entry);
                continue;
            }
            registry.stores.put(entry.getUUID(KEY_ID), meta);
        }
        return registry;
    }

}
