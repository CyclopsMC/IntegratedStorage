package org.cyclops.integratedstorage.core.battery;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;

/**
 * Batteries that store items.
 * @author rubensworks
 */
public class ItemBatteryType implements IBatteryType<ItemStack, Integer> {

    public static final ItemBatteryType INSTANCE = new ItemBatteryType();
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
    public Component formatQuantity(long quantity) {
        return Component.literal(String.format("%,d", quantity));
    }

}
