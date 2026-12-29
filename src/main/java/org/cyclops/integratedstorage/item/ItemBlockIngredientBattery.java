package org.cyclops.integratedstorage.item;

import com.google.common.collect.MapMaker;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.neoforged.fml.util.thread.EffectiveSide;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.cyclops.commoncapabilities.api.capability.Capabilities;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.cyclopscore.item.IInformationProvider;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageHandlerItemBattery;
import org.cyclops.integratedstorage.capability.item.SlotlessItemHandlerBattery;
import org.cyclops.integratedstorage.capability.resource.ResourceHandlerBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.store.CreativeIngredientStore;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Item of a battery.
 *
 * Items can refer to multiple stores, such as after combining batteries,
 * which are merged into a single store when the item is crafted or placed.
 *
 * @author rubensworks
 */
public class ItemBlockIngredientBattery extends BlockItem {

    // What the content summary of each item was computed from, so that it is not recomputed while nothing changed
    private static final Map<ItemStack, SummaryState> SUMMARIZED = new MapMaker().weakKeys().makeMap();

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
     * @param item An item of this battery.
     * @return The capacity of the battery.
     */
    public long getCapacity(DataComponentHolder item) {
        return item.getOrDefault(RegistryEntries.COMPONENT_CAPACITY, getBatteryType().getBaseCapacity());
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
    public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(itemStack, context, display, tooltip, flag);
        getTooltipLines(itemStack).forEach(tooltip);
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
            lines.add(Component.translatable("gui.integrateddynamics.battery.infinite").withStyle(IInformationProvider.ITEM_PREFIX));
        } else {
            long used = summary == null ? 0 : summary.used();
            lines.add(Component.translatable("gui.integrateddynamics.battery.used",
                    getBatteryType().formatQuantity(used), getBatteryType().formatQuantity(getCapacity(itemStack)))
                    .withStyle(IInformationProvider.ITEM_PREFIX));
        }

        boolean pending = itemStack.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS);
        if (!pending && !itemStack.has(RegistryEntries.COMPONENT_STORE_ID)) {
            lines.add(Component.translatable("tooltip.integratedstorage.battery.empty").withStyle(ChatFormatting.GRAY));
        } else if (summary != null) {
            // Pending stores may share types, so their sum is an upper bound
            lines.add(Component.translatable(getBatteryType().getTranslationKey(pending ? "tooltip.integratedstorage.battery.types_estimate" : "gui.integratedstorage.battery.types"),
                    String.format(Locale.ROOT, "%,d", summary.typeCount())).withStyle(ChatFormatting.GRAY));
        }

        int priority = itemStack.getOrDefault(RegistryEntries.COMPONENT_PRIORITY, BlockEntityIngredientBattery.DEFAULT_PRIORITY);
        if (priority != BlockEntityIngredientBattery.DEFAULT_PRIORITY) {
            lines.add(Component.translatable("tooltip.integratedstorage.battery.priority", priority).withStyle(ChatFormatting.GRAY));
        }
        int channel = itemStack.getOrDefault(RegistryEntries.COMPONENT_CHANNEL, BlockEntityIngredientBattery.DEFAULT_CHANNEL);
        if (channel != BlockEntityIngredientBattery.DEFAULT_CHANNEL) {
            lines.add(Component.translatable("tooltip.integratedstorage.battery.channel", channel).withStyle(ChatFormatting.GRAY));
        }
        if (itemStack.has(RegistryEntries.COMPONENT_LOCKED_TYPES) && !isCreative()) {
            lines.add(Component.translatable(getBatteryType().getTranslationKey("tooltip.integratedstorage.battery.locked")).withStyle(ChatFormatting.GRAY));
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

    @Override
    public void inventoryTick(ItemStack itemStack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        super.inventoryTick(itemStack, level, entity, slot);
        updateContents(itemStack, true);
    }

    /**
     * @param access The access to an item of this battery.
     * @return The ingredient storage of the item, or null if the item can not use its store, see {@link BatteryItemStore#resolveIgnoringCount()}.
     *         On the client, this is a prediction, see {@link #createPredictedIngredientStorage(ItemAccess, IBatteryType)}.
     */
    @Nullable
    public IngredientComponentStorageBattery<?, ?> createIngredientStorage(ItemAccess access) {
        // Stores only exist on the server, and the client and integrated server share the store manager
        if (EffectiveSide.get().isClient()) {
            return createPredictedIngredientStorage(access, getBatteryType());
        }
        return createIngredientStorage(access, getBatteryType());
    }

    @Nullable
    protected <T, M> IngredientComponentStorageBattery<T, M> createIngredientStorage(ItemAccess access, IBatteryType<T, M> batteryType) {
        BatteryItemStore<T, M> store = new BatteryItemStore<>(access, this, batteryType);
        return store.resolveIgnoringCount() == null ? null : new IngredientComponentStorageBattery<>(store, batteryType, getInsertSettings(access));
    }

    /**
     * A best-effort capability prediction for clients that don't have access to the full storage.
     * @param access The access to an item of this battery.
     * @param batteryType The battery type of the item.
     * @return A prediction of {@link #createIngredientStorage(ItemAccess, IBatteryType)} from what the client knows about the item.
     */
    @SuppressWarnings("unchecked")
    @Nullable
    public <T, M> IngredientComponentStorageBattery<T, M> createPredictedIngredientStorage(ItemAccess access, IBatteryType<T, M> batteryType) {
        ItemResource resource = access.getResource();
        if (resource.has(RegistryEntries.COMPONENT_PENDING_STORE_IDS) || (isCreative() && !resource.has(RegistryEntries.COMPONENT_STORE_ID))) {
            return null;
        }
        IngredientStore<T, M> store = new IngredientStore<>(batteryType.getIngredientComponent(), 0, batteryType.getCapacityPolicy());
        // Stacks of several items hold nothing and accept nothing, see BatteryItemStore#resolveIgnoringCount
        if (access.getAmount() != 1) {
            return new IngredientComponentStorageBattery<>(store, batteryType, getInsertSettings(access));
        }
        ContentSummary summary = resource.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY);
        if (summary != null && summary.top().type() == batteryType) {
            for (ContentSummary.Entry<T> entry : ((ContentSummary.Top<T>) summary.top()).entries()) {
                // Creative batteries only need their prototypes
                store.restore(entry.prototype(), isCreative() ? 1 : entry.quantity());
            }
        }
        if (isCreative()) {
            return new IngredientComponentStorageBattery<>(new CreativeIngredientStore<>(store), batteryType, getInsertSettings(access));
        }
        long missing = summary == null ? 0 : Math.max(0, summary.used() - store.getUsed());
        store.setCapacity(Math.max(0, getCapacity(resource) - missing));
        return new IngredientComponentStorageBattery<>(store, batteryType, getInsertSettings(access));
    }

    /**
     * @param access The access to an item of this battery.
     * @return The lock and void overflow settings of the item, which are read on every call.
     */
    public IngredientComponentStorageBattery.IInsertSettings getInsertSettings(ItemAccess access) {
        return new IngredientComponentStorageBattery.IInsertSettings() {
            @Nullable
            @Override
            public LockedTypes<?> getLockedTypes() {
                return isCreative() ? null : access.getResource().get(RegistryEntries.COMPONENT_LOCKED_TYPES);
            }

            @Override
            public boolean isVoidOverflow() {
                return !isCreative() && access.getResource().has(RegistryEntries.COMPONENT_VOID_OVERFLOW);
            }
        };
    }

    /**
     * Delete the store of an item if it is empty, so that the item stacks again, and update its content summary.
     * @param itemStack An item of this battery.
     * @param onlyIfLoaded If nothing must be done if the store of the item is not loaded, so that it is not loaded for this.
     */
    public void updateContents(ItemStack itemStack, boolean onlyIfLoaded) {
        StoreManager manager = StoreManager.getInstanceOrNull();
        Integer storeId = itemStack.get(RegistryEntries.COMPONENT_STORE_ID);
        if (manager == null || storeId == null || (onlyIfLoaded && !manager.isLoaded(storeId))) {
            return;
        }
        IIngredientStore<?, ?> store = manager.get(storeId);
        SummaryState state = new SummaryState(storeId, store == null ? -1 : store.getModificationCount());
        if (!state.equals(SUMMARIZED.get(itemStack)) && updateContents(ItemAccess.forStack(itemStack))) {
            SUMMARIZED.put(itemStack, state);
        }
    }

    private record SummaryState(int storeId, long modificationCount) {
    }

    /**
     * Delete the store of an item if it is empty, so that the item stacks again, and update its content summary.
     * @param access The access to an item of this battery.
     * @return If the item is up to date, which is not the case if it could not be changed through its access.
     */
    public boolean updateContents(ItemAccess access) {
        StoreManager manager = StoreManager.getInstanceOrNull();
        return manager == null || updateContents(access, manager, getBatteryType());
    }

    protected <T, M> boolean updateContents(ItemAccess access, StoreManager manager, IBatteryType<T, M> batteryType) {
        BatteryItemStore<T, M> itemStore = new BatteryItemStore<>(access, this, batteryType);
        IIngredientStore<T, M> store = itemStore.resolve();
        if (store == null) {
            return true;
        }
        ItemResource resource = access.getResource();
        Integer storeId = resource.get(RegistryEntries.COMPONENT_STORE_ID);
        ItemResource updated;
        boolean delete = false;
        if (store.getTypeCount() == 0 && !isCreative()) {
            // Stores that were deleted, such as through a copy of this item, resolve to the empty store
            delete = storeId != null && store != itemStore.getEmptyStore();
            updated = resource.without(RegistryEntries.COMPONENT_STORE_ID).without(RegistryEntries.COMPONENT_CONTENT_SUMMARY);
        } else {
            updated = resource.with(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.of(batteryType, store));
        }
        if (updated.equals(resource)) {
            return true;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            // Only if the item changes in place, unlike for players in creative mode, who would get a copy of the item
            if (access.exchange(updated, 1, transaction) != 1 || !access.getResource().equals(updated)) {
                return false;
            }
            transaction.commit();
        }
        if (delete) {
            manager.delete(storeId);
        }
        return true;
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
     * Registers the capabilities of battery items, see {@link BatteryItemStore}, which are predicted on the client.
     * Mods that add battery types with other capabilities can extend this.
     */
    public static class CapabilityRegistrar {

        private final Supplier<ItemBlockIngredientBattery> item;

        public CapabilityRegistrar(Supplier<ItemBlockIngredientBattery> item) {
            this.item = item;
        }

        @SuppressWarnings("unchecked")
        public void register(RegisterCapabilitiesEvent event) {
            ItemBlockIngredientBattery battery = item.get();
            // Without an access, changes to the item are made to the given stack
            event.registerItem(Capabilities.IngredientComponentStorageHandler.ITEM, (itemStack, context) -> {
                IngredientComponentStorageBattery<?, ?> storage = battery.createIngredientStorage(ItemAccess.forStack(itemStack));
                return storage != null ? new IngredientComponentStorageHandlerItemBattery(storage) : null;
            }, battery);
            IngredientComponent<?, ?> component = battery.getBatteryType().getIngredientComponent();
            if (component == IngredientComponent.ITEMSTACK) {
                event.registerItem(net.neoforged.neoforge.capabilities.Capabilities.Item.ITEM, (itemStack, access) -> {
                    IngredientComponentStorageBattery<?, ?> storage = battery.createIngredientStorage(access);
                    return storage != null ? new ResourceHandlerBattery<>((IngredientComponentStorageBattery<ItemStack, Integer>) storage, IngredientComponent.ITEMSTACK_CONVERTER, true) : null;
                }, battery);
                event.registerItem(Capabilities.SlotlessItemHandler.ITEM, (itemStack, access) -> {
                    IngredientComponentStorageBattery<?, ?> storage = battery.createIngredientStorage(access);
                    return storage != null ? new SlotlessItemHandlerBattery((IngredientComponentStorageBattery<ItemStack, Integer>) storage) : null;
                }, battery);
            } else if (component == IngredientComponent.FLUIDSTACK) {
                event.registerItem(net.neoforged.neoforge.capabilities.Capabilities.Fluid.ITEM, (itemStack, access) -> {
                    IngredientComponentStorageBattery<?, ?> storage = battery.createIngredientStorage(access);
                    return storage != null ? new ResourceHandlerBattery<>((IngredientComponentStorageBattery<FluidStack, Integer>) storage, IngredientComponent.FLUIDSTACK_CONVERTER, false) : null;
                }, battery);
            }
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
