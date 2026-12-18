package org.cyclops.integratedstorage.core.battery;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientInstanceWrapper;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Changes to the contents of a battery item that are kept in the item instead of in its store.
 *
 * Callers of fluid handler items, such as NeoForge's FluidUtil, simulate by executing on a copy of the item.
 * Since a copy shares the store of the item, changes are staged in the item,
 * and only applied to the store when the item itself is used, such as when it is in a player's inventory or is placed.
 * Copies that are discarded take their staged changes with them.
 *
 * The nonce makes items with staged changes unique, so that they do not stack.
 *
 * TODO: Remove when updating to NeoForge's transaction-based transfer API (MC 1.21.9+), where simulations are aborted transactions.
 *
 * @param <T> The instance type.
 * @author rubensworks
 */
public final class StagedChanges<T> {

    public static final Codec<StagedChanges<?>> CODEC = ResourceLocation.CODEC.partialDispatch("type",
            changes -> DataResult.success(changes.getType().getId()), StagedChanges::getMapCodec);

    public static final StreamCodec<RegistryFriendlyByteBuf, StagedChanges<?>> STREAM_CODEC = StreamCodec.of(StagedChanges::encode, StagedChanges::decode);

    private final IBatteryType<T, ?> type;
    private final long nonce;
    private final Map<IngredientInstanceWrapper<T, ?>, Long> changes;

    protected StagedChanges(IBatteryType<T, ?> type, long nonce, Map<IngredientInstanceWrapper<T, ?>, Long> changes) {
        this.type = type;
        this.nonce = nonce;
        this.changes = Collections.unmodifiableMap(changes);
    }

    /**
     * @param type The battery type.
     * @param nonce A value that makes these changes unique.
     * @param changes Prototypes and their change in quantity. Changes to the same prototype are summed.
     */
    public StagedChanges(IBatteryType<T, ?> type, long nonce, List<Entry<T>> changes) {
        this(type, nonce, sum(type, changes));
    }

    /**
     * @param type The battery type.
     * @return New changes without entries, with a random nonce.
     * @param <T> The instance type.
     */
    public static <T> StagedChanges<T> create(IBatteryType<T, ?> type) {
        return new StagedChanges<>(type, ThreadLocalRandom.current().nextLong(), new LinkedHashMap<>());
    }

    protected static <T> Map<IngredientInstanceWrapper<T, ?>, Long> sum(IBatteryType<T, ?> type, List<Entry<T>> changes) {
        Map<IngredientInstanceWrapper<T, ?>, Long> sum = new LinkedHashMap<>();
        for (Entry<T> entry : changes) {
            add(type, sum, entry.prototype(), entry.change());
        }
        return sum;
    }

    protected static <T> void add(IBatteryType<T, ?> type, Map<IngredientInstanceWrapper<T, ?>, Long> changes, T prototype, long change) {
        IIngredientMatcher<T, ?> matcher = type.getIngredientComponent().getMatcher();
        if (change == 0 || matcher.isEmpty(prototype)) {
            return;
        }
        IngredientInstanceWrapper<T, ?> key = type.getIngredientComponent().wrap(matcher.withQuantity(prototype, 1));
        long sum = changes.getOrDefault(key, 0L) + change;
        if (sum == 0) {
            changes.remove(key);
        } else {
            changes.put(key, sum);
        }
    }

    public IBatteryType<T, ?> getType() {
        return type;
    }

    public long getNonce() {
        return nonce;
    }

    /**
     * @return The prototypes, with a quantity of one, and their change in quantity, which is never zero.
     */
    public List<Entry<T>> getEntries() {
        List<Entry<T>> entries = new ArrayList<>(changes.size());
        changes.forEach((key, change) -> entries.add(new Entry<>(key.getInstance(), change)));
        return entries;
    }

    public boolean isEmpty() {
        return changes.isEmpty();
    }

    /**
     * @param prototype A prototype, of which the quantity is ignored.
     * @param change The change in quantity.
     * @return These changes with the given change added.
     */
    public StagedChanges<T> with(T prototype, long change) {
        Map<IngredientInstanceWrapper<T, ?>, Long> updated = new LinkedHashMap<>(changes);
        add(type, updated, prototype, change);
        return new StagedChanges<>(type, nonce, updated);
    }

    /**
     * Apply these changes to a store.
     * Additions are not limited by the capacity, since they were accepted when they were staged.
     * Removals are limited to what the store holds, which only differs when copies of an item changed the store as well.
     * @param store A store of the battery type's component.
     * @param <M> The matching condition parameter.
     */
    public <M> void applyTo(IIngredientStore<T, M> store) {
        IIngredientMatcher<T, M> matcher = store.getComponent().getMatcher();
        M exact = matcher.getExactMatchNoQuantityCondition();
        changes.forEach((key, change) -> {
            T prototype = key.getInstance();
            if (change > 0) {
                if (store instanceof IngredientStore<T, M> ingredientStore) {
                    ingredientStore.restore(prototype, change);
                } else {
                    store.insert(matcher.withQuantity(prototype, change), false);
                }
            } else {
                store.extract(prototype, exact, -change, false);
            }
        });
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || (obj instanceof StagedChanges<?> other && type == other.type && nonce == other.nonce && changes.equals(other.changes));
    }

    @Override
    public int hashCode() {
        return 31 * (31 * type.hashCode() + Long.hashCode(nonce)) + changes.hashCode();
    }

    @Override
    public String toString() {
        return "StagedChanges{type=" + type.getId() + ", nonce=" + nonce + ", changes=" + getEntries() + "}";
    }

    protected static DataResult<MapCodec<? extends StagedChanges<?>>> getMapCodec(ResourceLocation id) {
        IBatteryType<?, ?> type = BatteryTypeRegistry.getInstance().getBatteryType(id);
        if (type == null) {
            return DataResult.error(() -> "Unknown battery type " + id);
        }
        return DataResult.success(mapCodec(type));
    }

    protected static <T> MapCodec<StagedChanges<T>> mapCodec(IBatteryType<T, ?> type) {
        return RecordCodecBuilder.mapCodec(builder -> builder.group(
                Codec.LONG.fieldOf("nonce").forGetter(StagedChanges::getNonce),
                LockedTypes.lenientListCodec(Entry.codec(type.getPrototypeCodec())).fieldOf("changes").forGetter(StagedChanges::getEntries)
        ).apply(builder, (nonce, changes) -> new StagedChanges<>(type, nonce, changes)));
    }

    protected static void encode(RegistryFriendlyByteBuf buf, StagedChanges<?> changes) {
        ResourceLocation.STREAM_CODEC.encode(buf, changes.getType().getId());
        encodeEntries(buf, changes);
    }

    protected static <T> void encodeEntries(RegistryFriendlyByteBuf buf, StagedChanges<T> changes) {
        StreamCodec<RegistryFriendlyByteBuf, T> prototypeCodec = changes.getType().getPrototypeStreamCodec();
        buf.writeLong(changes.getNonce());
        List<Entry<T>> entries = changes.getEntries();
        buf.writeVarInt(entries.size());
        for (Entry<T> entry : entries) {
            prototypeCodec.encode(buf, entry.prototype());
            buf.writeLong(entry.change());
        }
    }

    protected static StagedChanges<?> decode(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = ResourceLocation.STREAM_CODEC.decode(buf);
        IBatteryType<?, ?> type = BatteryTypeRegistry.getInstance().getBatteryType(id);
        if (type == null) {
            throw new DecoderException("Unknown battery type " + id);
        }
        return decodeEntries(buf, type);
    }

    protected static <T> StagedChanges<T> decodeEntries(RegistryFriendlyByteBuf buf, IBatteryType<T, ?> type) {
        long nonce = buf.readLong();
        int size = buf.readVarInt();
        if (size < 0 || size > buf.readableBytes()) {
            throw new DecoderException("Invalid number of staged changes: " + size);
        }
        StreamCodec<RegistryFriendlyByteBuf, T> prototypeCodec = type.getPrototypeStreamCodec();
        List<Entry<T>> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry<>(prototypeCodec.decode(buf), buf.readLong()));
        }
        return new StagedChanges<>(type, nonce, entries);
    }

    /**
     * @param prototype A prototype.
     * @param change The change in quantity.
     * @param <T> The instance type.
     */
    public record Entry<T>(T prototype, long change) {
        public static <T> Codec<Entry<T>> codec(Codec<T> prototypeCodec) {
            return RecordCodecBuilder.create(builder -> builder.group(
                    prototypeCodec.fieldOf("prototype").forGetter(Entry::prototype),
                    Codec.LONG.fieldOf("change").forGetter(Entry::change)
            ).apply(builder, Entry::new));
        }
    }

}
