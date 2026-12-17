package org.cyclops.integratedstorage.item;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.List;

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
            itemStack.set(RegistryEntries.COMPONENT_STORE_ID, storeId);
            itemStack.set(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.of(store));
        }
    }

}
