package org.cyclops.integratedstorage.core.battery;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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

    /**
     * @return All items, each followed by its variants with data components: damaged and named tools, potions and enchanted books.
     */
    @Override
    public List<ItemStack> getKnownPrototypes(Level level) {
        FeatureFlagSet features = level.enabledFeatures();
        List<Holder.Reference<Potion>> potions = BuiltInRegistries.POTION.holders()
                .filter(potion -> potion.value().isEnabled(features))
                .toList();
        List<Holder.Reference<Enchantment>> enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .holders()
                .toList();

        // Default instances can have data components too, such as the water of potions
        Set<ItemStack> prototypes = ItemStackLinkedSet.createTypeAndComponentsSet();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR || !item.isEnabled(features)) {
                continue;
            }
            ItemStack prototype = item.getDefaultInstance();
            prototypes.add(prototype);
            if (prototype.isDamageableItem()) {
                ItemStack damaged = prototype.copy();
                damaged.setDamageValue(Math.max(1, prototype.getMaxDamage() / 2));
                prototypes.add(damaged);
                ItemStack named = prototype.copy();
                named.set(DataComponents.CUSTOM_NAME, Component.literal("Test"));
                prototypes.add(named);
            }
            if (prototype.has(DataComponents.POTION_CONTENTS)) {
                for (Holder<Potion> potion : potions) {
                    prototypes.add(PotionContents.createItemStack(item, potion));
                }
            }
            if (item == Items.ENCHANTED_BOOK) {
                for (Holder<Enchantment> enchantment : enchantments) {
                    prototypes.add(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, enchantment.value().getMaxLevel())));
                }
            }
        }
        return new ArrayList<>(prototypes);
    }

}
