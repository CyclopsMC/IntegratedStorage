package org.cyclops.integratedstorage.core.persist;

import com.google.common.math.LongMath;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.util.Util;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.IngredientInstanceWrapper;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Creates, loads and unloads the stores of a server.
 *
 * Each store has a non-negative id from {@link IntegratedStorage#globalCounters}.
 * It is saved in its own {@link StoreSavedData}, as "integratedstorage/store_&lt;id&gt;.dat"
 * in the data folder of the server, regardless of the dimension in which it is used.
 * NeoForge scans the root data folder for temporary files on every read of saved data,
 * so the subfolder keeps reads fast in worlds with many stores.
 *
 * Vanilla's {@link SavedDataStorage} keeps all saved data in memory until the server stops.
 * Therefore, holders of stores, such as loaded batteries, must add a reference to their store while they use it,
 * so that stores without references can be unloaded with {@link #unloadIfUnused(int)}.
 * This happens automatically after {@link GeneralConfig#unusedStoreUnloadMinutes}.
 * A store must not be used after it was unloaded.
 *
 * The {@link StoreRegistry} keeps track of the owner of each store.
 * Blocks that hold a store must claim it with {@link #claimForBlock(int, ResourceKey, BlockPos)}.
 *
 * New stores are written right away, and files of deleted stores are only removed after the next full save,
 * so that a crash can not reuse their ids, or lose stores that the last saved state still refers to.
 *
 * @author rubensworks
 */
public class StoreManager {

    public static final String FOLDER = "integratedstorage";
    public static final String NAME_PREFIX = "store_";
    public static final String GLOBALCOUNTER_KEY = "store";
    public static final int NO_STORE = -1;
    private static final int UNLOAD_CHECK_INTERVAL = 200;

    @Nullable
    private static StoreManager instance;

    private final MinecraftServer server;
    private final Int2ObjectMap<StoreSavedData> loaded = new Int2ObjectOpenHashMap<>();
    private final Int2IntMap references = new Int2IntOpenHashMap();
    private final Int2IntMap unreferencedSince = new Int2IntOpenHashMap();
    private final IntSet unloadedIds = new IntOpenHashSet();
    private final IntSet deleted = new IntOpenHashSet();
    private final Int2ObjectMap<Path> deletedSinceSave = new Int2ObjectOpenHashMap<>();
    private final Int2ObjectMap<Path> deletedBeforeSave = new Int2ObjectOpenHashMap<>();
    private final IntList discardedIds = new IntArrayList();
    private boolean folderPrepared;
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
        if (instance != null) {
            instance.deleteSavedFiles();
            instance.waitForIO();
        }
        instance = null;
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (instance != null) {
            // Full saves, such as autosaves, have finished before this event in the same tick
            instance.deleteSavedFiles();
            if (GeneralConfig.unusedStoreUnloadMinutes > 0 && event.getServer().getTickCount() % UNLOAD_CHECK_INTERVAL == 0) {
                instance.unloadUnused(GeneralConfig.unusedStoreUnloadMinutes * 60 * 20);
            }
        }
    }

    public static void onLevelSave(LevelEvent.Save event) {
        if (instance != null && event.getLevel() instanceof ServerLevel level
                && level.getServer() == instance.server && level.dimension() == Level.OVERWORLD) {
            instance.onSaved();
        }
    }

    /**
     * @param id A store id.
     * @return The id of the saved data of the store.
     */
    public static Identifier getName(int id) {
        return Identifier.fromNamespaceAndPath(FOLDER, NAME_PREFIX + id);
    }

    /**
     * @param id A store id.
     * @return The type of the saved data of the store.
     */
    public SavedDataType<StoreSavedData> getType(int id) {
        return StoreSavedData.type(getName(id), server.registryAccess());
    }

    /**
     * @param id A store id.
     * @return The file of the store.
     */
    public Path getDataFile(int id) {
        return getStorage().getDataFile(getName(id));
    }

    public MinecraftServer getServer() {
        return server;
    }

    public SavedDataStorage getStorage() {
        SavedDataStorage storage = server.getDataStorage();
        if (!folderPrepared) {
            folderPrepared = true;
            prepareFolder(storage);
        }
        return storage;
    }

    /**
     * Create the folder of the store files, since saving does not create it,
     * and remove temporary files that interrupted saves left behind in it.
     * NeoForge only removes those in the root data folder.
     * @param storage The data storage of the server.
     */
    protected void prepareFolder(SavedDataStorage storage) {
        Path folder = storage.getDataFile(getName(0)).getParent();
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            IntegratedStorage.clog(org.apache.logging.log4j.Level.ERROR, "Could not create the store folder " + folder + ": " + e.getMessage());
            return;
        }
        runOnIOThread(storage, () -> IOUtilities.tryCleanupTempFiles(folder, null));
    }

    /**
     * Run a task after the pending writes of the server's saved data, in order with them.
     * @param storage The data storage of the server.
     * @param task The task.
     */
    protected void runOnIOThread(SavedDataStorage storage, Runnable task) {
        storage.pendingWriteFuture = storage.pendingWriteFuture.thenRunAsync(task, Util.ioPool());
    }

    /**
     * Wait until all pending writes of the server's saved data have finished.
     */
    public void waitForIO() {
        getStorage().pendingWriteFuture.join();
    }

    /**
     * Write a store to its file, after the pending writes of the server's saved data.
     * @param id A store id.
     * @param data The saved data of the store.
     */
    protected void write(int id, StoreSavedData data) {
        CompoundTag tag = new CompoundTag();
        tag.put("data", data.save(server.registryAccess()));
        NbtUtils.addCurrentDataVersion(tag);
        Path file = getDataFile(id);
        runOnIOThread(getStorage(), () -> {
            try {
                Files.createDirectories(file.getParent());
                IOUtilities.writeNbtCompressed(tag, file);
            } catch (IOException e) {
                IntegratedStorage.clog(org.apache.logging.log4j.Level.ERROR, "Could not save store " + id + ": " + e.getMessage());
            }
        });
        data.setDirty(false);
    }

    public StoreRegistry getRegistry() {
        if (registry == null) {
            registry = getStorage().computeIfAbsent(StoreRegistry.TYPE);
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
        return create(component, capacity, store -> {});
    }

    /**
     * Create a new store with contents.
     * @param component The ingredient component.
     * @param capacity The capacity.
     * @param filler Fills the store before it is saved.
     * @return The id of the new store.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public <T, M> int create(IngredientComponent<T, M> component, long capacity, Consumer<IngredientStore<T, M>> filler) {
        IngredientStore<T, M> store = new IngredientStore<>(component, capacity, GeneralConfig.getCapacityPolicy(component));
        filler.accept(store);
        return add(new PersistedStore<>(store, List.of()), StoreOwner.NONE);
    }

    /**
     * Create a new empty store that is held by an item, in a transaction.
     * It is only written when the root transaction is committed, and it is discarded if the transaction is aborted,
     * so that simulated inserts into empty battery items do not write files or use up ids.
     * @param component The ingredient component.
     * @param capacity The capacity.
     * @param transaction The transaction.
     * @return The id of the new store.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public <T, M> int createForItem(IngredientComponent<T, M> component, long capacity, TransactionContext transaction) {
        // Discarded ids were never saved, and the counter is past them
        int id = discardedIds.isEmpty() ? nextId() : discardedIds.removeInt(discardedIds.size() - 1);
        IngredientStore<T, M> store = new IngredientStore<>(component, capacity, GeneralConfig.getCapacityPolicy(component));
        new CreationJournal(id, new StoreSavedData(new PersistedStore<>(store, List.of()))).create(transaction);
        return id;
    }

    protected int add(PersistedStore<?, ?> data, StoreOwner owner) {
        int id = nextId();
        StoreSavedData savedData = new StoreSavedData(data);
        getStorage().set(getType(id), savedData);
        // The counter and registry are only saved on a full save, so without this file a crash could hand out this id again
        write(id, savedData);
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
        return IntegratedStorage.globalCounters.get().getNext(GLOBALCOUNTER_KEY);
    }

    protected boolean isUsed(int id) {
        SavedDataStorage storage = getStorage();
        return getRegistry().get(id) != null || storage.cache.getOrDefault(getType(id), Optional.empty()).isPresent()
                || unloadedIds.contains(id) || deleted.contains(id) || Files.exists(getDataFile(id));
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
            IntegratedStorage.clog("Store " + id + " is already held by the block at " + current.pos() + " in " + current.dimension().identifier()
                    + ", so the block at " + pos + " in " + dimension.identifier() + " gets a copy with id " + copyId);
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
     * Permanently delete a store, such as an empty store of a battery that was broken, or the stores of merged batteries.
     * Holders of this store must not use it anymore.
     * Its file is only deleted after the next full save,
     * since a crash before it restores what still refers to the store, such as battery items that were merged.
     * @param id A store id.
     */
    public void delete(int id) {
        loaded.remove(id);
        references.remove(id);
        unreferencedSince.remove(id);
        deleted.add(id);
        getStorage().cache.remove(getType(id));
        unloadedIds.remove(id);
        deletedSinceSave.put(id, getDataFile(id));
        getRegistry().remove(id);
    }

    /**
     * Mark the stores that were deleted so far as saved, after a full save of the overworld,
     * which saved the registry and player data without them.
     * Their files are removed by the next {@link #deleteSavedFiles()}.
     */
    public void onSaved() {
        deletedBeforeSave.putAll(deletedSinceSave);
        deletedSinceSave.clear();
    }

    /**
     * Delete the files of stores that were deleted before the last full save.
     * This is done after the pending writes of the server's saved data.
     */
    public void deleteSavedFiles() {
        if (deletedBeforeSave.isEmpty()) {
            return;
        }
        Int2ObjectMap<Path> files = new Int2ObjectOpenHashMap<>(deletedBeforeSave);
        deletedBeforeSave.clear();
        // Pending writes of these stores finish first, so they can not recreate their files
        runOnIOThread(getStorage(), () -> {
            for (Int2ObjectMap.Entry<Path> file : files.int2ObjectEntrySet()) {
                try {
                    Files.deleteIfExists(file.getValue());
                } catch (IOException e) {
                    IntegratedStorage.clog(org.apache.logging.log4j.Level.ERROR, "Could not delete the file of store " + file.getIntKey() + ": " + e.getMessage());
                }
            }
        });
    }

    protected void setOwner(int id, StoreOwner owner) {
        StoreMeta meta = getMeta(id);
        if (meta != null) {
            getRegistry().put(id, meta.withOwner(owner));
        }
    }

    /**
     * @param id A store id.
     * @return If a loaded block holds the store.
     */
    public boolean isHeldByBlock(int id) {
        StoreMeta meta = getMeta(id);
        return meta != null && meta.owner() instanceof StoreOwner.Block block && isActiveBlockOwner(id, block);
    }

    /**
     * Why stores can or can not be merged.
     */
    public enum MergeCheck {
        OK,
        HELD_BY_BLOCK,
        OTHER_COMPONENT,
        DOES_NOT_FIT
    }

    /**
     * Check if {@link #merge(IntList, IngredientComponent, long)} can merge the given stores without losing contents.
     * @param ids Store ids. Missing stores are ignored.
     * @param component The ingredient component of the merged store.
     * @param capacity The capacity of the merged store.
     * @return If no store is held by a block, all stores have the given component, and their merged contents fit.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public <T, M> boolean canMerge(IntList ids, IngredientComponent<T, M> component, long capacity) {
        return checkMerge(NO_STORE, ids, component, capacity) == MergeCheck.OK;
    }

    /**
     * Check if the given stores can be merged without losing contents,
     * by {@link #merge(IntList, IngredientComponent, long)} or {@link #mergeInto(int, IntList, IngredientComponent, long)}.
     * @param targetId The store to merge into, or {@link #NO_STORE} for a new store.
     * @param ids Store ids. Missing stores are ignored.
     * @param component The ingredient component of the merged store.
     * @param capacity The capacity of the merged store.
     * @return The first reason why the stores can not be merged, or {@link MergeCheck#OK}.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    @SuppressWarnings("unchecked")
    public <T, M> MergeCheck checkMerge(int targetId, IntList ids, IngredientComponent<T, M> component, long capacity) {
        List<IIngredientStore<T, M>> stores = new ArrayList<>();
        if (targetId != NO_STORE) {
            stores.add(getTarget(targetId, component).store());
        }
        for (int id : ids) {
            if ((targetId != NO_STORE && id == targetId) || isHeldByBlock(id)) {
                return MergeCheck.HELD_BY_BLOCK;
            }
            IIngredientStore<?, ?> store = get(id);
            if (store == null) {
                continue;
            }
            if (store.getComponent() != component) {
                return MergeCheck.OTHER_COMPONENT;
            }
            stores.add((IIngredientStore<T, M>) store);
        }
        long used = 0;
        for (IIngredientStore<T, M> store : stores) {
            used = LongMath.saturatedAdd(used, store.getUsed());
        }
        // Types that are in multiple stores only have their overhead once, so the merged contents can only use less
        return used <= capacity || getMergedUsed(component, stores) <= capacity ? MergeCheck.OK : MergeCheck.DOES_NOT_FIT;
    }

    protected <T, M> long getMergedUsed(IngredientComponent<T, M> component, List<IIngredientStore<T, M>> stores) {
        IStoreCapacityPolicy<T> policy = GeneralConfig.getCapacityPolicy(component);
        Set<IngredientInstanceWrapper<T, M>> types = new HashSet<>();
        long used = 0;
        for (IIngredientStore<T, M> store : stores) {
            Iterator<Map.Entry<T, Long>> it = store.iterate();
            while (it.hasNext()) {
                Map.Entry<T, Long> entry = it.next();
                used = LongMath.saturatedAdd(used, LongMath.saturatedMultiply(policy.getUnitCost(entry.getKey()), entry.getValue()));
                if (types.add(component.wrap(entry.getKey()))) {
                    used = LongMath.saturatedAdd(used, policy.getTypeOverhead());
                }
            }
        }
        return used;
    }

    /**
     * Merge stores into a new store that is held by an item, and delete them.
     * Stores that are missing, held by a block, or of another component are skipped and kept.
     * Merged contents are not limited by the capacity, so check {@link #canMerge(IntList, IngredientComponent, long)} first.
     * @param ids Store ids.
     * @param component The ingredient component of the merged store.
     * @param capacity The capacity of the merged store.
     * @return The id of the merged store, or {@link #NO_STORE} if it would be empty.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public <T, M> int merge(IntList ids, IngredientComponent<T, M> component, long capacity) {
        IngredientStore<T, M> merged = new IngredientStore<>(component, capacity, GeneralConfig.getCapacityPolicy(component));
        List<CompoundTag> unknownEntries = new ArrayList<>();
        IntList mergedIds = restoreInto(merged, NO_STORE, ids, unknownEntries);
        int mergedId = merged.getTypeCount() > 0 || !unknownEntries.isEmpty()
                ? add(new PersistedStore<>(merged, unknownEntries), StoreOwner.ITEM) : NO_STORE;
        for (int id : mergedIds) {
            delete(id);
        }
        return mergedId;
    }

    /**
     * Merge stores into an existing store, change its capacity, and delete them.
     * Stores that are missing, held by a block, or of another component are skipped and kept.
     * Merged contents are not limited by the capacity,
     * so check {@link #checkMerge(int, IntList, IngredientComponent, long)} first.
     * @param targetId The store to merge into.
     * @param ids Store ids.
     * @param component The ingredient component of the target store.
     * @param capacity The new capacity of the target store.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     * @throws IllegalArgumentException If the target store does not exist or has another component.
     */
    public <T, M> void mergeInto(int targetId, IntList ids, IngredientComponent<T, M> component, long capacity) throws IllegalArgumentException {
        PersistedStore<T, M> target = getTarget(targetId, component);
        List<CompoundTag> unknownEntries = new ArrayList<>(target.unknownEntries());
        target.store().setCapacity(capacity);
        IntList mergedIds = restoreInto(target.store(), targetId, ids, unknownEntries);
        if (unknownEntries.size() != target.unknownEntries().size()) {
            getSavedData(targetId).setUnknownEntries(unknownEntries);
        }
        StoreMeta meta = getMeta(targetId);
        if (meta != null) {
            getRegistry().put(targetId, meta.withCapacity(capacity));
        }
        for (int id : mergedIds) {
            delete(id);
        }
    }

    @SuppressWarnings("unchecked")
    protected <T, M> PersistedStore<T, M> getTarget(int targetId, IngredientComponent<T, M> component) throws IllegalArgumentException {
        StoreSavedData data = getSavedData(targetId);
        if (data == null || data.getData().store().getComponent() != component) {
            throw new IllegalArgumentException("Store " + targetId + " does not exist or is not of " + component.getName());
        }
        return (PersistedStore<T, M>) data.getData();
    }

    /**
     * Restore the contents of stores into a target store, in one batch.
     * @return The ids of the stores that were restored, which must be deleted.
     */
    @SuppressWarnings("unchecked")
    protected <T, M> IntList restoreInto(IngredientStore<T, M> target, int targetId, IntList ids, List<CompoundTag> unknownEntries) {
        IngredientComponent<T, M> component = target.getComponent();
        IntList mergedIds = new IntArrayList();
        target.beginBatch();
        try {
            for (int id : ids) {
                if ((targetId != NO_STORE && id == targetId) || isHeldByBlock(id)) {
                    IntegratedStorage.clog(org.apache.logging.log4j.Level.WARN, "Store " + id + " is held by a block, so it is not merged");
                    continue;
                }
                StoreSavedData data = getSavedData(id);
                if (data == null || mergedIds.contains(id)) {
                    continue;
                }
                if (data.getData().store().getComponent() != component) {
                    IntegratedStorage.clog(org.apache.logging.log4j.Level.WARN, "Store " + id + " is of " + data.getData().store().getComponent().getName()
                            + " instead of " + component.getName() + ", so it is not merged");
                    continue;
                }
                PersistedStore<T, M> source = (PersistedStore<T, M>) data.getData();
                for (int slot = 0; slot < source.store().getTypeCount(); slot++) {
                    target.restore(source.store().getSlotPrototype(slot), source.store().getSlotQuantity(slot));
                }
                source.unknownEntries().forEach(tag -> unknownEntries.add(tag.copy()));
                mergedIds.add(id);
            }
        } finally {
            target.endBatch();
        }
        return mergedIds;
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
            if (deleted.contains(id)) {
                // Its file is kept until after the next full save
                return null;
            }
            if (unloadedIds.remove(id)) {
                // Unloaded stores are written asynchronously, so that write must finish before reading it again
                waitForIO();
            }
            data = getStorage().get(getType(id));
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
        if (data.isDirty()) {
            write(id, data);
        }
        getStorage().cache.remove(getType(id));
        unloadedIds.add(id);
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


    /**
     * A store created in a transaction, see {@link #createForItem(IngredientComponent, long, TransactionContext)}.
     */
    private class CreationJournal extends SnapshotJournal<Boolean> {

        private final int id;
        private final StoreSavedData data;
        private boolean created;

        private CreationJournal(int id, StoreSavedData data) {
            this.id = id;
            this.data = data;
        }

        private void create(TransactionContext transaction) {
            updateSnapshots(transaction);
            created = true;
            getStorage().set(getType(id), data);
            onLoaded(id, data);
            getRegistry().put(id, createMeta(data.getData(), StoreOwner.ITEM));
        }

        @Override
        protected Boolean createSnapshot() {
            return created;
        }

        @Override
        protected void revertToSnapshot(Boolean snapshot) {
            if (created && !snapshot) {
                created = false;
                loaded.remove(id);
                references.remove(id);
                unreferencedSince.remove(id);
                getStorage().cache.remove(getType(id));
                getRegistry().remove(id);
                discardedIds.add(id);
            }
        }

        @Override
        protected void onRootCommit(Boolean originalState) {
            // Not if it was deleted in the meantime
            if (created && loaded.get(id) == data) {
                write(id, data);
            }
        }
    }

}
