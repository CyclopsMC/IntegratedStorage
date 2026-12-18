package org.cyclops.integratedstorage.item;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.cyclopscore.item.IInformationProvider;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Item of a battery.
 *
 * Items can refer to multiple stores, such as after combining batteries,
 * which are merged into a single store when the item is crafted or placed.
 *
 * @author rubensworks
 */
public class ItemBlockIngredientBattery extends BlockItem {

    public ItemBlockIngredientBattery(BlockIngredientBattery block, Properties properties) {
        super(block, properties);
    }

    @Override
    public BlockIngredientBattery getBlock() {
        return (BlockIngredientBattery) super.getBlock();
    }

    public IBatteryType<?, ?> getBatteryType() {
        return getBlock().getBatteryType();
    }

    public boolean isCreative() {
        return getBlock().isCreative();
    }

    /**
     * @param itemStack An item of this battery.
     * @return The capacity of the battery.
     */
    public long getCapacity(ItemStack itemStack) {
        return itemStack.getOrDefault(RegistryEntries.COMPONENT_CAPACITY, getBatteryType().getBaseCapacity());
    }

    /**
     * @param itemStack An item of this battery.
     * @return The used fraction of the capacity, between 0 and 1, where creative batteries are full once they have contents.
     */
    public double getFill(ItemStack itemStack) {
        ContentSummary summary = itemStack.getOrDefault(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.EMPTY);
        // Like placed creative batteries, which have an infinite capacity
        return summary.getFill(isCreative() ? Long.MAX_VALUE : getCapacity(itemStack));
    }

    /**
     * @param itemStack A battery item.
     * @return The ids of the store and the pending stores of the item.
     */
    public static IntList getStoreIds(ItemStack itemStack) {
        IntList ids = new IntArrayList();
        Integer storeId = itemStack.get(RegistryEntries.COMPONENT_STORE_ID);
        if (storeId != null) {
            ids.add((int) storeId);
        }
        ids.addAll(itemStack.getOrDefault(RegistryEntries.COMPONENT_PENDING_STORE_IDS, List.of()));
        return ids;
    }

    @Override
    public void appendHoverText(ItemStack itemStack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(itemStack, context, tooltip, flag);
        tooltip.addAll(getTooltipLines(itemStack));
    }

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack itemStack) {
        ContentSummary summary = itemStack.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY);
        if (summary == null || summary.top().entries().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new BatteryTooltip(getBatteryType(), summary, isCreative()));
    }

    /**
     * @param itemStack An item of this battery.
     * @return The tooltip lines with the capacity, contents and settings of the battery.
     */
    public List<Component> getTooltipLines(ItemStack itemStack) {
        List<Component> lines = new ArrayList<>();
        ContentSummary summary = itemStack.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY);
        if (isCreative()) {
            lines.add(Component.translatable("gui.integratedstorage.battery.infinite").withStyle(IInformationProvider.ITEM_PREFIX));
        } else {
            long used = summary == null ? 0 : summary.used();
            lines.add(Component.translatable("gui.integratedstorage.battery.used",
                    getBatteryType().formatQuantity(used), getBatteryType().formatQuantity(getCapacity(itemStack)))
                    .withStyle(IInformationProvider.ITEM_PREFIX));
        }

        boolean pending = itemStack.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS);
        if (!pending && !itemStack.has(RegistryEntries.COMPONENT_STORE_ID)) {
            lines.add(Component.translatable("tooltip.integratedstorage.battery.empty").withStyle(ChatFormatting.GRAY));
        } else if (summary != null) {
            // Pending stores may share types, so their sum is an upper bound
            lines.add(Component.translatable(pending ? "tooltip.integratedstorage.battery.types_estimate" : "gui.integratedstorage.battery.types",
                    summary.typeCount()).withStyle(ChatFormatting.GRAY));
        }

        int priority = itemStack.getOrDefault(RegistryEntries.COMPONENT_PRIORITY, BlockEntityIngredientBattery.DEFAULT_PRIORITY);
        if (priority != BlockEntityIngredientBattery.DEFAULT_PRIORITY) {
            lines.add(Component.translatable("tooltip.integratedstorage.battery.priority", priority).withStyle(ChatFormatting.GRAY));
        }
        int channel = itemStack.getOrDefault(RegistryEntries.COMPONENT_CHANNEL, BlockEntityIngredientBattery.DEFAULT_CHANNEL);
        if (channel != BlockEntityIngredientBattery.DEFAULT_CHANNEL) {
            lines.add(Component.translatable("tooltip.integratedstorage.battery.channel", channel).withStyle(ChatFormatting.GRAY));
        }
        LockedTypes<?> lockedTypes = itemStack.get(RegistryEntries.COMPONENT_LOCKED_TYPES);
        if (lockedTypes != null && !isCreative()) {
            lines.add(Component.translatable("tooltip.integratedstorage.battery.locked", lockedTypes.size()).withStyle(ChatFormatting.GRAY));
        }
        if (itemStack.has(RegistryEntries.COMPONENT_VOID_OVERFLOW) && !isCreative()) {
            lines.add(Component.translatable("tooltip.integratedstorage.battery.void_overflow").withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    @Override
    public void onCraftedPostProcess(ItemStack itemStack, Level level) {
        super.onCraftedPostProcess(itemStack, level);
        if (!level.isClientSide()) {
            mergePendingStores(itemStack);
        }
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        // Crafters that do not post-process their results leave the stores pending until placement
        if (!context.getLevel().isClientSide()) {
            mergePendingStores(context.getItemInHand());
        }
        return super.place(context);
    }

    /**
     * Merge the pending stores of the given item with its store into a new store.
     * @param itemStack An item of this battery.
     */
    public void mergePendingStores(ItemStack itemStack) {
        StoreManager manager = StoreManager.getInstanceOrNull();
        if (manager == null || !itemStack.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS)) {
            return;
        }
        int storeId = manager.merge(getStoreIds(itemStack), getBatteryType().getIngredientComponent(), getCapacity(itemStack));
        itemStack.remove(RegistryEntries.COMPONENT_PENDING_STORE_IDS);
        IIngredientStore<?, ?> store = manager.get(storeId);
        if (store == null) {
            itemStack.remove(RegistryEntries.COMPONENT_STORE_ID);
            itemStack.remove(RegistryEntries.COMPONENT_CONTENT_SUMMARY);
        } else {
            setStore(itemStack, getBatteryType(), storeId, store);
        }
    }

    /**
     * Make the given item refer to a store, like the item that a broken battery drops.
     * @param itemStack A battery item.
     * @param batteryType The battery type of the item.
     * @param storeId The id of a store that is held by an item.
     * @param store The contents to summarize, which is the store itself, or a view on it for creative batteries.
     */
    public static void setStore(ItemStack itemStack, IBatteryType<?, ?> batteryType, int storeId, IIngredientStore<?, ?> store) {
        itemStack.set(RegistryEntries.COMPONENT_STORE_ID, storeId);
        itemStack.set(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.of(batteryType, store));
    }

}
