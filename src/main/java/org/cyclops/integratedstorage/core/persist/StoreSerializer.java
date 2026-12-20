package org.cyclops.integratedstorage.core.persist;

import com.mojang.datafixers.DataFixer;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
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
 * Format version 1 was written in Minecraft 1.21.1, where prototypes were the serialized instances themselves.
 * Since then, they are written by the component's serializer into a compound,
 * so version 1 prototypes are upgraded when they are read.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public class StoreSerializer<T, M> {

    public static final int FORMAT_VERSION = 2;
    public static final int LEGACY_FORMAT_VERSION = 1;
    public static final int LEGACY_DATA_VERSION = 3955;
    public static final String KEY_INSTANCE = "i";
    public static final String KEY_EXTENDED_COUNT = "ExtendedCount";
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
    public static Identifier readComponentName(CompoundTag tag) throws IllegalArgumentException {
        String value = tag.getStringOr(KEY_COMPONENT, "");
        Identifier name = value.isEmpty() ? null : Identifier.tryParse(value);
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
                TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, lookupProvider);
                serializer.serializeInstance(output, prototype);
                palette.add(output.buildResult());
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
        int formatVersion = tag.getIntOr(KEY_FORMAT_VERSION, 0);
        if (formatVersion < 1 || formatVersion > FORMAT_VERSION) {
            throw new IllegalArgumentException("Unsupported store format version " + formatVersion);
        }
        Identifier componentName = readComponentName(tag);
        if (!componentName.equals(component.getName())) {
            throw new IllegalArgumentException("Expected a store of " + component.getName() + ", got " + componentName);
        }
        long capacity = tag.getLongOr(KEY_CAPACITY, 0);
        if (capacity < 0) {
            throw new IllegalArgumentException("Invalid store capacity " + capacity);
        }
        if (!(tag.get(KEY_PALETTE) instanceof ListTag palette)) {
            throw new IllegalArgumentException("Missing store palette");
        }
        long[] counts = tag.getLongArray(KEY_COUNTS).orElseGet(() -> new long[0]);
        if (counts.length != palette.size()) {
            throw new IllegalArgumentException("The store palette has " + palette.size() + " entries, but there are " + counts.length + " counts");
        }

        IngredientStore<T, M> store = new IngredientStore<>(component, capacity, capacityPolicy);
        List<CompoundTag> unknownEntries = new ArrayList<>();
        boolean legacy = formatVersion == LEGACY_FORMAT_VERSION;
        for (int i = 0; i < palette.size(); i++) {
            restoreOrKeep(lookupProvider, store, upgrade(palette.get(i), legacy), counts[i], unknownEntries);
        }
        for (Tag unknown : tag.getListOrEmpty(KEY_UNKNOWN)) {
            if (unknown instanceof CompoundTag entry) {
                restoreOrKeep(lookupProvider, store, upgrade(entry.get(KEY_PROTOTYPE), legacy), entry.getLongOr(KEY_COUNT, 0), unknownEntries);
            }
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
        if (prototypeTag instanceof CompoundTag compound) {
            try {
                // Value inputs return partial values on errors, which would drop unknown data such as data components of removed mods
                ProblemReporter.Collector problems = new ProblemReporter.Collector();
                prototype = serializer.deserializeInstance(TagValueInput.create(problems, lookupProvider, compound));
                if (!problems.isEmpty()) {
                    prototype = null;
                }
            } catch (RuntimeException e) {
                // Unreadable entries are kept below
            }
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

    /**
     * Upgrade an item or fluid prototype of format version 1 to the current format of Common Capabilities.
     * Version 1 item prototypes are also updated from Minecraft 1.21.1 with the game's data fixers.
     * Prototypes of other components are kept as they are, so their serializers must read their own older format.
     * @param prototypeTag A serialized prototype.
     * @param legacy If the prototype has format version 1.
     * @return The prototype in the current format.
     */
    @Nullable
    protected Tag upgrade(@Nullable Tag prototypeTag, boolean legacy) {
        if (!legacy || !(prototypeTag instanceof CompoundTag instance)
                || (component != IngredientComponent.ITEMSTACK && component != IngredientComponent.FLUIDSTACK)) {
            return prototypeTag;
        }
        instance = instance.copy();
        Tag extendedCount = instance.remove(KEY_EXTENDED_COUNT);
        if (component == IngredientComponent.ITEMSTACK) {
            try {
                instance = (CompoundTag) getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, instance),
                        LEGACY_DATA_VERSION, SharedConstants.getCurrentVersion().dataVersion().version()).getValue();
            } catch (RuntimeException e) {
                LOGGER.warn("Could not update the store entry {} from Minecraft 1.21.1", instance, e);
            }
        }
        CompoundTag upgraded = new CompoundTag();
        upgraded.put(KEY_INSTANCE, instance);
        if (extendedCount != null) {
            upgraded.put(KEY_EXTENDED_COUNT, extendedCount);
        }
        return upgraded;
    }

    protected DataFixer getDataFixer() {
        return DataFixers.getDataFixer();
    }

}
