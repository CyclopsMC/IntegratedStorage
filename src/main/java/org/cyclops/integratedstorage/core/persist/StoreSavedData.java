package org.cyclops.integratedstorage.core.persist;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.saveddata.SavedData;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;

import java.util.List;

/**
 * The saved data of a single store, which is marked dirty on every modification of the store.
 * @author rubensworks
 */
public class StoreSavedData extends SavedData {

    public static final SavedData.Factory<StoreSavedData> FACTORY = new SavedData.Factory<>(() -> {
        throw new UnsupportedOperationException("Stores must be created through the StoreManager");
    }, StoreSavedData::load);

    private PersistedStore<?, ?> data;

    public StoreSavedData(PersistedStore<?, ?> data) {
        this.data = data;
        data.store().setModificationListener(this::setDirty);
    }

    public PersistedStore<?, ?> getData() {
        return data;
    }

    /**
     * @param unknownEntries The saved entries that could not be loaded, which replace the current ones.
     */
    public void setUnknownEntries(List<CompoundTag> unknownEntries) {
        data = withUnknownEntries(data, unknownEntries);
        setDirty();
    }

    private static <T, M> PersistedStore<T, M> withUnknownEntries(PersistedStore<T, M> data, List<CompoundTag> unknownEntries) {
        return new PersistedStore<>(data.store(), unknownEntries);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return serialize(data, registries);
    }

    /**
     * @param tag A serialized store.
     * @param registries The registry lookup provider.
     * @return The loaded saved data.
     * @throws IllegalArgumentException If the store can not be loaded.
     */
    public static StoreSavedData load(CompoundTag tag, HolderLookup.Provider registries) throws IllegalArgumentException {
        ResourceLocation componentName = StoreSerializer.readComponentName(tag);
        IngredientComponent<?, ?> component = IngredientComponent.REGISTRY.get(componentName);
        if (component == null) {
            throw new IllegalArgumentException("Unknown ingredient component " + componentName);
        }
        return new StoreSavedData(deserialize(component, tag, registries));
    }

    private static <T, M> CompoundTag serialize(PersistedStore<T, M> data, HolderLookup.Provider registries) {
        return new StoreSerializer<>(data.store().getComponent()).serialize(registries, data);
    }

    private static <T, M> PersistedStore<T, M> deserialize(IngredientComponent<T, M> component, CompoundTag tag,
                                                           HolderLookup.Provider registries) {
        return new StoreSerializer<>(component).deserialize(registries, tag, GeneralConfig.getCapacityPolicy(component));
    }

}
