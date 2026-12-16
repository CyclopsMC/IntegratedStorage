package org.cyclops.integratedstorage.core.persist;

import com.mojang.logging.LogUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientSerializer;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Writes stores to NBT and reads them back.
 *
 * The format consists of a palette of prototypes in slot order, serialized with the component's serializer,
 * and a parallel array of counts.
 * Entries that can not be read, such as entries of removed mods, are kept in a separate list,
 * and are read again on every load, so that they come back once they can be read.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public class StoreSerializer<T, M> {

    public static final int FORMAT_VERSION = 1;
    public static final String KEY_FORMAT_VERSION = "FormatVersion";
    public static final String KEY_COMPONENT = "Component";
    public static final String KEY_CAPACITY = "Capacity";
    public static final String KEY_PALETTE = "Palette";
    public static final String KEY_COUNTS = "Counts";
    public static final String KEY_UNKNOWN = "Unknown";
    public static final String KEY_PROTOTYPE = "Prototype";
    public static final String KEY_COUNT = "Count";

    private static final Logger LOGGER = LogUtils.getLogger();

    private final IngredientComponent<T, M> component;
    private final IIngredientMatcher<T, M> matcher;
    private final IIngredientSerializer<T, M> serializer;

    public StoreSerializer(IngredientComponent<T, M> component) {
        this.component = component;
        this.matcher = component.getMatcher();
        this.serializer = component.getSerializer();
    }

    /**
     * @param tag A serialized store.
     * @return The name of the ingredient component of the serialized store.
     * @throws IllegalArgumentException If the tag has no valid component name.
     */
    public static ResourceLocation readComponentName(CompoundTag tag) throws IllegalArgumentException {
        String value = tag.getString(KEY_COMPONENT);
        ResourceLocation name = value.isEmpty() ? null : ResourceLocation.tryParse(value);
        if (name == null) {
            throw new IllegalArgumentException("Invalid ingredient component name: '" + value + "'");
        }
        return name;
    }

    /**
     * Write the given store.
     * Entries that fail to serialize are logged and left out.
     * @param lookupProvider The registry lookup provider.
     * @param data The store and its unknown entries, which are written without copying.
     * @return The serialized store.
     */
    public CompoundTag serialize(HolderLookup.Provider lookupProvider, PersistedStore<T, M> data) {
        IngredientStore<T, M> store = data.store();
        CompoundTag tag = new CompoundTag();
        tag.putInt(KEY_FORMAT_VERSION, FORMAT_VERSION);
        tag.putString(KEY_COMPONENT, component.getName().toString());
        tag.putLong(KEY_CAPACITY, store.getCapacity());

        ListTag palette = new ListTag();
        long[] counts = new long[store.getTypeCount()];
        int written = 0;
        for (int slot = 0; slot < store.getTypeCount(); slot++) {
            T prototype = store.getSlotPrototype(slot);
            long count = store.getSlotQuantity(slot);
            try {
                palette.add(serializer.serializeInstance(lookupProvider, prototype));
                counts[written++] = count;
            } catch (RuntimeException e) {
                LOGGER.error("Could not save {} x {}, it will be missing when the store is loaded again", count, prototype, e);
            }
        }
        tag.put(KEY_PALETTE, palette);
        tag.putLongArray(KEY_COUNTS, written == counts.length ? counts : Arrays.copyOf(counts, written));

        if (!data.unknownEntries().isEmpty()) {
            ListTag unknown = new ListTag();
            unknown.addAll(data.unknownEntries());
            tag.put(KEY_UNKNOWN, unknown);
        }
        return tag;
    }

    /**
     * Read a store, without checking its capacity.
     * @param lookupProvider The registry lookup provider.
     * @param tag A serialized store.
     * @param capacityPolicy The capacity policy of the new store.
     * @return The store and the entries that could not be read.
     * @throws IllegalArgumentException If the tag is not a valid store of this component in a supported format.
     */
    public PersistedStore<T, M> deserialize(HolderLookup.Provider lookupProvider, CompoundTag tag,
                                            IStoreCapacityPolicy<T> capacityPolicy) throws IllegalArgumentException {
        int formatVersion = tag.getInt(KEY_FORMAT_VERSION);
        if (formatVersion < 1 || formatVersion > FORMAT_VERSION) {
            throw new IllegalArgumentException("Unsupported store format version " + formatVersion);
        }
        ResourceLocation componentName = readComponentName(tag);
        if (!componentName.equals(component.getName())) {
            throw new IllegalArgumentException("Expected a store of " + component.getName() + ", got " + componentName);
        }
        long capacity = tag.getLong(KEY_CAPACITY);
        if (capacity < 0) {
            throw new IllegalArgumentException("Invalid store capacity " + capacity);
        }
        if (!(tag.get(KEY_PALETTE) instanceof ListTag palette)) {
            throw new IllegalArgumentException("Missing store palette");
        }
        long[] counts = tag.getLongArray(KEY_COUNTS);
        if (counts.length != palette.size()) {
            throw new IllegalArgumentException("The store palette has " + palette.size() + " entries, but there are " + counts.length + " counts");
        }

        IngredientStore<T, M> store = new IngredientStore<>(component, capacity, capacityPolicy);
        List<CompoundTag> unknownEntries = new ArrayList<>();
        for (int i = 0; i < palette.size(); i++) {
            restoreOrKeep(lookupProvider, store, palette.get(i), counts[i], unknownEntries);
        }
        for (Tag unknown : tag.getList(KEY_UNKNOWN, Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) unknown;
            restoreOrKeep(lookupProvider, store, entry.get(KEY_PROTOTYPE), entry.getLong(KEY_COUNT), unknownEntries);
        }
        return new PersistedStore<>(store, unknownEntries);
    }

    protected void restoreOrKeep(HolderLookup.Provider lookupProvider, IngredientStore<T, M> store,
                                 @Nullable Tag prototypeTag, long count, List<CompoundTag> unknownEntries) {
        if (prototypeTag == null || count <= 0) {
            LOGGER.warn("Skipping an invalid store entry with count {}: {}", count, prototypeTag);
            return;
        }
        T prototype = null;
        try {
            prototype = serializer.deserializeInstance(lookupProvider, prototypeTag);
        } catch (RuntimeException e) {
            // Unreadable entries are kept below
        }
        if (prototype == null || matcher.isEmpty(prototype)) {
            CompoundTag entry = new CompoundTag();
            entry.put(KEY_PROTOTYPE, prototypeTag.copy());
            entry.putLong(KEY_COUNT, count);
            unknownEntries.add(entry);
        } else {
            store.restore(prototype, count);
        }
    }

}
