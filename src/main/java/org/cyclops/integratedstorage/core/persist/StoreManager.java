package org.cyclops.integratedstorage.core.persist;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Creates, loads and unloads the stores of a server.
 *
 * Each store has a non-negative id from {@link IntegratedStorage#globalCounters}.
 * It is saved in its own {@link StoreSavedData}, named "integratedstorage_store_&lt;id&gt;",
 * in the data folder of the overworld, regardless of the dimension in which it is used.
 *
 * Vanilla's {@link DimensionDataStorage} keeps all saved data in memory until the server stops.
 * Therefore, holders of stores, such as loaded batteries, must add a reference to their store while they use it,
 * so that stores without references can be unloaded with {@link #unloadIfUnused(int)}.
 * This happens automatically after {@link GeneralConfig#unusedStoreUnloadMinutes}.
 * A store must not be used after it was unloaded.
 *
 * The {@link StoreRegistry} keeps track of the owner of each store.
 * Blocks that hold a store must claim it with {@link #claimForBlock(int, ResourceKey, BlockPos)}.
 *
 * @author rubensworks
 */
public class StoreManager {

    public static final String NAME_PREFIX = "integratedstorage_store_";
    public static final String GLOBALCOUNTER_KEY = "store";
    public static final int NO_STORE = -1;
    private static final int UNLOAD_CHECK_INTERVAL = 200;

    @Nullable
    private static StoreManager instance;

    private final MinecraftServer server;
    private final Int2ObjectMap<StoreSavedData> loaded = new Int2ObjectOpenHashMap<>();
    private final Int2IntMap references = new Int2IntOpenHashMap();
    private final Int2IntMap unreferencedSince = new Int2IntOpenHashMap();
    private final Set<String> unloadedNames = new HashSet<>();
    @Nullable
    private StoreRegistry registry;

    public StoreManager(MinecraftServer server) {
        this.server = server;
    }

    /**
     * @return The store manager of the running server.
     * @throws IllegalStateException If no server is running.
     */
    public static StoreManager getInstance() throws IllegalStateException {
        if (instance == null) {
            throw new IllegalStateException("Stores can only be accessed while a server is running");
        }
        return instance;
    }

    /**
     * @return The store manager of the running server, or null if no server is running.
     */
    @Nullable
    public static StoreManager getInstanceOrNull() {
        return instance;
    }

    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        instance = new StoreManager(event.getServer());
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        instance = null;
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (instance != null && GeneralConfig.unusedStoreUnloadMinutes > 0
                && event.getServer().getTickCount() % UNLOAD_CHECK_INTERVAL == 0) {
            instance.unloadUnused(GeneralConfig.unusedStoreUnloadMinutes * 60 * 20);
        }
    }

    public static String getName(int id) {
        return NAME_PREFIX + id;
    }

    public MinecraftServer getServer() {
        return server;
    }

    protected DimensionDataStorage getStorage() {
        return server.overworld().getDataStorage();
    }

    public StoreRegistry getRegistry() {
        if (registry == null) {
            registry = getStorage().computeIfAbsent(StoreRegistry.FACTORY, StoreRegistry.NAME);
        }
        return registry;
    }

    /**
     * Create a new empty store.
     * @param component The ingredient component.
     * @param capacity The capacity.
     * @return The id of the new store.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public <T, M> int create(IngredientComponent<T, M> component, long capacity) {
        return add(new PersistedStore<>(new IngredientStore<>(component, capacity, GeneralConfig.getCapacityPolicy(component)), List.of()), StoreOwner.NONE);
    }

    protected int add(PersistedStore<?, ?> data, StoreOwner owner) {
        int id = nextId();
        StoreSavedData savedData = new StoreSavedData(data);
        savedData.setDirty();
        getStorage().set(getName(id), savedData);
        onLoaded(id, savedData);
        getRegistry().put(id, createMeta(data, owner));
        return id;
    }

    protected int nextId() {
        int id;
        int skipped = 0;
        while (isUsed(id = nextCounterValue())) {
            skipped++;
        }
        if (skipped > 0) {
            // The counter is saved separately from the stores, so it can fall behind after a crash
            IntegratedStorage.clog(org.apache.logging.log4j.Level.WARN, "Skipped " + skipped + " store ids that were already in use");
        }
        return id;
    }

    protected int nextCounterValue() {
        return IntegratedStorage.globalCounters.getNext(GLOBALCOUNTER_KEY);
    }

    protected boolean isUsed(int id) {
        String name = getName(id);
        DimensionDataStorage storage = getStorage();
        return getRegistry().get(id) != null || storage.cache.get(name) != null
                || unloadedNames.contains(name) || storage.getDataFile(name).exists();
    }

    protected StoreMeta createMeta(PersistedStore<?, ?> data, StoreOwner owner) {
        return new StoreMeta(data.store().getComponent().getName(), data.store().getCapacity(), owner);
    }

    /**
     * @param id A store id.
     * @return The registry information of the store, or null if it is not registered.
     */
    @Nullable
    public StoreMeta getMeta(int id) {
        return getRegistry().get(id);
    }

    /**
     * Claim a store for the block at the given position, such as when a battery is placed or loaded.
     * If another loaded block at a different position still holds the store, the store is copied to a new id.
     * @param id A store id.
     * @param dimension The dimension of the block.
     * @param pos The position of the block.
     * @return The id of the store that the block must use, or {@link #NO_STORE} if the store does not exist or failed to load.
     */
    public int claimForBlock(int id, ResourceKey<Level> dimension, BlockPos pos) {
        StoreMeta meta = getMeta(id);
        if (meta == null) {
            // Re-register stores that are missing in the registry, such as after the registry failed to load
            StoreSavedData data = getSavedData(id);
            if (data == null) {
                return NO_STORE;
            }
            meta = createMeta(data.getData(), StoreOwner.NONE);
        }
        StoreOwner.Block claim = new StoreOwner.Block(dimension, pos);
        if (meta.owner() instanceof StoreOwner.Block current && !current.equals(claim) && isActiveBlockOwner(id, current)) {
            StoreSavedData source = getSavedData(id);
            if (source == null) {
                return NO_STORE;
            }
            int copyId = add(source.getData().copy(), claim);
            IntegratedStorage.clog("Store " + id + " is already held by the block at " + current.pos() + " in " + current.dimension().location()
                    + ", so the block at " + pos + " in " + dimension.location() + " gets a copy with id " + copyId);
            return copyId;
        }
        getRegistry().put(id, meta.withOwner(claim));
        return id;
    }

    /**
     * Mark a store as held by an item, such as when a battery is broken.
     * @param id A store id.
     */
    public void releaseToItem(int id) {
        setOwner(id, StoreOwner.ITEM);
    }

    /**
     * Mark a store as not held by anything.
     * @param id A store id.
     */
    public void release(int id) {
        setOwner(id, StoreOwner.NONE);
    }

    /**
     * Permanently delete a store, such as an empty store of a battery that was broken.
     * Holders of this store must not use it anymore.
     * @param id A store id.
     */
    public void delete(int id) {
        loaded.remove(id);
        references.remove(id);
        unreferencedSince.remove(id);
        String name = getName(id);
        DimensionDataStorage storage = getStorage();
        storage.cache.remove(name);
        unloadedNames.remove(name);
        // Pending asynchronous writes of this store must not recreate its file
        IOUtilities.waitUntilIOWorkerComplete();
        try {
            Files.deleteIfExists(storage.getDataFile(name).toPath());
        } catch (IOException e) {
            IntegratedStorage.clog(org.apache.logging.log4j.Level.ERROR, "Could not delete the file of store " + id + ": " + e.getMessage());
        }
        getRegistry().remove(id);
    }

    protected void setOwner(int id, StoreOwner owner) {
        StoreMeta meta = getMeta(id);
        if (meta != null) {
            getRegistry().put(id, meta.withOwner(owner));
        }
    }

    /**
     * @param id A store id.
     * @param owner A block owner.
     * @return If the owner's block is loaded and still holds the store.
     */
    protected boolean isActiveBlockOwner(int id, StoreOwner.Block owner) {
        ServerLevel level = server.getLevel(owner.dimension());
        return level != null && level.isLoaded(owner.pos())
                && level.getBlockEntity(owner.pos()) instanceof IStoreHolder holder && holder.holdsStore(id);
    }

    /**
     * Get a store, and load it if needed.
     * @param id A store id.
     * @return The store, or null if it does not exist or failed to load.
     */
    @Nullable
    public IIngredientStore<?, ?> get(int id) {
        StoreSavedData data = getSavedData(id);
        return data == null ? null : data.getData().store();
    }

    /**
     * Get a store of the given component, and load it if needed.
     * @param id A store id.
     * @param component The expected ingredient component.
     * @return The store, or null if it does not exist, failed to load, or has another component.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    @Nullable
    @SuppressWarnings("unchecked")
    public <T, M> IIngredientStore<T, M> get(int id, IngredientComponent<T, M> component) {
        IIngredientStore<?, ?> store = get(id);
        return store != null && store.getComponent() == component ? (IIngredientStore<T, M>) store : null;
    }

    @Nullable
    protected StoreSavedData getSavedData(int id) {
        StoreSavedData data = loaded.get(id);
        if (data == null) {
            String name = getName(id);
            if (unloadedNames.remove(name)) {
                // Unloaded stores are written asynchronously, so that write must finish before reading it again
                IOUtilities.waitUntilIOWorkerComplete();
            }
            data = getStorage().get(StoreSavedData.FACTORY, name);
            if (data != null) {
                onLoaded(id, data);
                int unknown = data.getData().unknownEntries().size();
                if (unknown > 0) {
                    IntegratedStorage.clog(org.apache.logging.log4j.Level.WARN, "Store " + id + " has " + unknown + " entries that could not be loaded, "
                            + "such as items of removed mods. They are kept, and are loaded again when they become available.");
                }
            }
        }
        return data;
    }

    protected void onLoaded(int id, StoreSavedData data) {
        loaded.put(id, data);
        if (!references.containsKey(id)) {
            unreferencedSince.put(id, server.getTickCount());
        }
    }

    public boolean isLoaded(int id) {
        return loaded.containsKey(id);
    }

    /**
     * Mark a store as in use, so that it is not unloaded.
     * @param id A store id.
     */
    public void addReference(int id) {
        references.mergeInt(id, 1, Integer::sum);
        unreferencedSince.remove(id);
    }

    /**
     * Undo a previous {@link #addReference(int)}.
     * @param id A store id.
     */
    public void removeReference(int id) {
        int count = references.get(id);
        if (count > 1) {
            references.put(id, count - 1);
            return;
        }
        if (count == 0) {
            IntegratedStorage.clog(org.apache.logging.log4j.Level.WARN, "Removed a reference to store " + id + " that has no references");
        }
        references.remove(id);
        if (loaded.containsKey(id)) {
            unreferencedSince.put(id, server.getTickCount());
        }
    }

    public int getReferences(int id) {
        return references.get(id);
    }

    /**
     * Save and unload a store if it is loaded and has no references.
     * @param id A store id.
     * @return If the store was unloaded.
     */
    public boolean unloadIfUnused(int id) {
        if (references.containsKey(id)) {
            return false;
        }
        StoreSavedData data = loaded.remove(id);
        unreferencedSince.remove(id);
        if (data == null) {
            return false;
        }
        String name = getName(id);
        DimensionDataStorage storage = getStorage();
        data.save(storage.getDataFile(name), server.registryAccess());
        storage.cache.remove(name);
        unloadedNames.add(name);
        boolean[] warned = {false};
        data.getData().store().setModificationListener(() -> {
            if (!warned[0]) {
                warned[0] = true;
                IntegratedStorage.clog(org.apache.logging.log4j.Level.ERROR, "Store " + id + " was modified after it was unloaded, so this change is lost");
            }
        });
        return true;
    }

    /**
     * Unload all stores that have been loaded without references for at least the given duration.
     * @param minUnreferencedTicks The minimal number of ticks.
     * @return The number of unloaded stores.
     */
    public int unloadUnused(int minUnreferencedTicks) {
        int now = server.getTickCount();
        IntList unused = new IntArrayList();
        for (Int2IntMap.Entry entry : unreferencedSince.int2IntEntrySet()) {
            if (now - entry.getIntValue() >= minUnreferencedTicks) {
                unused.add(entry.getIntKey());
            }
        }
        int unloaded = 0;
        for (int id : unused) {
            if (unloadIfUnused(id)) {
                unloaded++;
            }
        }
        return unloaded;
    }

}
