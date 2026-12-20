package org.cyclops.integratedstorage.core.persist;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;

import java.util.List;

/**
 * The saved data of a single store, which is marked dirty on every modification of the store.
 * @author rubensworks
 */
public class StoreSavedData extends SavedData {

    /**
     * @param id The id of the saved data.
     * @param registries The registry lookup provider.
     * @return The type of the saved data of a store, which can only load existing stores.
     */
    public static SavedDataType<StoreSavedData> type(Identifier id, HolderLookup.Provider registries) {
        return new SavedDataType<>(id, level -> {
            throw new UnsupportedOperationException("Stores must be created through the StoreManager");
        }, level -> codec(registries));
    }

    public static Codec<StoreSavedData> codec(HolderLookup.Provider registries) {
        return CompoundTag.CODEC.comapFlatMap(tag -> {
            try {
                return DataResult.success(load(tag, registries));
            } catch (IllegalArgumentException e) {
                return DataResult.error(e::getMessage);
            }
        }, data -> data.save(registries));
    }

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

    public CompoundTag save(HolderLookup.Provider registries) {
        return serialize(data, registries);
    }

    /**
     * @param tag A serialized store.
     * @param registries The registry lookup provider.
     * @return The loaded saved data.
     * @throws IllegalArgumentException If the store can not be loaded.
     */
    public static StoreSavedData load(CompoundTag tag, HolderLookup.Provider registries) throws IllegalArgumentException {
        Identifier componentName = StoreSerializer.readComponentName(tag);
        IngredientComponent<?, ?> component = IngredientComponent.REGISTRY.getValue(componentName);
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
