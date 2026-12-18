package org.cyclops.integratedstorage.core.battery;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientInstanceWrapper;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The prototypes that a locked battery accepts, besides the ones it holds.
 * @param <T> The instance type.
 * @author rubensworks
 */
public final class LockedTypes<T> {

    public static final Codec<LockedTypes<?>> CODEC = ResourceLocation.CODEC.partialDispatch("type",
            lockedTypes -> DataResult.success(lockedTypes.getType().getId()), LockedTypes::getMapCodec);

    public static final StreamCodec<RegistryFriendlyByteBuf, LockedTypes<?>> STREAM_CODEC = StreamCodec.of(LockedTypes::encode, LockedTypes::decode);

    private final IBatteryType<T, ?> type;
    private final List<T> prototypes;
    private final Set<IngredientInstanceWrapper<T, ?>> keys;

    /**
     * @param type The battery type.
     * @param prototypes Prototypes, duplicates are removed and quantities are ignored.
     */
    public LockedTypes(IBatteryType<T, ?> type, Collection<T> prototypes) {
        this.type = type;
        Set<IngredientInstanceWrapper<T, ?>> keys = new LinkedHashSet<>();
        for (T prototype : prototypes) {
            keys.add(wrap(type, prototype));
        }
        this.keys = Collections.unmodifiableSet(keys);
        this.prototypes = keys.stream().map(IngredientInstanceWrapper::getInstance).toList();
    }

    /**
     * @param type The battery type of the store.
     * @param store A store.
     * @return The types that the store holds.
     * @param <T> The instance type.
     */
    @SuppressWarnings("unchecked")
    public static <T> LockedTypes<T> of(IBatteryType<T, ?> type, IIngredientStore<?, ?> store) {
        if (type.getIngredientComponent() != store.getComponent()) {
            throw new IllegalArgumentException("The store of " + store.getComponent().getName() + " does not belong to the battery type " + type.getId());
        }
        IIngredientStore<T, ?> typedStore = (IIngredientStore<T, ?>) store;
        List<T> prototypes = new ArrayList<>(typedStore.getTypeCount());
        for (int slot = 0; slot < typedStore.getTypeCount(); slot++) {
            prototypes.add(typedStore.getSlotPrototype(slot));
        }
        return new LockedTypes<>(type, prototypes);
    }

    protected static <T> IngredientInstanceWrapper<T, ?> wrap(IBatteryType<T, ?> type, T instance) {
        IIngredientMatcher<T, ?> matcher = type.getIngredientComponent().getMatcher();
        return type.getIngredientComponent().wrap(matcher.withQuantity(instance, 1));
    }

    public IBatteryType<T, ?> getType() {
        return type;
    }

    /**
     * @return The prototypes, with a quantity of one, which must not be modified.
     */
    public List<T> getPrototypes() {
        return prototypes;
    }

    public int size() {
        return prototypes.size();
    }

    /**
     * @param instance An instance, of which the quantity is ignored.
     * @return If the instance has one of these types.
     */
    public boolean contains(T instance) {
        return keys.contains(wrap(type, instance));
    }

    /**
     * @param other Other locked types of the same battery type.
     * @return The types of both.
     */
    public LockedTypes<T> union(LockedTypes<T> other) {
        List<T> union = new ArrayList<>(prototypes);
        union.addAll(other.getPrototypes());
        return new LockedTypes<>(type, union);
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || (obj instanceof LockedTypes<?> other && type == other.type && keys.equals(other.keys));
    }

    @Override
    public int hashCode() {
        return 31 * type.hashCode() + keys.hashCode();
    }

    @Override
    public String toString() {
        return "LockedTypes{type=" + type.getId() + ", prototypes=" + prototypes + "}";
    }

    protected static DataResult<MapCodec<? extends LockedTypes<?>>> getMapCodec(ResourceLocation id) {
        IBatteryType<?, ?> type = BatteryTypeRegistry.getInstance().getBatteryType(id);
        if (type == null) {
            return DataResult.error(() -> "Unknown battery type " + id);
        }
        return DataResult.success(mapCodec(type));
    }

    protected static <T> MapCodec<LockedTypes<T>> mapCodec(IBatteryType<T, ?> type) {
        return lenientListCodec(type.getPrototypeCodec()).fieldOf("prototypes")
                .xmap(prototypes -> new LockedTypes<>(type, prototypes), LockedTypes::getPrototypes);
    }

    // Prototypes that can not be read anymore, such as those of removed mods, are dropped instead of the whole item
    protected static <T> Codec<List<T>> lenientListCodec(Codec<T> elementCodec) {
        Codec<List<T>> strictCodec = elementCodec.listOf();
        return new Codec<>() {
            @Override
            public <S> DataResult<Pair<List<T>, S>> decode(DynamicOps<S> ops, S input) {
                return ops.getList(input).map(elements -> {
                    List<T> list = new ArrayList<>();
                    elements.accept(element -> elementCodec.parse(ops, element).result().ifPresent(list::add));
                    return Pair.of(list, input);
                });
            }

            @Override
            public <S> DataResult<S> encode(List<T> input, DynamicOps<S> ops, S prefix) {
                return strictCodec.encode(input, ops, prefix);
            }
        };
    }

    protected static void encode(RegistryFriendlyByteBuf buf, LockedTypes<?> lockedTypes) {
        ResourceLocation.STREAM_CODEC.encode(buf, lockedTypes.getType().getId());
        encodePrototypes(buf, lockedTypes);
    }

    protected static <T> void encodePrototypes(RegistryFriendlyByteBuf buf, LockedTypes<T> lockedTypes) {
        StreamCodec<RegistryFriendlyByteBuf, T> prototypeCodec = lockedTypes.getType().getPrototypeStreamCodec();
        buf.writeVarInt(lockedTypes.size());
        for (T prototype : lockedTypes.getPrototypes()) {
            prototypeCodec.encode(buf, prototype);
        }
    }

    protected static LockedTypes<?> decode(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = ResourceLocation.STREAM_CODEC.decode(buf);
        IBatteryType<?, ?> type = BatteryTypeRegistry.getInstance().getBatteryType(id);
        if (type == null) {
            throw new DecoderException("Unknown battery type " + id);
        }
        return decodePrototypes(buf, type);
    }

    protected static <T> LockedTypes<T> decodePrototypes(RegistryFriendlyByteBuf buf, IBatteryType<T, ?> type) {
        int size = buf.readVarInt();
        if (size < 0 || size > buf.readableBytes()) {
            throw new DecoderException("Invalid number of locked types: " + size);
        }
        StreamCodec<RegistryFriendlyByteBuf, T> prototypeCodec = type.getPrototypeStreamCodec();
        List<T> prototypes = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            prototypes.add(prototypeCodec.decode(buf));
        }
        return new LockedTypes<>(type, prototypes);
    }

}
