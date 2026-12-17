package org.cyclops.integratedstorage.core.battery;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A small summary of the contents of a battery, so that items and clients do not need the store itself.
 * @param used The used capacity.
 * @param typeCount The number of distinct prototypes.
 * @param top The entries with the largest quantities.
 * @author rubensworks
 */
public record ContentSummary(long used, int typeCount, Top<?> top) {

    public static final int MAX_TOP_ENTRIES = 9;
    public static final ContentSummary EMPTY = new ContentSummary(0, 0, Top.EMPTY);

    public static final Codec<ContentSummary> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.LONG.optionalFieldOf("used", 0L).forGetter(ContentSummary::used),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("type_count").forGetter(ContentSummary::typeCount),
            // Entries of removed battery types or prototypes are dropped
            Top.CODEC.lenientOptionalFieldOf("top", Top.EMPTY).forGetter(ContentSummary::top)
    ).apply(builder, ContentSummary::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ContentSummary> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, ContentSummary::used,
            ByteBufCodecs.VAR_INT, ContentSummary::typeCount,
            Top.STREAM_CODEC, ContentSummary::top,
            ContentSummary::new
    );

    /**
     * @param type The battery type of the store.
     * @param store A store.
     * @return The summary of the store.
     * @throws IllegalArgumentException If the store does not belong to the battery type.
     */
    public static ContentSummary of(IBatteryType<?, ?> type, IIngredientStore<?, ?> store) throws IllegalArgumentException {
        if (type.getIngredientComponent() != store.getComponent()) {
            throw new IllegalArgumentException("The store of " + store.getComponent().getName() + " does not belong to the battery type " + type.getId());
        }
        return new ContentSummary(store.getUsed(), store.getTypeCount(), Top.of(type, store));
    }

    /**
     * Summarize stores that are not merged yet.
     * Merged stores can share prototypes, so the type count is an upper bound,
     * and the top entries only take into account the top entries of the given summaries.
     * @param summaries Summaries of stores of the same battery type.
     * @return An estimate of the summary of the merged stores.
     */
    public static ContentSummary estimateMerge(List<ContentSummary> summaries) {
        long used = 0;
        int typeCount = 0;
        for (ContentSummary summary : summaries) {
            used = saturatedAdd(used, summary.used());
            typeCount = (int) Math.min(Integer.MAX_VALUE, (long) typeCount + summary.typeCount());
        }
        return new ContentSummary(used, typeCount, Top.merge(summaries.stream().map(ContentSummary::top).toList()));
    }

    /**
     * @param capacity The capacity of the battery.
     * @return The used fraction of the capacity, between 0 and 1.
     */
    public double getFill(long capacity) {
        return capacity <= 0 ? 0 : Math.clamp((double) used / capacity, 0, 1);
    }

    /**
     * @param cells The number of cells to show entries in.
     * @return The number of top entries to show, where the last cell is kept free if not all types fit.
     */
    public int getShownEntries(int cells) {
        int entries = Math.min(top.entries().size(), cells);
        return typeCount > cells ? Math.min(entries, cells - 1) : entries;
    }

    protected static long saturatedAdd(long a, long b) {
        long sum = a + b;
        return ((a ^ sum) & (b ^ sum)) < 0 ? Long.MAX_VALUE : sum;
    }

    /**
     * An entry of a summary.
     * Prototypes do not implement equality, so compare entries with {@link Top#equals(Object)}.
     * @param prototype A prototype with a quantity of one, which must not be modified.
     * @param quantity The quantity of the prototype.
     * @param <T> The instance type.
     */
    public record Entry<T>(T prototype, long quantity) {

        public static <T> Codec<Entry<T>> codec(Codec<T> prototypeCodec) {
            return RecordCodecBuilder.create(builder -> builder.group(
                    prototypeCodec.fieldOf("prototype").forGetter(Entry::prototype),
                    Codec.LONG.fieldOf("quantity").forGetter(Entry::quantity)
            ).apply(builder, Entry::new));
        }

    }

    /**
     * The entries of a summary with the largest quantities, in descending order of quantity.
     * Entries with an equal quantity are in slot order.
     * @param type The battery type of the entries, or null if there are none.
     * @param entries The entries.
     * @param <T> The instance type.
     */
    public record Top<T>(@Nullable IBatteryType<T, ?> type, List<Entry<T>> entries) {

        public static final Top<?> EMPTY = new Top<>(null, List.of());

        public static final Codec<Top<?>> CODEC = ResourceLocation.CODEC.partialDispatch("type", Top::getTypeId, Top::getMapCodec);

        public static final StreamCodec<RegistryFriendlyByteBuf, Top<?>> STREAM_CODEC = StreamCodec.of(Top::encode, Top::decode);

        protected static DataResult<ResourceLocation> getTypeId(Top<?> top) {
            if (top.type() == null) {
                return DataResult.error(() -> "Empty entries have no type");
            }
            return DataResult.success(top.type().getId());
        }

        protected static DataResult<MapCodec<? extends Top<?>>> getMapCodec(ResourceLocation id) {
            IBatteryType<?, ?> type = BatteryTypeRegistry.getInstance().getBatteryType(id);
            if (type == null) {
                return DataResult.error(() -> "Unknown battery type " + id);
            }
            return DataResult.success(mapCodec(type));
        }

        protected static <T> MapCodec<Top<T>> mapCodec(IBatteryType<T, ?> type) {
            return Entry.codec(type.getPrototypeCodec()).listOf().fieldOf("entries")
                    .xmap(entries -> new Top<>(type, List.copyOf(entries)), Top::entries);
        }

        protected static void encode(RegistryFriendlyByteBuf buf, Top<?> top) {
            buf.writeBoolean(top.type() != null);
            if (top.type() != null) {
                ResourceLocation.STREAM_CODEC.encode(buf, top.type().getId());
                encodeEntries(buf, top);
            }
        }

        protected static <T> void encodeEntries(RegistryFriendlyByteBuf buf, Top<T> top) {
            StreamCodec<RegistryFriendlyByteBuf, T> prototypeCodec = top.type().getPrototypeStreamCodec();
            buf.writeVarInt(top.entries().size());
            for (Entry<T> entry : top.entries()) {
                prototypeCodec.encode(buf, entry.prototype());
                buf.writeVarLong(entry.quantity());
            }
        }

        protected static Top<?> decode(RegistryFriendlyByteBuf buf) {
            if (!buf.readBoolean()) {
                return EMPTY;
            }
            ResourceLocation id = ResourceLocation.STREAM_CODEC.decode(buf);
            IBatteryType<?, ?> type = BatteryTypeRegistry.getInstance().getBatteryType(id);
            if (type == null) {
                throw new DecoderException("Unknown battery type " + id);
            }
            return decodeEntries(buf, type);
        }

        protected static <T> Top<T> decodeEntries(RegistryFriendlyByteBuf buf, IBatteryType<T, ?> type) {
            int size = buf.readVarInt();
            if (size < 0 || size > MAX_TOP_ENTRIES) {
                throw new DecoderException("Invalid number of summary entries: " + size);
            }
            StreamCodec<RegistryFriendlyByteBuf, T> prototypeCodec = type.getPrototypeStreamCodec();
            List<Entry<T>> entries = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                entries.add(new Entry<>(prototypeCodec.decode(buf), buf.readVarLong()));
            }
            return new Top<>(type, List.copyOf(entries));
        }

        @SuppressWarnings("unchecked")
        protected static <T, M> Top<?> of(IBatteryType<?, ?> type, IIngredientStore<T, M> store) {
            int typeCount = store.getTypeCount();
            if (typeCount == 0) {
                return EMPTY;
            }
            int size = Math.min(typeCount, MAX_TOP_ENTRIES);
            int[] slots = new int[size];
            long[] quantities = new long[size];
            int count = 0;
            for (int slot = 0; slot < typeCount; slot++) {
                long quantity = store.getSlotQuantity(slot);
                if (count == size && quantity <= quantities[size - 1]) {
                    continue;
                }
                // Equal quantities stay behind earlier slots
                int i = count == size ? size - 1 : count++;
                while (i > 0 && quantities[i - 1] < quantity) {
                    slots[i] = slots[i - 1];
                    quantities[i] = quantities[i - 1];
                    i--;
                }
                slots[i] = slot;
                quantities[i] = quantity;
            }
            IIngredientMatcher<T, M> matcher = store.getComponent().getMatcher();
            List<Entry<T>> entries = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                entries.add(new Entry<>(matcher.withQuantity(store.getSlotPrototype(slots[i]), 1), quantities[i]));
            }
            return new Top<>((IBatteryType<T, ?>) type, List.copyOf(entries));
        }

        protected static Top<?> merge(List<Top<?>> tops) {
            IBatteryType<?, ?> type = tops.stream().map(Top::type).filter(t -> t != null).findFirst().orElse(null);
            return type == null ? EMPTY : merge(type, tops);
        }

        @SuppressWarnings("unchecked")
        protected static <T> Top<T> merge(IBatteryType<T, ?> type, List<Top<?>> tops) {
            IIngredientMatcher<T, ?> matcher = type.getIngredientComponent().getMatcher();
            List<Entry<T>> merged = new ArrayList<>();
            for (Top<?> top : tops) {
                if (top.type() != type) {
                    continue;
                }
                for (Entry<T> entry : ((Top<T>) top).entries()) {
                    int index = indexOf(matcher, merged, entry.prototype());
                    if (index < 0) {
                        merged.add(entry);
                    } else {
                        merged.set(index, new Entry<>(entry.prototype(), saturatedAdd(merged.get(index).quantity(), entry.quantity())));
                    }
                }
            }
            merged.sort(Comparator.comparingLong(Entry<T>::quantity).reversed());
            return new Top<>(type, List.copyOf(merged.subList(0, Math.min(merged.size(), MAX_TOP_ENTRIES))));
        }

        protected static <T> int indexOf(IIngredientMatcher<T, ?> matcher, List<Entry<T>> entries, T prototype) {
            for (int i = 0; i < entries.size(); i++) {
                if (matcher.matchesExactly(entries.get(i).prototype(), prototype)) {
                    return i;
                }
            }
            return -1;
        }

        /**
         * @param other Other entries.
         * @return If both have the same type and the same prototypes in the same order, regardless of their quantities.
         */
        public boolean hasSamePrototypes(Top<?> other) {
            return type() == other.type() && entries().size() == other.entries().size() && hasSamePrototypesUnchecked(other);
        }

        @SuppressWarnings("unchecked")
        protected boolean hasSamePrototypesUnchecked(Top<?> other) {
            if (type() == null) {
                return true;
            }
            IIngredientMatcher<T, ?> matcher = type().getIngredientComponent().getMatcher();
            List<Entry<T>> otherEntries = ((Top<T>) other).entries();
            for (int i = 0; i < entries().size(); i++) {
                if (!matcher.matchesExactly(entries().get(i).prototype(), otherEntries.get(i).prototype())) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof Top<?> other) || !hasSamePrototypes(other)) {
                return false;
            }
            for (int i = 0; i < entries().size(); i++) {
                if (entries().get(i).quantity() != other.entries().get(i).quantity()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public int hashCode() {
            if (type() == null) {
                return 0;
            }
            IIngredientMatcher<T, ?> matcher = type().getIngredientComponent().getMatcher();
            int hash = type().getId().hashCode();
            for (Entry<T> entry : entries()) {
                hash = 31 * hash + matcher.hash(entry.prototype());
                hash = 31 * hash + Long.hashCode(entry.quantity());
            }
            return hash;
        }

    }

}
