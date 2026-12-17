package org.cyclops.integratedstorage.inventory.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.cyclopscore.inventory.container.ContainerExtended;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Container for the network settings and a summary of the contents of a battery.
 * @author rubensworks
 */
public class ContainerIngredientBattery extends ContainerExtended {

    private final IBatteryType<?, ?> batteryType;
    private final Optional<BlockEntityIngredientBattery> battery;

    private final Supplier<Tag> variableUsed;
    private final Supplier<Tag> variableCapacity;
    private final Supplier<Integer> variableTypeCount;
    private final int priorityValueId;
    private final int channelValueId;

    public ContainerIngredientBattery(int id, Inventory playerInventory, RegistryFriendlyByteBuf packetBuffer) {
        this(id, playerInventory, BatteryTypes.REGISTRY.getBatteryType(packetBuffer.readResourceLocation()), Optional.empty());
    }

    public ContainerIngredientBattery(int id, Inventory playerInventory, BlockEntityIngredientBattery battery) {
        this(id, playerInventory, battery.getBatteryType(), Optional.of(battery));
    }

    protected ContainerIngredientBattery(int id, Inventory playerInventory, IBatteryType<?, ?> batteryType,
                                         Optional<BlockEntityIngredientBattery> battery) {
        super(RegistryEntries.CONTAINER_BATTERY.get(), id, playerInventory);
        this.batteryType = batteryType;
        this.battery = battery;

        // Synced variables have no long type
        this.variableUsed = registerSyncedVariable(Tag.class, () -> LongTag.valueOf(getStore().map(IIngredientStore::getUsed).orElse(0L)));
        this.variableCapacity = registerSyncedVariable(Tag.class, () -> LongTag.valueOf(getStore().map(IIngredientStore::getCapacity).orElse(0L)));
        this.variableTypeCount = registerSyncedVariable(Integer.class, () -> getStore().map(IIngredientStore::getTypeCount).orElse(0));
        this.priorityValueId = getNextValueId();
        this.channelValueId = getNextValueId();
    }

    protected Optional<IIngredientStore<?, ?>> getStore() {
        return battery.map(BlockEntityIngredientBattery::getStore);
    }

    public IBatteryType<?, ?> getBatteryType() {
        return batteryType;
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
    protected int getSizeInventory() {
        return 0;
    }

}
