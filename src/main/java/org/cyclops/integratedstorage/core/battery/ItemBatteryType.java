package org.cyclops.integratedstorage.core.battery;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;

import java.util.Locale;

/**
 * Batteries that store items.
 * @author rubensworks
 */
public class ItemBatteryType implements IBatteryType<ItemStack, Integer> {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "item");

    protected ItemBatteryType() {
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public IngredientComponent<ItemStack, Integer> getIngredientComponent() {
        return IngredientComponent.ITEMSTACK;
    }

    @Override
    public long getBaseCapacity() {
        return GeneralConfig.itemBatteryCapacity;
    }

    @Override
    public IStoreCapacityPolicy<ItemStack> getCapacityPolicy() {
        return GeneralConfig.getItemBatteryCapacityPolicy();
    }

    @Override
    public Codec<ItemStack> getPrototypeCodec() {
        return ItemStack.CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, ItemStack> getPrototypeStreamCodec() {
        return ItemStack.STREAM_CODEC;
    }

    @Override
    public Component formatQuantity(long quantity) {
        return Component.literal(String.format(Locale.ROOT, "%,d", quantity));
    }

    @Override
    public ItemStack getPrototype(ItemStack itemStack) {
        return itemStack.copyWithCount(1);
    }

    @Override
    public Component getName(ItemStack prototype) {
        return prototype.getHoverName();
    }

    /**
     * Batteries that hold stores or staged changes can not be stored in other batteries.
     */
    @Override
    public boolean canStore(ItemStack instance) {
        return !instance.has(RegistryEntries.COMPONENT_STORE_ID) && !instance.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS)
                && !instance.has(RegistryEntries.COMPONENT_STAGED_CHANGES);
    }

}
