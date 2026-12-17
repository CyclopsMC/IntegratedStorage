package org.cyclops.integratedstorage.inventory.container;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.cyclopscore.inventory.container.ContainerExtended;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Container for the network settings and a summary of the contents of a battery,
 * with a slot that absorbs battery items to upgrade the battery.
 * @author rubensworks
 */
public class ContainerIngredientBattery extends ContainerExtended {

    public static final int UPGRADE_SLOT_X = 152;
    public static final int UPGRADE_SLOT_Y = 58;
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = 134;

    private final BlockIngredientBattery block;
    private final Optional<BlockEntityIngredientBattery> battery;
    private final SimpleContainer upgradeInventory = new SimpleContainer(1);
    private final Slot upgradeSlot;

    private final Supplier<Tag> variableUsed;
    private final Supplier<Tag> variableCapacity;
    private final Supplier<Integer> variableTypeCount;
    private final int priorityValueId;
    private final int channelValueId;
    private final Supplier<Integer> variableUpgradeResult;
    @Nullable
    private BlockEntityIngredientBattery.AbsorbResult upgradeResult;
    private boolean absorbing;

    public ContainerIngredientBattery(int id, Inventory playerInventory, RegistryFriendlyByteBuf packetBuffer) {
        this(id, playerInventory, (BlockIngredientBattery) BuiltInRegistries.BLOCK.get(packetBuffer.readResourceLocation()), Optional.empty());
    }

    public ContainerIngredientBattery(int id, Inventory playerInventory, BlockEntityIngredientBattery battery) {
        this(id, playerInventory, battery.getBlock(), Optional.of(battery));
    }

    protected ContainerIngredientBattery(int id, Inventory playerInventory, BlockIngredientBattery block,
                                         Optional<BlockEntityIngredientBattery> battery) {
        super(RegistryEntries.CONTAINER_BATTERY.get(), id, playerInventory);
        this.block = block;
        this.battery = battery;

        this.upgradeSlot = addSlot(new SlotUpgrade(upgradeInventory, UPGRADE_SLOT_X, UPGRADE_SLOT_Y));
        addPlayerInventory(playerInventory, INVENTORY_X, INVENTORY_Y);
        if (battery.isPresent()) {
            upgradeInventory.addListener(container -> absorbUpgrade());
        }

        // Synced variables have no long type
        this.variableUsed = registerSyncedVariable(Tag.class, () -> LongTag.valueOf(getStore().map(IIngredientStore::getUsed).orElse(0L)));
        this.variableCapacity = registerSyncedVariable(Tag.class, () -> LongTag.valueOf(getStore().map(IIngredientStore::getCapacity).orElse(0L)));
        this.variableTypeCount = registerSyncedVariable(Integer.class, () -> getStore().map(IIngredientStore::getTypeCount).orElse(0));
        this.priorityValueId = getNextValueId();
        this.channelValueId = getNextValueId();
        this.variableUpgradeResult = registerSyncedVariable(Integer.class, () -> upgradeResult == null ? -1 : upgradeResult.ordinal());
    }

    // Items are absorbed as soon as they are put in the slot, and stay there if they can not be absorbed
    protected void absorbUpgrade() {
        if (absorbing) {
            return;
        }
        absorbing = true;
        try {
            ItemStack itemStack = upgradeInventory.getItem(0);
            BlockEntityIngredientBattery.AbsorbResult result = itemStack.isEmpty() ? null : battery.orElseThrow().absorb(itemStack);
            if (itemStack.isEmpty()) {
                upgradeInventory.setItem(0, ItemStack.EMPTY);
                result = null;
            }
            upgradeResult = result;
        } finally {
            absorbing = false;
        }
    }

    protected Optional<IIngredientStore<?, ?>> getStore() {
        return battery.map(BlockEntityIngredientBattery::getStore);
    }

    public BlockIngredientBattery getBlock() {
        return block;
    }

    public IBatteryType<?, ?> getBatteryType() {
        return block.getBatteryType();
    }

    public boolean isCreative() {
        return block.isCreative();
    }

    public Slot getUpgradeSlot() {
        return upgradeSlot;
    }

    /**
     * @return Why the item in the upgrade slot was not absorbed, or null if the slot is empty.
     */
    @Nullable
    public BlockEntityIngredientBattery.AbsorbResult getUpgradeResult() {
        Integer ordinal = variableUpgradeResult.get();
        BlockEntityIngredientBattery.AbsorbResult[] values = BlockEntityIngredientBattery.AbsorbResult.values();
        return ordinal == null || ordinal < 0 || ordinal >= values.length ? null : values[ordinal];
    }

    public long getUsed() {
        return getLong(variableUsed);
    }

    public long getCapacity() {
        return getLong(variableCapacity);
    }

    protected static long getLong(Supplier<Tag> variable) {
        return variable.get() instanceof NumericTag tag ? tag.getAsLong() : 0;
    }

    public int getTypeCount() {
        Integer typeCount = variableTypeCount.get();
        return typeCount == null ? 0 : typeCount;
    }

    public int getPriorityValueId() {
        return priorityValueId;
    }

    public int getChannelValueId() {
        return channelValueId;
    }

    public int getPriority() {
        return ValueNotifierHelpers.getValueInt(this, priorityValueId);
    }

    public int getChannel() {
        return ValueNotifierHelpers.getValueInt(this, channelValueId);
    }

    @Override
    protected void initializeValues() {
        ValueNotifierHelpers.setValue(this, priorityValueId, battery.map(BlockEntityIngredientBattery::getPriority).orElse(BlockEntityIngredientBattery.DEFAULT_PRIORITY));
        ValueNotifierHelpers.setValue(this, channelValueId, battery.map(BlockEntityIngredientBattery::getChannel).orElse(BlockEntityIngredientBattery.DEFAULT_CHANNEL));
    }

    @Override
    public void onUpdate(int valueId, CompoundTag value) {
        super.onUpdate(valueId, value);
        if (valueId == priorityValueId || valueId == channelValueId) {
            battery.ifPresent(b -> b.setPriorityAndChannel(getPriority(), getChannel()));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return battery.map(b -> Container.stillValidBlockEntity(b, player)).orElse(true);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (battery.isPresent()) {
            clearContainer(player, upgradeInventory);
        }
    }

    @Override
    protected int getSizeInventory() {
        return 1;
    }

    /**
     * Slot for battery items of the same type.
     */
    protected class SlotUpgrade extends Slot {

        public SlotUpgrade(Container container, int x, int y) {
            super(container, 0, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack itemStack) {
            return isActive() && itemStack.getItem() instanceof ItemBlockIngredientBattery item && item.getBlock() == block;
        }

        @Override
        public boolean isActive() {
            return !isCreative();
        }
    }

}
