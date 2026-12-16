package org.cyclops.integratedstorage.core.persist;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.apache.logging.log4j.Level;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Creates, loads and unloads the stores of a server.
 *
 * Each store is saved in its own {@link StoreSavedData}, named "integratedstorage_&lt;uuid&gt;",
 * in the data folder of the overworld, regardless of the dimension in which it is used.
 *
 * Vanilla's {@link DimensionDataStorage} keeps all saved data in memory until the server stops.
 * Therefore, holders of stores, such as loaded batteries, must add a reference to their store while they use it,
 * so that stores without references can be unloaded with {@link #unloadIfUnused(UUID)}.
 * This happens automatically after {@link GeneralConfig#unusedStoreUnloadMinutes}, if that is positive.
 * A store must not be used after it was unloaded, as changes to it are lost.
 *
 * @author rubensworks
 */
public class StoreManager {

    public static final String NAME_PREFIX = "integratedstorage_";
    private static final int UNLOAD_CHECK_INTERVAL = 200;

    @Nullable
    private static StoreManager instance;

    private final MinecraftServer server;
    private final Map<UUID, StoreSavedData> loaded = new HashMap<>();
    private final Object2IntMap<UUID> references = new Object2IntOpenHashMap<>();
    private final Object2IntMap<UUID> unreferencedSince = new Object2IntOpenHashMap<>();
    private final Set<String> unloadedNames = new HashSet<>();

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

    public static String getName(UUID id) {
        return NAME_PREFIX + id;
    }

    public MinecraftServer getServer() {
        return server;
    }

    protected DimensionDataStorage getStorage() {
        return server.overworld().getDataStorage();
    }

    /**
     * Create a new empty store.
     * @param component The ingredient component.
     * @param capacity The capacity.
     * @return The id of the new store.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public <T, M> UUID create(IngredientComponent<T, M> component, long capacity) {
        return add(new PersistedStore<>(new IngredientStore<>(component, capacity, GeneralConfig.getCapacityPolicy(component)), List.of()));
    }

    protected UUID add(PersistedStore<?, ?> data) {
        UUID id = UUID.randomUUID();
        StoreSavedData savedData = new StoreSavedData(data);
        savedData.setDirty();
        getStorage().set(getName(id), savedData);
        onLoaded(id, savedData);
        return id;
    }

    /**
     * Get a store, and load it if needed.
     * @param id A store id.
     * @return The store, or null if it does not exist or failed to load.
     */
    @Nullable
    public IIngredientStore<?, ?> get(UUID id) {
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
    public <T, M> IIngredientStore<T, M> get(UUID id, IngredientComponent<T, M> component) {
        IIngredientStore<?, ?> store = get(id);
        return store != null && store.getComponent() == component ? (IIngredientStore<T, M>) store : null;
    }

    @Nullable
    protected StoreSavedData getSavedData(UUID id) {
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
                    IntegratedStorage.clog(Level.WARN, "Store " + id + " has " + unknown + " entries that could not be loaded, "
                            + "such as items of removed mods. They are kept, and are loaded again when they become available.");
                }
            }
        }
        return data;
    }

    protected void onLoaded(UUID id, StoreSavedData data) {
        loaded.put(id, data);
        if (!references.containsKey(id)) {
            unreferencedSince.put(id, server.getTickCount());
        }
    }

    public boolean isLoaded(UUID id) {
        return loaded.containsKey(id);
    }

    /**
     * Mark a store as in use, so that it is not unloaded.
     * @param id A store id.
     */
    public void addReference(UUID id) {
        references.mergeInt(id, 1, Integer::sum);
        unreferencedSince.removeInt(id);
    }

    /**
     * Undo a previous {@link #addReference(UUID)}.
     * @param id A store id.
     */
    public void removeReference(UUID id) {
        int count = references.getInt(id);
        if (count > 1) {
            references.put(id, count - 1);
            return;
        }
        if (count == 0) {
            IntegratedStorage.clog(Level.WARN, "Removed a reference to store " + id + " that has no references");
        }
        references.removeInt(id);
        if (loaded.containsKey(id)) {
            unreferencedSince.put(id, server.getTickCount());
        }
    }

    public int getReferences(UUID id) {
        return references.getInt(id);
    }

    /**
     * Save and unload a store if it is loaded and has no references.
     * @param id A store id.
     * @return If the store was unloaded.
     */
    public boolean unloadIfUnused(UUID id) {
        if (references.containsKey(id)) {
            return false;
        }
        StoreSavedData data = loaded.remove(id);
        unreferencedSince.removeInt(id);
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
                IntegratedStorage.clog(Level.ERROR, "Store " + id + " was modified after it was unloaded, so this change is lost");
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
        List<UUID> unused = unreferencedSince.object2IntEntrySet().stream()
                .filter(entry -> now - entry.getIntValue() >= minUnreferencedTicks)
                .map(Map.Entry::getKey)
                .toList();
        int unloaded = 0;
        for (UUID id : unused) {
            if (unloadIfUnused(id)) {
                unloaded++;
            }
        }
        return unloaded;
    }

}
