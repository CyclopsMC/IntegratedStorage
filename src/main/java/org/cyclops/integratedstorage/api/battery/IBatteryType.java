package org.cyclops.integratedstorage.api.battery;

import com.mojang.serialization.Codec;
import net.minecraft.locale.Language;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;

import java.util.List;

/**
 * A kind of battery, which stores ingredients of a single ingredient component.
 *
 * Types must be registered in {@link IBatteryTypeRegistry}.
 * Blocks and items for a type are registered separately by the mod that owns the type.
 *
 * @param <T> The instance type.
 * @param <M> The matching condition parameter.
 * @author rubensworks
 */
public interface IBatteryType<T, M> {

    /**
     * @return The unique id of this type.
     */
    public ResourceLocation getId();

    /**
     * @return The ingredient component that batteries of this type store.
     */
    public IngredientComponent<T, M> getIngredientComponent();

    /**
     * @return The capacity of a new battery, in capacity units.
     */
    public long getBaseCapacity();

    /**
     * @return The capacity policy of stores of this type.
     */
    public IStoreCapacityPolicy<T> getCapacityPolicy();

    /**
     * @param quantity A quantity of this type's ingredient component.
     * @return The quantity, formatted for display.
     */
    public Component formatQuantity(long quantity);

    /**
     * @return A codec for prototypes, which are instances with a quantity of one.
     */
    public Codec<T> getPrototypeCodec();

    /**
     * @return A stream codec for prototypes, which are instances with a quantity of one.
     */
    public StreamCodec<RegistryFriendlyByteBuf, T> getPrototypeStreamCodec();

    /**
     * Instances that can not be stored are refused when they are inserted through a battery's capabilities.
     * @param instance An instance.
     * @return If the given instance may be stored in batteries of this type.
     */
    public default boolean canStore(T instance) {
        return true;
    }

    /**
     * Creative batteries can be bound to the prototype of a held item.
     * @param itemStack An item, such as a held item.
     * @return The prototype that the item represents, or the empty instance if it represents none.
     */
    public default T getPrototype(ItemStack itemStack) {
        return getIngredientComponent().getMatcher().getEmptyInstance();
    }

    /**
     * @param level A level, for its registries and enabled features.
     * @return Prototypes of the instances that this type knows of, such as one of each registered item, in a fixed order.
     *         Empty if this type can not list them.
     */
    public default List<T> getKnownPrototypes(Level level) {
        return List.of();
    }

    /**
     * @param prototype An instance with a quantity of one.
     * @return The name of the prototype, which is also available on the server.
     */
    public Component getName(T prototype);

    /**
     * Battery texts about types, such as "Types: %s", can be translated per battery type,
     * under the base key followed by "." and the language key of {@link #getId()},
     * such as "gui.integratedstorage.battery.types.integratedstorage.item".
     * @param baseKey A translation key of Integrated Storage.
     * @return The translation key for this battery type, or the base key if it is not translated.
     */
    public default String getTranslationKey(String baseKey) {
        String key = baseKey + "." + getId().toLanguageKey();
        return Language.getInstance().has(key) ? key : baseKey;
    }

}
