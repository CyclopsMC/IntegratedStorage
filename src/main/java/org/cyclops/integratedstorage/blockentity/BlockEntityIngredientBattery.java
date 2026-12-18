package org.cyclops.integratedstorage.blockentity;

import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.apache.logging.log4j.Level;
import org.cyclops.commoncapabilities.api.capability.Capabilities;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ISlotlessItemHandler;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.datastructure.DimPos;
import org.cyclops.integrateddynamics.api.network.INetworkElement;
import org.cyclops.integrateddynamics.api.network.INetworkEventListener;
import org.cyclops.integrateddynamics.api.network.INetworkElementProvider;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.api.network.event.INetworkEvent;
import org.cyclops.integrateddynamics.capability.networkelementprovider.NetworkElementProviderSingleton;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityCableConnectable;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.network.event.VariableContentsUpdatedEvent;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.capability.fluid.FluidHandlerBattery;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageHandlerBattery;
import org.cyclops.integratedstorage.capability.item.ItemHandlerBattery;
import org.cyclops.integratedstorage.capability.item.SlotlessItemHandlerBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.battery.ContentSummarySync;
import org.cyclops.integratedstorage.core.battery.LockedTypes;
import org.cyclops.integratedstorage.core.persist.IStoreHolder;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreMeta;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.CreativeIngredientStore;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;
import org.cyclops.integratedstorage.network.IngredientBatteryNetworkElement;
import org.cyclops.integratedstorage.recipe.RecipeBatteryCombination;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Supplier;

/**
 * A battery that holds a store from {@link StoreManager}.
 *
 * Only the store id, the capacity and the network settings are saved in this block entity,
 * the contents are saved in the store.
 *
 * @author rubensworks
 */
public class BlockEntityIngredientBattery extends BlockEntityCableConnectable implements IStoreHolder, MenuProvider,
        IngredientComponentStorageBattery.IInsertSettings, INetworkEventListener<IngredientBatteryNetworkElement> {

    public static final String NBT_STORE_ID = "StoreId";
    public static final String NBT_CAPACITY = "Capacity";
    public static final String NBT_PRIORITY = "Priority";
    public static final String NBT_CHANNEL = "Channel";
    public static final String NBT_CONTENT_SUMMARY = "ContentSummary";
    public static final String NBT_LOCKED_TYPES = "LockedTypes";
    public static final String NBT_VOID_OVERFLOW = "VoidOverflow";
    public static final int DEFAULT_PRIORITY = 0;
    public static final int DEFAULT_CHANNEL = IPositionedAddonsNetwork.DEFAULT_CHANNEL;
    private static final long CAPACITY_UNSET = -1;

    private int storeId = StoreManager.NO_STORE;
    private long capacity = CAPACITY_UNSET;
    private int priority = DEFAULT_PRIORITY;
    private int channel = DEFAULT_CHANNEL;
    // The settings with which this battery is positioned in its network, where the priority can come from its priority variable
    private int networkPriority = DEFAULT_PRIORITY;
    private int networkChannel = DEFAULT_CHANNEL;
    private final BatteryVariables variables = new BatteryVariables(this::getLevel, () -> getNetworkCarrier().getNetwork());
    @Nullable
    private LockedTypes<?> lockedTypes;
    private boolean voidOverflow;
    private boolean claimed;
    private boolean unloading;
    private boolean dropped;
    @Nullable
    private IIngredientStore<?, ?> store;
    @Nullable
    private IngredientComponentStorageBattery<?, ?> ingredientStorage;
    private final IngredientComponentStorageHandlerBattery ingredientStorageHandler = new IngredientComponentStorageHandlerBattery(this);
    private final ContentSummarySync contentSummarySync = new ContentSummarySync();
    // The last signal that comparators were told about
    private int comparatorSignal = -1;
    // On the server, the summary of summaryStore at summaryModificationCount, on the client, the last received summary
    private ContentSummary contentSummary = ContentSummary.EMPTY;
    @Nullable
    private IIngredientStore<?, ?> summaryStore;
    private long summaryModificationCount;

    public BlockEntityIngredientBattery(BlockEntityType<?> type, BlockPos blockPos, BlockState blockState) {
        super(type, blockPos, blockState);
    }

    public BlockIngredientBattery getBlock() {
        return (BlockIngredientBattery) getBlockState().getBlock();
    }

    @Override
    public INetworkElementProvider getNetworkElementProvider() {
        return new NetworkElementProviderSingleton() {
            @Override
            public INetworkElement createNetworkElement(net.minecraft.world.level.Level level, BlockPos blockPos) {
                return createBatteryNetworkElement(level);
            }
        };
    }

    protected IngredientBatteryNetworkElement createBatteryNetworkElement(net.minecraft.world.level.Level level) {
        return new IngredientBatteryNetworkElement(DimPos.of(level, getBlockPos()), getBatteryType().getIngredientComponent(), networkPriority, networkChannel);
    }

    public IBatteryType<?, ?> getBatteryType() {
        return getBlock().getBatteryType();
    }

    public boolean isCreative() {
        return getBlock().isCreative();
    }

    /**
     * @return The id of the store, or {@link StoreManager#NO_STORE} if it has not been claimed yet.
     */
    public int getStoreId() {
        return storeId;
    }

    public long getCapacity() {
        if (isCreative()) {
            return Long.MAX_VALUE;
        }
        return capacity == CAPACITY_UNSET ? getBatteryType().getBaseCapacity() : capacity;
    }

    /**
     * @return The configured priority of this battery in the network, higher priorities are used first.
     */
    public int getPriority() {
        return priority;
    }

    /**
     * @return The priority with which this battery is positioned in its network, which comes from its priority variable if that has a value.
     */
    public int getNetworkPriority() {
        return networkPriority;
    }

    public BatteryVariables getVariables() {
        return variables;
    }

    /**
     * @return The network channel on which the contents of this battery are available.
     */
    public int getChannel() {
        return channel;
    }

    /**
     * Change the network settings of this battery, and move it to its new position in the network.
     * @param priority The new priority.
     * @param channel The new channel.
     */
    public void setPriorityAndChannel(int priority, int channel) {
        if (priority == this.priority && channel == this.channel) {
            return;
        }
        this.priority = priority;
        this.channel = channel;
        setChanged();
        updateNetworkPosition();
    }

    /**
     * Move this battery to its position in the network for its current settings and priority variable.
     */
    public void updateNetworkPosition() {
        if (level == null || level.isClientSide()) {
            return;
        }
        int newPriority = variables.getPriority().orElse(priority);
        int newChannel = channel;
        if (newPriority == networkPriority && newChannel == networkChannel) {
            return;
        }
        // The element is created with the old settings, so that it leaves its old position
        IngredientBatteryNetworkElement element = createBatteryNetworkElement(level);
        NetworkHelpers.getNetwork(level, getBlockPos(), null)
                .ifPresent(network -> network.setPriorityAndChannel(element, newPriority, newChannel));
        networkPriority = newPriority;
        networkChannel = newChannel;
    }

    @Override
    public <T, M> boolean isAllowed(IngredientComponent<T, M> component, T instance) {
        // Creative batteries only accept the types they provide
        return isCreative() || level == null || variables.accepts(component, instance, level.getGameTime());
    }

    @Override
    public boolean hasEventSubscriptions() {
        return true;
    }

    @Override
    public Set<Class<? extends INetworkEvent>> getSubscribedEvents() {
        return Set.of(VariableContentsUpdatedEvent.class);
    }

    @Override
    public void onEvent(INetworkEvent event, IngredientBatteryNetworkElement networkElement) {
        variables.markDirty();
    }

    /**
     * Creative batteries can not be locked, since they learn types from inserts.
     * @return The types that this battery accepts besides the ones it holds, or null if it is not locked.
     */
    @Nullable
    @Override
    public LockedTypes<?> getLockedTypes() {
        return isCreative() ? null : lockedTypes;
    }

    public boolean isLocked() {
        return getLockedTypes() != null;
    }

    /**
     * Lock this battery to the types it holds now, or unlock it.
     * @param locked If this battery must be locked.
     */
    public void setLocked(boolean locked) {
        if (locked == isLocked() || isCreative()) {
            return;
        }
        IIngredientStore<?, ?> currentStore = getStore();
        if (locked && currentStore == null) {
            return;
        }
        lockedTypes = locked ? LockedTypes.of(getBatteryType(), currentStore) : null;
        setChanged();
    }

    /**
     * Creative batteries hold an infinite quantity, so nothing overflows.
     * @return If what does not fit is destroyed, for types that this battery holds or is locked to.
     */
    @Override
    public boolean isVoidOverflow() {
        return voidOverflow && !isCreative();
    }

    public void setVoidOverflow(boolean voidOverflow) {
        if (voidOverflow != this.voidOverflow && !isCreative()) {
            this.voidOverflow = voidOverflow;
            setChanged();
        }
    }

    /**
     * Absorb battery items of this type: their capacity is added to this battery, and their contents are merged into its store.
     * Absorbed items are removed from the given stack.
     * @param itemStack Battery items.
     * @return Why items remain in the stack, or {@link AbsorbResult#ABSORBED} if none remain.
     */
    public AbsorbResult absorb(ItemStack itemStack) {
        StoreManager manager = StoreManager.getInstanceOrNull();
        if (isCreative() || level == null || manager == null || getStore() == null
                || !(itemStack.getItem() instanceof ItemBlockIngredientBattery item) || item.getBlock() != getBlock()) {
            return AbsorbResult.INVALID;
        }
        OptionalLong maxCapacity = RecipeBatteryCombination.getMaxCapacity(level, itemStack);
        if (maxCapacity.isEmpty()) {
            return AbsorbResult.DISABLED;
        }
        long capacity = getCapacity();
        long itemCapacity = item.getCapacity(itemStack);
        long count = itemCapacity <= 0 ? itemStack.getCount()
                : Math.min(itemStack.getCount(), Math.max(0, maxCapacity.getAsLong() - capacity) / itemCapacity);
        if (count == 0) {
            return AbsorbResult.MAX_CAPACITY;
        }
        long newCapacity = capacity + count * itemCapacity;
        IntList storeIds = ItemBlockIngredientBattery.getStoreIds(itemStack);
        IngredientComponent<?, ?> component = getBatteryType().getIngredientComponent();
        switch (manager.checkMerge(storeId, storeIds, component, newCapacity)) {
            case HELD_BY_BLOCK -> {
                return AbsorbResult.IN_USE;
            }
            case OTHER_COMPONENT -> {
                return AbsorbResult.INVALID;
            }
            case DOES_NOT_FIT -> {
                return AbsorbResult.DOES_NOT_FIT;
            }
            case OK -> {
            }
        }
        manager.mergeInto(storeId, storeIds, component, newCapacity);
        this.capacity = newCapacity;
        if (lockedTypes != null) {
            lockedTypes = extendLockedTypes(lockedTypes, itemStack.get(RegistryEntries.COMPONENT_LOCKED_TYPES));
        }
        itemStack.shrink((int) count);
        setChanged();
        level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        return itemStack.isEmpty() ? AbsorbResult.ABSORBED : AbsorbResult.MAX_CAPACITY;
    }

    /**
     * Absorbed contents bypass the lock, so their types are locked as well, together with the locked types of the absorbed
     * batteries, as with combining locked batteries.
     */
    @SuppressWarnings("unchecked")
    protected <T> LockedTypes<T> extendLockedTypes(LockedTypes<T> lockedTypes, @Nullable LockedTypes<?> absorbedLockedTypes) {
        LockedTypes<T> extended = lockedTypes.union(LockedTypes.of(lockedTypes.getType(), getStore()));
        if (absorbedLockedTypes != null && absorbedLockedTypes.getType() == lockedTypes.getType()) {
            extended = extended.union((LockedTypes<T>) absorbedLockedTypes);
        }
        return extended;
    }

    /**
     * @param batteryType A battery type.
     * @param itemStack An item, such as a held item or fluid container.
     * @return If creative batteries of the given type can provide the ingredient of the item.
     */
    public static boolean canProvide(IBatteryType<?, ?> batteryType, ItemStack itemStack) {
        return getProvidablePrototype(batteryType, itemStack) != null;
    }

    @Nullable
    protected static <T> T getProvidablePrototype(IBatteryType<T, ?> batteryType, ItemStack itemStack) {
        T prototype = batteryType.getPrototype(itemStack);
        return batteryType.getIngredientComponent().getMatcher().isEmpty(prototype) || !batteryType.canStore(prototype) ? null : prototype;
    }

    /**
     * Toggle whether this creative battery provides the ingredient of an item.
     * @param itemStack An item, such as a held item or fluid container.
     * @return The name of the ingredient and if it is provided now, or null if this is not creative,
     *         its store is unavailable, or the item represents no ingredient that can be stored.
     */
    @Nullable
    public ProvidedToggle toggleProvided(ItemStack itemStack) {
        return isCreative() && getStore() instanceof CreativeIngredientStore<?, ?> creativeStore
                ? toggleProvided(creativeStore, getBatteryType(), itemStack) : null;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    protected static <T, M> ProvidedToggle toggleProvided(CreativeIngredientStore<?, ?> store, IBatteryType<T, M> batteryType, ItemStack itemStack) {
        T prototype = getProvidablePrototype(batteryType, itemStack);
        if (prototype == null) {
            return null;
        }
        CreativeIngredientStore<T, M> typedStore = (CreativeIngredientStore<T, M>) store;
        boolean provided = !typedStore.remove(prototype) && typedStore.add(prototype);
        return new ProvidedToggle(batteryType.getName(prototype), provided);
    }

    @Override
    public boolean holdsStore(int id) {
        return storeId == id && !isRemoved();
    }

    /**
     * Get the store of this battery, and claim it if needed.
     * @return The store, or null on the client side or if this was removed.
     */
    @Nullable
    public IIngredientStore<?, ?> getStore() {
        if (store == null && level != null && !level.isClientSide() && !isRemoved()) {
            claim();
            store = resolve(StoreManager.getInstance(), getBatteryType().getIngredientComponent());
            contentSummarySync.invalidate();
        }
        return store;
    }

    /**
     * @return The summary of the contents of this battery. On the client, this is the last summary that was received,
     *         which is sent at most once per second, and only when it changed visibly.
     */
    public ContentSummary getContentSummary() {
        if (level == null || level.isClientSide()) {
            return contentSummary;
        }
        IIngredientStore<?, ?> currentStore = getStore();
        if (currentStore == null) {
            return ContentSummary.EMPTY;
        }
        if (currentStore != summaryStore || currentStore.getModificationCount() != summaryModificationCount) {
            contentSummary = ContentSummary.of(getBatteryType(), currentStore);
            summaryStore = currentStore;
            summaryModificationCount = currentStore.getModificationCount();
        }
        return contentSummary;
    }

    public ContentSummarySync getContentSummarySync() {
        return contentSummarySync;
    }

    protected void updateContentSummarySync() {
        IIngredientStore<?, ?> currentStore = getStore();
        if (level != null && currentStore != null && contentSummarySync.update(level.getGameTime(),
                currentStore.getModificationCount(), getCapacity(), this::getContentSummary) != null) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * The same storage is returned for as long as the store does not change,
     * so that change listeners such as networks do not resubscribe.
     * @return The ingredient storage of this battery, or null on the client side or if this was removed.
     */
    @Nullable
    public IngredientComponentStorageBattery<?, ?> getIngredientStorage() {
        IIngredientStore<?, ?> currentStore = getStore();
        if (currentStore == null) {
            return null;
        }
        if (ingredientStorage == null || ingredientStorage.getStore() != currentStore) {
            ingredientStorage = createIngredientStorage(currentStore, getBatteryType());
        }
        return ingredientStorage;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    protected <T, M> IngredientComponentStorageBattery<T, M> getIngredientStorage(IngredientComponent<T, M> component) {
        return getBatteryType().getIngredientComponent() == component ? (IngredientComponentStorageBattery<T, M>) getIngredientStorage() : null;
    }

    /**
     * @return An item handler for item batteries, or null otherwise.
     */
    @Nullable
    public IItemHandler getItemHandler() {
        IngredientComponentStorageBattery<ItemStack, Integer> storage = getIngredientStorage(IngredientComponent.ITEMSTACK);
        return storage != null ? new ItemHandlerBattery(storage) : null;
    }

    /**
     * @return A slotless item handler for item batteries, or null otherwise.
     */
    @Nullable
    public ISlotlessItemHandler getSlotlessItemHandler() {
        IngredientComponentStorageBattery<ItemStack, Integer> storage = getIngredientStorage(IngredientComponent.ITEMSTACK);
        return storage != null ? new SlotlessItemHandlerBattery(storage) : null;
    }

    /**
     * @return A fluid handler for fluid batteries, or null otherwise.
     */
    @Nullable
    public IFluidHandler getFluidHandler() {
        IngredientComponentStorageBattery<FluidStack, Integer> storage = getIngredientStorage(IngredientComponent.FLUIDSTACK);
        return storage != null ? new FluidHandlerBattery(storage) : null;
    }

    @SuppressWarnings("unchecked")
    protected <T, M> IngredientComponentStorageBattery<T, M> createIngredientStorage(IIngredientStore<?, ?> store, IBatteryType<T, M> batteryType) {
        return new IngredientComponentStorageBattery<>((IIngredientStore<T, M>) store, batteryType, this);
    }

    @Nullable
    protected <T, M> IIngredientStore<T, M> resolve(StoreManager manager, IngredientComponent<T, M> component) {
        IIngredientStore<T, M> resolved = manager.get(storeId, component);
        return resolved != null && isCreative() ? new CreativeIngredientStore<>(resolved) : resolved;
    }

    /**
     * @return If the store of this battery contains anything.
     */
    public boolean hasContents() {
        IIngredientStore<?, ?> currentStore = getStore();
        return currentStore != null && currentStore.getTypeCount() > 0;
    }

    /**
     * Like containers, the signal is 1 as soon as there are contents, and 15 only when full.
     * Creative batteries are full as soon as they have contents.
     * @return The comparator signal of this battery.
     */
    public int getComparatorSignal() {
        IIngredientStore<?, ?> currentStore = getStore();
        if (currentStore == null || currentStore.getTypeCount() == 0) {
            return 0;
        }
        if (isCreative()) {
            return 15;
        }
        return getComparatorSignal(currentStore.getUsed(), getCapacity());
    }

    /**
     * @param used The used quantity.
     * @param capacity The capacity.
     * @return The comparator signal, from 0 when empty to 15 when full.
     */
    public static int getComparatorSignal(long used, long capacity) {
        if (used <= 0) {
            return 0;
        }
        if (used >= capacity) {
            return 15;
        }
        // Rounded down, so that 15 always means full, even for very large capacities
        return 1 + (int) Math.min(13, (long) (14D * used / capacity));
    }

    protected void updateComparatorSignal() {
        int signal = getComparatorSignal();
        if (signal != comparatorSignal) {
            comparatorSignal = signal;
            level.updateNeighbourForOutputSignal(getBlockPos(), getBlockState().getBlock());
        }
    }

    /**
     * Claim the store of this battery, or create one if this has none or if it is missing.
     */
    protected void claim() {
        if (claimed || level == null || level.isClientSide() || isRemoved()) {
            return;
        }
        StoreManager manager = StoreManager.getInstance();
        IngredientComponent<?, ?> component = getBatteryType().getIngredientComponent();
        int id = storeId;
        if (id != StoreManager.NO_STORE) {
            StoreMeta meta = manager.getMeta(id);
            if (meta != null && !meta.component().equals(component.getName())) {
                IntegratedStorage.clog(Level.WARN, "The battery at " + getBlockPos() + " refers to store " + id + " of "
                        + meta.component() + ", so it gets a new empty store");
                id = StoreManager.NO_STORE;
            } else {
                id = manager.claimForBlock(id, level.dimension(), getBlockPos());
                if (id == StoreManager.NO_STORE) {
                    IntegratedStorage.clog(Level.WARN, "The store " + storeId + " of the battery at " + getBlockPos()
                            + " is missing, so it gets a new empty store");
                }
            }
        }
        if (id == StoreManager.NO_STORE) {
            id = manager.claimForBlock(manager.create(component, getCapacity()), level.dimension(), getBlockPos());
        }

        boolean changed = id != storeId;
        storeId = id;
        StoreMeta meta = manager.getMeta(id);
        if (!isCreative() && meta != null && meta.capacity() != capacity) {
            capacity = meta.capacity();
            changed = true;
        }
        manager.addReference(id);
        claimed = true;
        if (changed) {
            setChanged();
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * Stop using the store, without changing its owner.
     */
    protected void detach() {
        if (claimed) {
            claimed = false;
            store = null;
            ingredientStorage = null;
            StoreManager manager = StoreManager.getInstanceOrNull();
            if (manager != null) {
                manager.removeReference(storeId);
            }
        }
    }

    protected void setStoreId(int id) {
        if (id != storeId) {
            boolean wasClaimed = claimed;
            detach();
            // A store can already be claimed during placement, such as by a network, before the item's store is applied
            StoreManager manager = StoreManager.getInstanceOrNull();
            if (wasClaimed && manager != null && isOwnedByThisBlock(manager, storeId)) {
                deleteIfEmpty(manager, storeId);
            }
            storeId = id;
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        claim();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unloading = true;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        detach();
        // The store stays claimed when the chunk is unloaded, so that it is not handed to another block in the meantime
        if (!unloading) {
            onRemovedFromLevel();
        }
    }

    /**
     * Called when this battery was broken or replaced.
     * Empty stores are deleted, and stores that were dropped as an item are released to that item.
     */
    protected void onRemovedFromLevel() {
        StoreManager manager = StoreManager.getInstanceOrNull();
        if (manager == null || level == null || level.isClientSide() || storeId == StoreManager.NO_STORE
                || !isOwnedByThisBlock(manager, storeId)) {
            return;
        }
        if (!deleteIfEmpty(manager, storeId) && dropped) {
            manager.releaseToItem(storeId);
        }
    }

    protected boolean isOwnedByThisBlock(StoreManager manager, int id) {
        StoreMeta meta = manager.getMeta(id);
        return level != null && meta != null && meta.owner().equals(new StoreOwner.Block(level.dimension(), getBlockPos()));
    }

    /**
     * @param manager The store manager.
     * @param id A store id.
     * @return If the store was empty, and therefore deleted.
     */
    protected boolean deleteIfEmpty(StoreManager manager, int id) {
        IIngredientStore<?, ?> currentStore = manager.get(id);
        if (currentStore != null && currentStore.getTypeCount() == 0) {
            manager.delete(id);
            return true;
        }
        return false;
    }

    /**
     * Write the store and capacity of this battery to an item that is dropped for it.
     * Items of empty batteries do not refer to a store, so that they can stack.
     * @param itemStack The item of this battery.
     */
    public void writeToItem(ItemStack itemStack) {
        if (!isCreative()) {
            itemStack.set(RegistryEntries.COMPONENT_CAPACITY, getCapacity());
        }
        writeSettingsToItem(itemStack);
        StoreManager manager = StoreManager.getInstanceOrNull();
        if (manager == null || storeId == StoreManager.NO_STORE) {
            return;
        }
        IIngredientStore<?, ?> currentStore = manager.get(storeId);
        if (currentStore != null && currentStore.getTypeCount() > 0) {
            // The managed store of a creative battery holds one of each prototype
            ItemBlockIngredientBattery.setStore(itemStack, getBatteryType(), storeId,
                    isCreative() ? CreativeIngredientStore.wrap(currentStore) : currentStore);
            dropped = true;
            // When broken by a player, drops are created after this was removed
            if (isRemoved()) {
                onRemovedFromLevel();
            }
        }
    }

    // Default settings are not written, so that items of new batteries keep stacking
    protected void writeSettingsToItem(ItemStack itemStack) {
        if (priority != DEFAULT_PRIORITY) {
            itemStack.set(RegistryEntries.COMPONENT_PRIORITY, priority);
        }
        if (channel != DEFAULT_CHANNEL) {
            itemStack.set(RegistryEntries.COMPONENT_CHANNEL, channel);
        }
        if (lockedTypes != null) {
            itemStack.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTypes);
        }
        if (voidOverflow) {
            itemStack.set(RegistryEntries.COMPONENT_VOID_OVERFLOW, Unit.INSTANCE);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput componentInput) {
        super.applyImplicitComponents(componentInput);
        setStoreId(componentInput.getOrDefault(RegistryEntries.COMPONENT_STORE_ID, StoreManager.NO_STORE));
        capacity = componentInput.getOrDefault(RegistryEntries.COMPONENT_CAPACITY, CAPACITY_UNSET);
        priority = componentInput.getOrDefault(RegistryEntries.COMPONENT_PRIORITY, DEFAULT_PRIORITY);
        channel = componentInput.getOrDefault(RegistryEntries.COMPONENT_CHANNEL, DEFAULT_CHANNEL);
        networkPriority = priority;
        networkChannel = channel;
        lockedTypes = filterLockedTypes(componentInput.get(RegistryEntries.COMPONENT_LOCKED_TYPES));
        voidOverflow = componentInput.get(RegistryEntries.COMPONENT_VOID_OVERFLOW) != null;
    }

    // Items of another battery type can be applied through commands
    @Nullable
    protected LockedTypes<?> filterLockedTypes(@Nullable LockedTypes<?> lockedTypes) {
        return lockedTypes != null && lockedTypes.getType() == getBatteryType() ? lockedTypes : null;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (storeId != StoreManager.NO_STORE) {
            components.set(RegistryEntries.COMPONENT_STORE_ID, storeId);
        }
        if (!isCreative()) {
            components.set(RegistryEntries.COMPONENT_CAPACITY, getCapacity());
        }
        if (priority != DEFAULT_PRIORITY) {
            components.set(RegistryEntries.COMPONENT_PRIORITY, priority);
        }
        if (channel != DEFAULT_CHANNEL) {
            components.set(RegistryEntries.COMPONENT_CHANNEL, channel);
        }
        if (lockedTypes != null) {
            components.set(RegistryEntries.COMPONENT_LOCKED_TYPES, lockedTypes);
        }
        if (voidOverflow) {
            components.set(RegistryEntries.COMPONENT_VOID_OVERFLOW, Unit.INSTANCE);
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(NBT_STORE_ID);
        tag.remove(NBT_CAPACITY);
        tag.remove(NBT_PRIORITY);
        tag.remove(NBT_CHANNEL);
        tag.remove(NBT_LOCKED_TYPES);
        tag.remove(NBT_VOID_OVERFLOW);
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider provider) {
        super.read(tag, provider);
        setStoreId(tag.contains(NBT_STORE_ID, Tag.TAG_INT) ? tag.getInt(NBT_STORE_ID) : StoreManager.NO_STORE);
        capacity = tag.contains(NBT_CAPACITY, Tag.TAG_LONG) ? tag.getLong(NBT_CAPACITY) : CAPACITY_UNSET;
        priority = tag.contains(NBT_PRIORITY, Tag.TAG_INT) ? tag.getInt(NBT_PRIORITY) : DEFAULT_PRIORITY;
        channel = tag.contains(NBT_CHANNEL, Tag.TAG_INT) ? tag.getInt(NBT_CHANNEL) : DEFAULT_CHANNEL;
        // The priority variable is evaluated once the battery is in a network
        networkPriority = priority;
        networkChannel = channel;
        variables.read(provider, tag);
        voidOverflow = tag.getBoolean(NBT_VOID_OVERFLOW);
        // Update tags do not contain the locked types
        lockedTypes = null;
        if (tag.contains(NBT_LOCKED_TYPES)) {
            lockedTypes = filterLockedTypes(LockedTypes.CODEC.parse(provider.createSerializationContext(NbtOps.INSTANCE), tag.get(NBT_LOCKED_TYPES))
                    .resultOrPartial(error -> IntegratedStorage.clog(Level.WARN, "Could not read the locked types of the battery at " + getBlockPos() + ": " + error))
                    .orElse(null));
        }
        // Only update tags contain the summary
        if (tag.contains(NBT_CONTENT_SUMMARY)) {
            contentSummary = ContentSummary.CODEC.parse(provider.createSerializationContext(NbtOps.INSTANCE), tag.get(NBT_CONTENT_SUMMARY))
                    .result().orElse(ContentSummary.EMPTY);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        // Clients do not need them, and there can be many
        tag.remove(NBT_LOCKED_TYPES);
        tag.remove(BatteryVariables.NBT_INVENTORY);
        ContentSummary.CODEC.encodeStart(provider.createSerializationContext(NbtOps.INSTANCE), getContentSummary())
                .ifSuccess(summaryTag -> tag.put(NBT_CONTENT_SUMMARY, summaryTag));
        return tag;
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        if (storeId != StoreManager.NO_STORE) {
            tag.putInt(NBT_STORE_ID, storeId);
        }
        if (capacity != CAPACITY_UNSET) {
            tag.putLong(NBT_CAPACITY, capacity);
        }
        if (priority != DEFAULT_PRIORITY) {
            tag.putInt(NBT_PRIORITY, priority);
        }
        if (channel != DEFAULT_CHANNEL) {
            tag.putInt(NBT_CHANNEL, channel);
        }
        if (voidOverflow) {
            tag.putBoolean(NBT_VOID_OVERFLOW, true);
        }
        variables.write(provider, tag);
        if (lockedTypes != null) {
            LockedTypes.CODEC.encodeStart(provider.createSerializationContext(NbtOps.INSTANCE), lockedTypes)
                    .ifSuccess(lockedTypesTag -> tag.put(NBT_LOCKED_TYPES, lockedTypesTag));
        }
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new ContainerIngredientBattery(id, playerInventory, this);
    }

    /**
     * @param name The name of the ingredient.
     * @param provided If the ingredient is provided now.
     */
    public record ProvidedToggle(Component name, boolean provided) {
    }

    /**
     * The result of {@link #absorb(ItemStack)}.
     */
    public enum AbsorbResult {
        ABSORBED,
        MAX_CAPACITY,
        DOES_NOT_FIT,
        IN_USE,
        INVALID,
        DISABLED;

        public String getTranslationKey() {
            return "gui.integratedstorage.battery.absorb." + name().toLowerCase(Locale.ROOT);
        }
    }

    public static class Ticker extends BlockEntityCableConnectable.Ticker<BlockEntityIngredientBattery> {
        @Override
        protected void update(net.minecraft.world.level.Level level, BlockPos pos, BlockState blockState, BlockEntityIngredientBattery blockEntity) {
            super.update(level, pos, blockState, blockEntity);
            blockEntity.updateContentSummarySync();
            blockEntity.updateComparatorSignal();
            blockEntity.updateNetworkPosition();
        }
    }

    public static class CapabilityRegistrar extends BlockEntityCableConnectable.CapabilityRegistrar<BlockEntityIngredientBattery> {
        private final IBatteryType<?, ?> batteryType;

        public CapabilityRegistrar(Supplier<BlockEntityType<? extends BlockEntityIngredientBattery>> blockEntityType, IBatteryType<?, ?> batteryType) {
            super(blockEntityType);
            this.batteryType = batteryType;
        }

        @Override
        public void populate() {
            super.populate();
            add(
                    org.cyclops.integrateddynamics.Capabilities.NetworkElementProvider.BLOCK,
                    (blockEntity, context) -> blockEntity.getNetworkElementProvider()
            );
            add(
                    Capabilities.IngredientComponentStorageHandler.BLOCK,
                    (blockEntity, context) -> blockEntity.getIngredientStorage() != null ? blockEntity.ingredientStorageHandler : null
            );
            IngredientComponent<?, ?> component = batteryType.getIngredientComponent();
            if (component == IngredientComponent.ITEMSTACK) {
                add(
                        net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                        (blockEntity, context) -> blockEntity.getItemHandler()
                );
                add(
                        Capabilities.SlotlessItemHandler.BLOCK,
                        (blockEntity, context) -> blockEntity.getSlotlessItemHandler()
                );
            } else if (component == IngredientComponent.FLUIDSTACK) {
                add(
                        net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                        (blockEntity, context) -> blockEntity.getFluidHandler()
                );
            }
        }
    }

}
