package org.cyclops.integratedstorage.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.logging.log4j.Level;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.blockentity.CyclopsBlockEntity;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.persist.IStoreHolder;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreMeta;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.CreativeIngredientStore;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nullable;

/**
 * A battery that holds a store from {@link StoreManager}.
 *
 * Only the store id and the capacity are saved in this block entity, the contents are saved in the store.
 * On the server, the store is claimed when this is loaded or first used,
 * and a new store is created if this has none yet.
 *
 * @author rubensworks
 */
public class BlockEntityIngredientBattery extends CyclopsBlockEntity implements IStoreHolder {

    public static final String NBT_STORE_ID = "StoreId";
    public static final String NBT_CAPACITY = "Capacity";
    private static final long CAPACITY_UNSET = -1;

    private int storeId = StoreManager.NO_STORE;
    private long capacity = CAPACITY_UNSET;
    private boolean claimed;
    private boolean unloading;
    private boolean dropped;
    @Nullable
    private IIngredientStore<?, ?> store;

    public BlockEntityIngredientBattery(BlockEntityType<?> type, BlockPos blockPos, BlockState blockState) {
        super(type, blockPos, blockState);
    }

    protected BlockIngredientBattery getBlock() {
        return (BlockIngredientBattery) getBlockState().getBlock();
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
        }
        return store;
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
            StoreManager manager = StoreManager.getInstanceOrNull();
            if (manager != null) {
                manager.removeReference(storeId);
            }
        }
    }

    protected void setStoreId(int id) {
        if (id != storeId) {
            detach();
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
        if (manager == null || level == null || level.isClientSide() || storeId == StoreManager.NO_STORE) {
            return;
        }
        StoreMeta meta = manager.getMeta(storeId);
        if (meta == null || !meta.owner().equals(new StoreOwner.Block(level.dimension(), getBlockPos()))) {
            return;
        }
        IIngredientStore<?, ?> removedStore = manager.get(storeId);
        if (removedStore != null && removedStore.getTypeCount() == 0) {
            manager.delete(storeId);
        } else if (dropped) {
            manager.releaseToItem(storeId);
        }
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
        StoreManager manager = StoreManager.getInstanceOrNull();
        if (manager == null || storeId == StoreManager.NO_STORE) {
            return;
        }
        IIngredientStore<?, ?> currentStore = manager.get(storeId);
        if (currentStore != null && currentStore.getTypeCount() > 0) {
            itemStack.set(RegistryEntries.COMPONENT_STORE_ID, storeId);
            itemStack.set(RegistryEntries.COMPONENT_CONTENT_SUMMARY, isCreative()
                    ? new ContentSummary(1, currentStore.getTypeCount()) : ContentSummary.of(currentStore));
            dropped = true;
            // When broken by a player, drops are created after this was removed
            if (isRemoved()) {
                onRemovedFromLevel();
            }
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput componentInput) {
        super.applyImplicitComponents(componentInput);
        setStoreId(componentInput.getOrDefault(RegistryEntries.COMPONENT_STORE_ID, StoreManager.NO_STORE));
        capacity = componentInput.getOrDefault(RegistryEntries.COMPONENT_CAPACITY, CAPACITY_UNSET);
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
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(NBT_STORE_ID);
        tag.remove(NBT_CAPACITY);
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider provider) {
        super.read(tag, provider);
        setStoreId(tag.contains(NBT_STORE_ID, Tag.TAG_INT) ? tag.getInt(NBT_STORE_ID) : StoreManager.NO_STORE);
        capacity = tag.contains(NBT_CAPACITY, Tag.TAG_LONG) ? tag.getLong(NBT_CAPACITY) : CAPACITY_UNSET;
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
    }

}
